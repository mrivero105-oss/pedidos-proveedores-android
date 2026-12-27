package com.pedidos.proveedores.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.pedidos.proveedores.MainActivity
import com.pedidos.proveedores.R
import com.pedidos.proveedores.data.local.IsaacPosSettingsStore
import com.pedidos.proveedores.data.local.PedidosDbHelper
import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.model.Proveedor
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Worker diario de WorkManager que avisa:
 * 1) Qué proveedores tienen día de pedido hoy.
 * 2) Cuántas órdenes están vencidas o vencen en las próximas 48 horas.
 * 3) Cuántos productos están agotados según el último caché de Isaac POS.
 */
class OrderReminderWorker(
  context: Context,
  params: WorkerParameters,
) : CoroutineWorker(context, params) {

  override suspend fun doWork(): Result {
    val dbHelper = PedidosDbHelper(applicationContext)
    val db = dbHelper.readableDatabase
    val threshold = IsaacPosSettingsStore(applicationContext).settings.value.lowStockThreshold

    val today1to7 = run {
      val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
      if (dow == Calendar.SUNDAY) 7 else dow - 1
    }

    val provsToday = mutableListOf<String>()
    db.rawQuery("SELECT nombre, dias_pedido FROM proveedores WHERE dias_pedido != ''", null).use { c ->
      while (c.moveToNext()) {
        val name = c.getString(0)
        val csv = c.getString(1)
        if (today1to7 in Proveedor.parseDaysCsv(csv)) {
          provsToday.add(name)
        }
      }
    }

    val now = System.currentTimeMillis()
    val in48h = now + 48L * 60L * 60L * 1000L
    var overdueCount = 0
    var dueSoonCount = 0
    db.rawQuery(
      """
      SELECT fecha_vencimiento
      FROM pedidos
      WHERE estado IN (?, ?) AND estado_pago != ? AND fecha_vencimiento IS NOT NULL
      """.trimIndent(),
      arrayOf(PedidoEstado.ENVIADO.name, PedidoEstado.RECIBIDO.name, EstadoPagoPedido.PAGADO.name),
    ).use { c ->
      while (c.moveToNext()) {
        val due = c.getLong(0)
        if (due < now) overdueCount++
        else if (due <= in48h) dueSoonCount++
      }
    }

    val outOfStockCount = db.rawQuery(
      "SELECT COUNT(*) FROM productos WHERE stock_pos IS NOT NULL AND stock_pos <= 0",
      null,
    ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    val lowStockCount = db.rawQuery(
      """
      SELECT COUNT(*) FROM productos pr
      LEFT JOIN isaac_pos_cache c ON c.producto_id = pr.isaac_pos_id
      WHERE pr.stock_pos IS NOT NULL
        AND pr.stock_pos > 0
        AND pr.stock_pos <= MAX(CAST(? AS REAL), COALESCE(c.stock_minimo, CAST(? AS REAL)))
      """.trimIndent(),
      arrayOf(threshold.toString(), threshold.toString()),
    ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    dbHelper.close()

    val lines = buildList {
      if (provsToday.isNotEmpty()) {
        val list = provsToday.take(3).joinToString(", ")
        val more = if (provsToday.size > 3) " +${provsToday.size - 3}" else ""
        add("Toca pedir hoy: $list$more")
      }
      if (overdueCount > 0) add("$overdueCount pago(s) vencido(s)")
      else if (dueSoonCount > 0) add("$dueSoonCount pago(s) vencen pronto")
      if (outOfStockCount > 0) add("$outOfStockCount producto(s) agotado(s) en Isaac POS")
      else if (lowStockCount > 0) add("$lowStockCount producto(s) por agotarse")
    }

    if (lines.isNotEmpty()) {
      showNotification(
        context = applicationContext,
        title = "Resumen de pedidos · Isaac Orders",
        body = lines.joinToString(" · "),
      )
    }

    return Result.success()
  }

  companion object {
    const val CHANNEL_ID = "isaac_orders_reminders"
    private const val WORK_NAME = "isaac_orders_daily_reminders"
    private const val NOTIF_ID = 4102

    fun ensureChannel(context: Context) {
      val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Recordatorios de pedidos y pagos",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Avisa los días de pedido a proveedores, vencimientos y productos agotados."
      }
      mgr.createNotificationChannel(channel)
    }

    fun scheduleDaily(context: Context, hourOfDay: Int, minute: Int) {
      val now = Calendar.getInstance()
      val target = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
        set(Calendar.MINUTE, minute.coerceIn(0, 59))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
      }
      val delayMs = (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
      val req = PeriodicWorkRequestBuilder<OrderReminderWorker>(24, TimeUnit.HOURS)
        .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
        .build()
      WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        WORK_NAME,
        ExistingPeriodicWorkPolicy.UPDATE,
        req,
      )
    }

    fun cancel(context: Context) {
      WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    fun showNotification(context: Context, title: String, body: String): Boolean {
      ensureChannel(context)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
      ) {
        return false
      }
      val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
      val pending = PendingIntent.getActivity(
        context,
        0,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      val notif = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setContentIntent(pending)
        .setAutoCancel(true)
        .build()
      NotificationManagerCompat.from(context).notify(NOTIF_ID, notif)
      return true
    }
  }
}
