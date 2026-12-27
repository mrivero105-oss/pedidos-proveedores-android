package com.pedidos.proveedores.data.local

import android.content.ContentValues
import android.database.Cursor
import androidx.core.database.getDoubleOrNull
import androidx.core.database.getIntOrNull
import androidx.core.database.getLongOrNull
import androidx.core.database.getStringOrNull
import com.pedidos.proveedores.domain.isaacpos.IsaacPosSyncMatcher
import com.pedidos.proveedores.domain.isaacpos.IsaacPosSyncSummary
import com.pedidos.proveedores.domain.isaacpos.RemoteProviderSeed
import com.pedidos.proveedores.domain.pricing.PricingIntelligenceEngine
import com.pedidos.proveedores.domain.reconcile.CatalogReconciliationLink
import com.pedidos.proveedores.domain.model.CatalogImportSaveResult
import com.pedidos.proveedores.domain.model.CatalogoArchivo
import com.pedidos.proveedores.domain.model.CatalogoFormato
import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.HabitualOrderSuggestion
import com.pedidos.proveedores.domain.model.HistorialPrecio
import com.pedidos.proveedores.domain.model.IsaacPosProducto
import com.pedidos.proveedores.domain.model.ModoImportacionCatalogo
import com.pedidos.proveedores.domain.model.ModoIvaCatalogo
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.model.PedidoPago
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.ProductoImportado
import com.pedidos.proveedores.domain.model.Proveedor
import com.pedidos.proveedores.domain.model.ProveedorResumen
import com.pedidos.proveedores.domain.model.RecepcionItemInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

interface PedidosRepository {
  val proveedoresResumen: StateFlow<List<ProveedorResumen>>
  val productos: StateFlow<List<Producto>>
  val catalogos: StateFlow<List<CatalogoArchivo>>
  val pedidos: StateFlow<List<Pedido>>
  val isaacPosProductos: StateFlow<List<IsaacPosProducto>>
  val historialPrecios: StateFlow<List<HistorialPrecio>>

  suspend fun refreshAll()
  suspend fun saveProveedor(proveedor: Proveedor): Long
  suspend fun updateProveedorLogo(proveedorId: Long, logoRuta: String?)
  suspend fun deleteProveedor(proveedorId: Long)

  suspend fun saveProducto(
    producto: Producto,
    pricingSettings: PricingSettings = PricingSettings(),
  ): Long
  suspend fun updateProductoPricingOverrides(
    productoId: Long,
    unidadesPorEmpaque: Double?,
    esGravado: Boolean?,
    pricingSettings: PricingSettings = PricingSettings(),
  )
  suspend fun deleteProducto(productoId: Long)

  suspend fun saveImportedCatalog(
    proveedorId: Long,
    nombreArchivo: String,
    formato: CatalogoFormato,
    rutaLocal: String,
    productosImportados: List<ProductoImportado>,
    modoImportacion: ModoImportacionCatalogo = ModoImportacionCatalogo.ACTUALIZAR_Y_AGREGAR,
    moneda: MonedaCatalogo = MonedaCatalogo.USD,
    tasaFijaBs: Double? = null,
    modoIva: ModoIvaCatalogo = ModoIvaCatalogo.INCLUIDO,
    porcentajeIva: Double = 16.0,
    pricingSettings: PricingSettings = PricingSettings(),
  ): CatalogImportSaveResult

  suspend fun updateCatalogPricingConfig(
    catalogoId: Long,
    moneda: MonedaCatalogo,
    tasaFijaBs: Double?,
    modoIva: ModoIvaCatalogo,
    porcentajeIva: Double,
    pricingSettings: PricingSettings = PricingSettings(),
  )

  suspend fun deleteCatalogo(catalogoId: Long, eliminarProductosAsociados: Boolean)

  fun setLowStockThreshold(threshold: Double)
  suspend fun loadSavedOrderDraftJson(): String?
  suspend fun saveOrderDraftJson(draftJson: String?)
  suspend fun loadAllOrderDraftsJson(): Map<Long, String>
  suspend fun saveOrderDraftForProveedor(proveedorId: Long, draftJson: String?)
  suspend fun addPedidoPago(pago: PedidoPago): Long
  suspend fun deletePedidoPago(pagoId: Long)

  suspend fun syncIsaacPosProducts(
    remoteProducts: List<IsaacPosProducto>,
    remoteProviders: List<RemoteProviderSeed> = emptyList(),
  ): IsaacPosSyncSummary
  suspend fun assignIsaacPosProductsToProveedor(
    proveedorId: Long,
    posProducts: List<IsaacPosProducto>,
  ): Int

  suspend fun updateIsaacPosCacheProvider(
    productoIds: List<String>,
    proveedorNombre: String,
    proveedorTelefono: String = "",
  )

  suspend fun reconcileCatalogLinks(
    proveedorId: Long,
    links: List<CatalogReconciliationLink>,
  ): Int

  suspend fun unlinkCatalogProductFromPos(localProductId: Long)

  suspend fun savePedido(pedido: Pedido): Long
  suspend fun saveMultiplePedidos(pedidos: List<Pedido>): List<Long>
  suspend fun updatePedidoEstado(pedidoId: Long, estado: PedidoEstado)
  suspend fun updatePedidoPago(
    pedidoId: Long,
    estadoPago: EstadoPagoPedido,
    montoPagado: Double,
    fechaVencimiento: Long?,
  )
  suspend fun savePedidoRecepcion(
    pedidoId: Long,
    itemsRecepcion: List<RecepcionItemInput>,
    notasRecepcion: String,
    actualizarCatalogoCostos: Boolean,
    pricingSettings: PricingSettings = PricingSettings(),
  ): Int
  suspend fun deletePedido(pedidoId: Long)

  // Consultas SQLite nativas de alto rendimiento (FTS4 + Vistas SQL)
  suspend fun searchProductsFts(
    query: String,
    proveedorId: Long? = null,
    limit: Int = 80,
  ): List<Producto>

  suspend fun getHabitualReorderSuggestions(
    proveedorId: Long,
    limit: Int = 40,
  ): List<HabitualOrderSuggestion>
}

class SqlitePedidosRepository(
  private val dbHelper: PedidosDbHelper,
  private val appFilesDir: File? = null,
  private val dbMutex: Mutex = Mutex(),
) : PedidosRepository {

  @Volatile
  private var lowStockThreshold: Double = 5.0

  override fun setLowStockThreshold(threshold: Double) {
    lowStockThreshold = threshold.coerceAtLeast(0.0)
  }

  override suspend fun loadSavedOrderDraftJson(): String? = withContext(Dispatchers.IO) {
    val db = dbHelper.readableDatabase
    db.rawQuery("SELECT draft_json FROM order_drafts ORDER BY updated_at DESC LIMIT 1", null).use { c ->
      if (c.moveToFirst()) return@withContext c.getString(0)
    }
    db.rawQuery("SELECT draft_json FROM order_draft WHERE id = 1", null).use { c ->
      if (c.moveToFirst()) c.getString(0) else null
    }
  }

  override suspend fun saveOrderDraftJson(draftJson: String?): Unit = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      if (draftJson.isNullOrBlank()) {
        db.delete("order_draft", "id = 1", null)
        db.delete("order_drafts", "proveedor_id = 0", null)
      } else {
        val cv = ContentValues().apply {
          put("id", 1)
          put("draft_json", draftJson)
          put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(
          "order_draft",
          null,
          cv,
          android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE,
        )
      }
    }
    Unit
  }

  override suspend fun loadAllOrderDraftsJson(): Map<Long, String> = withContext(Dispatchers.IO) {
    val result = linkedMapOf<Long, String>()
    val db = dbHelper.readableDatabase
    db.rawQuery("SELECT proveedor_id, draft_json FROM order_drafts ORDER BY updated_at DESC", null).use { c ->
      while (c.moveToNext()) {
        val provId = c.getLong(0)
        val raw = c.getString(1)
        if (raw.isNotBlank()) result[provId] = raw
      }
    }
    result
  }

  override suspend fun saveOrderDraftForProveedor(proveedorId: Long, draftJson: String?): Unit = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      if (draftJson.isNullOrBlank()) {
        db.delete("order_drafts", "proveedor_id = ?", arrayOf(proveedorId.toString()))
      } else {
        val cv = ContentValues().apply {
          put("proveedor_id", proveedorId)
          put("draft_json", draftJson)
          put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict(
          "order_drafts",
          null,
          cv,
          android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE,
        )
      }
    }
    Unit
  }

  override suspend fun addPedidoPago(pago: PedidoPago): Long = withContext(Dispatchers.IO) {
    require(pago.monto > 0.0 && pago.monto.isFinite()) { "El monto del abono debe ser mayor que 0." }
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      var newId = 0L
      db.beginTransaction()
      try {
        val cv = ContentValues().apply {
          put("pedido_id", pago.pedidoId)
          put("monto", pago.monto)
          put("moneda", pago.moneda.name)
          if (pago.tasaBcv != null && pago.tasaBcv > 0.0 && pago.tasaBcv.isFinite()) {
            put("tasa_bcv", pago.tasaBcv)
          } else {
            putNull("tasa_bcv")
          }
          put("metodo", pago.metodo.trim().ifBlank { "Transferencia" })
          put("referencia", pago.referencia.trim())
          if (!pago.comprobanteRuta.isNullOrBlank()) {
            put("comprobante_ruta", pago.comprobanteRuta.trim())
          } else {
            putNull("comprobante_ruta")
          }
          put("registrado_en", pago.registradoEn)
          put("notas", pago.notas.trim())
        }
        newId = db.insertOrThrow("pedido_pagos", null, cv)
        recalculatePedidoPaymentTotals(db, pago.pedidoId)
        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }
      reloadTables(pedidos = true, proveedores = true)
      newId
    }
  }

  override suspend fun deletePedidoPago(pagoId: Long): Unit = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      var receiptPath: String? = null
      db.beginTransaction()
      try {
        var pedidoId: Long? = null
        db.rawQuery(
          "SELECT pedido_id, comprobante_ruta FROM pedido_pagos WHERE id = ?",
          arrayOf(pagoId.toString()),
        ).use { c ->
          if (c.moveToFirst()) {
            pedidoId = c.getLong(0)
            receiptPath = c.getStringOrNull(1)
          }
        }
        db.delete("pedido_pagos", "id = ?", arrayOf(pagoId.toString()))
        if (pedidoId != null) {
          recalculatePedidoPaymentTotals(db, pedidoId)
        }
        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }
      receiptPath?.takeIf { it.isNotBlank() }?.let { path ->
        runCatching { File(path).delete() }
      }
      reloadTables(pedidos = true, proveedores = true)
    }
    Unit
  }

  private fun recalculatePedidoPaymentTotals(db: android.database.sqlite.SQLiteDatabase, pedidoId: Long) {
    var orderMoneda = MonedaCatalogo.USD
    var orderTotal = 0.0
    db.rawQuery(
      """
      SELECT p.moneda,
             COALESCE((
               SELECT SUM(
                 COALESCE(pi.costo_facturado, pi.precio_unitario, 0.0) *
                 CASE WHEN p.recibido_en IS NOT NULL THEN COALESCE(pi.cantidad_recibida, pi.cantidad) ELSE pi.cantidad END
               )
               FROM pedido_items pi
               WHERE pi.pedido_id = p.id
             ), 0.0)
      FROM pedidos p
      WHERE p.id = ?
      """.trimIndent(),
      arrayOf(pedidoId.toString()),
    ).use { c ->
      if (c.moveToFirst()) {
        orderMoneda = MonedaCatalogo.fromDb(c.getStringOrNull(0))
        orderTotal = c.getDouble(1)
      }
    }

    var sumPaid = 0.0
    db.rawQuery(
      "SELECT id, pedido_id, monto, moneda, tasa_bcv FROM pedido_pagos WHERE pedido_id = ?",
      arrayOf(pedidoId.toString()),
    ).use { c ->
      while (c.moveToNext()) {
        val payment = PedidoPago(
          id = c.getLong(0),
          pedidoId = c.getLong(1),
          monto = c.getDouble(2),
          moneda = MonedaCatalogo.fromDb(c.getStringOrNull(3)),
          tasaBcv = c.getDoubleOrNull(4),
        )
        sumPaid += payment.montoEnMonedaPedido(orderMoneda)
      }
    }
    val newEstado = when {
      orderTotal > 0.0 && sumPaid >= orderTotal - 0.005 -> EstadoPagoPedido.PAGADO
      sumPaid > 0.005 -> EstadoPagoPedido.ABONADO
      else -> EstadoPagoPedido.PENDIENTE
    }
    val cv = ContentValues().apply {
      put("monto_pagado", sumPaid.coerceAtLeast(0.0))
      put("estado_pago", newEstado.name)
    }
    db.update("pedidos", cv, "id = ?", arrayOf(pedidoId.toString()))
  }

  private val _proveedoresResumen = MutableStateFlow<List<ProveedorResumen>>(emptyList())
  override val proveedoresResumen: StateFlow<List<ProveedorResumen>> = _proveedoresResumen.asStateFlow()

  private val _productos = MutableStateFlow<List<Producto>>(emptyList())
  override val productos: StateFlow<List<Producto>> = _productos.asStateFlow()

  private val _catalogos = MutableStateFlow<List<CatalogoArchivo>>(emptyList())
  override val catalogos: StateFlow<List<CatalogoArchivo>> = _catalogos.asStateFlow()

  private val _pedidos = MutableStateFlow<List<Pedido>>(emptyList())
  override val pedidos: StateFlow<List<Pedido>> = _pedidos.asStateFlow()

  private val _isaacPosProductos = MutableStateFlow<List<IsaacPosProducto>>(emptyList())
  override val isaacPosProductos: StateFlow<List<IsaacPosProducto>> = _isaacPosProductos.asStateFlow()

  private val _historialPrecios = MutableStateFlow<List<HistorialPrecio>>(emptyList())
  override val historialPrecios: StateFlow<List<HistorialPrecio>> = _historialPrecios.asStateFlow()

  override suspend fun refreshAll() = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      reloadSync()
    }
  }

  override suspend fun saveProveedor(proveedor: Proveedor): Long = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      val values = ContentValues().apply {
        put("nombre", proveedor.nombre.trim())
        put("telefono_whatsapp", proveedor.telefonoWhatsApp.trim())
        put("notas", proveedor.notas.trim())
        if (proveedor.pedidoMinimoUsd != null && proveedor.pedidoMinimoUsd > 0.0) {
          put("pedido_minimo_usd", proveedor.pedidoMinimoUsd)
        } else {
          putNull("pedido_minimo_usd")
        }
        if (proveedor.pedidoMinimoBultos != null && proveedor.pedidoMinimoBultos > 0) {
          put("pedido_minimo_bultos", proveedor.pedidoMinimoBultos)
        } else {
          putNull("pedido_minimo_bultos")
        }
        put("dias_pedido", proveedor.diasPedido.trim())
        put("dias_despacho", proveedor.diasDespacho.trim())
        put("dias_credito", proveedor.diasCredito.coerceIn(0, 365))
        if (!proveedor.logoRuta.isNullOrBlank()) {
          put("logo_ruta", proveedor.logoRuta.trim())
        } else {
          putNull("logo_ruta")
        }
        if (proveedor.id == 0L) {
          put("creado_en", proveedor.creadoEn)
        }
      }
      var id = proveedor.id
      db.beginTransaction()
      try {
        id = if (proveedor.id == 0L) {
          db.insertOrThrow("proveedores", null, values)
        } else {
          db.update("proveedores", values, "id = ?", arrayOf(proveedor.id.toString()))
          val orderValues = ContentValues().apply {
            put("proveedor_nombre", proveedor.nombre.trim())
            put("proveedor_telefono", proveedor.telefonoWhatsApp.trim())
          }
          db.update(
            "pedidos",
            orderValues,
            "proveedor_id = ? AND estado = ?",
            arrayOf(proveedor.id.toString(), PedidoEstado.BORRADOR.name),
          )
          proveedor.id
        }
        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }
      reloadTables(proveedores = true, pedidos = proveedor.id != 0L)
      id
    }
  }

  override suspend fun updateProveedorLogo(proveedorId: Long, logoRuta: String?) = withContext(Dispatchers.IO) {
    val db = dbHelper.writableDatabase
    val prevLogo = db.rawQuery(
      "SELECT logo_ruta FROM proveedores WHERE id = ?",
      arrayOf(proveedorId.toString()),
    ).use { c ->
      if (c.moveToFirst()) c.getStringOrNull(0) else null
    }
    val cleanNew = logoRuta?.trim()?.takeIf { it.isNotBlank() }
    val cv = ContentValues().apply {
      if (cleanNew != null) put("logo_ruta", cleanNew) else putNull("logo_ruta")
    }
    db.update("proveedores", cv, "id = ?", arrayOf(proveedorId.toString()))
    if (!prevLogo.isNullOrBlank() && prevLogo != cleanNew) {
      runCatching { File(prevLogo).delete() }
    }
    reloadTables(proveedores = true)
  }

  override suspend fun deleteProveedor(proveedorId: Long) = withContext(Dispatchers.IO) {
    val db = dbHelper.writableDatabase
    val pathsToDelete = mutableListOf<String>()
    db.rawQuery("SELECT logo_ruta FROM proveedores WHERE id = ? AND logo_ruta IS NOT NULL", arrayOf(proveedorId.toString())).use { c ->
      while (c.moveToNext()) c.getStringOrNull(0)?.takeIf { it.isNotBlank() }?.let { pathsToDelete.add(it) }
    }
    db.rawQuery("SELECT ruta_local FROM catalogos WHERE proveedor_id = ?", arrayOf(proveedorId.toString())).use { c ->
      while (c.moveToNext()) pathsToDelete.add(c.getString(0))
    }
    db.rawQuery("SELECT imagen_ruta FROM productos WHERE proveedor_id = ? AND imagen_ruta IS NOT NULL", arrayOf(proveedorId.toString())).use { c ->
      while (c.moveToNext()) pathsToDelete.add(c.getString(0))
    }
    db.delete("proveedores", "id = ?", arrayOf(proveedorId.toString()))
    pathsToDelete.distinct().forEach { path -> runCatching { File(path).delete() } }
    appFilesDir?.let { base ->
      runCatching { File(base, "catalogos/prov_$proveedorId").deleteRecursively() }
    }
    reloadSync()
  }

  override suspend fun saveProducto(
    producto: Producto,
    pricingSettings: PricingSettings,
  ): Long = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      var id = producto.id
      var insertedHistory = false

      db.beginTransaction()
      try {
        val previousPrice = if (producto.id != 0L) {
          db.rawQuery("SELECT precio FROM productos WHERE id = ?", arrayOf(producto.id.toString())).use { c ->
            if (c.moveToFirst()) c.getDoubleOrNull(0) else null
          }
        } else null

        val values = ContentValues().apply {
          put("proveedor_id", producto.proveedorId)
          if (producto.catalogoId != null) put("catalogo_id", producto.catalogoId) else putNull("catalogo_id")
          put("codigo", producto.codigo.trim())
          put("nombre", producto.nombre.trim())
          put("unidad", producto.unidad.trim().ifBlank { "u" })
          if (producto.precio != null) put("precio", producto.precio) else putNull("precio")
          put("categoria", producto.categoria.trim())
          if (producto.imagenRuta != null) put("imagen_ruta", producto.imagenRuta) else putNull("imagen_ruta")
          if (producto.paginaPdf != null) put("pagina_pdf", producto.paginaPdf) else putNull("pagina_pdf")
          if (producto.stockPos != null) put("stock_pos", producto.stockPos) else putNull("stock_pos")
          if (producto.precioVentaPos != null) put("precio_venta_pos", producto.precioVentaPos) else putNull("precio_venta_pos")
          if (producto.isaacPosId != null) put("isaac_pos_id", producto.isaacPosId) else putNull("isaac_pos_id")
          if (producto.unidadesPorEmpaque != null && producto.unidadesPorEmpaque > 0.0) {
            put("unidades_por_empaque", producto.unidadesPorEmpaque)
          } else {
            putNull("unidades_por_empaque")
          }
          when (producto.esGravado) {
            true -> put("es_gravado", 1)
            false -> put("es_gravado", 0)
            null -> putNull("es_gravado")
          }
        }
        id = if (producto.id == 0L) {
          db.insertOrThrow("productos", null, values)
        } else {
          db.update("productos", values, "id = ?", arrayOf(producto.id.toString()))
          producto.id
        }

        val newPrice = producto.precio
        if (newPrice != null && newPrice > 0.0 && (previousPrice == null || abs(newPrice - previousPrice) >= 0.005)) {
          val savedProd = producto.copy(id = id)
          val cat = savedProd.catalogoId?.let { catId -> loadCatalogoById(db, catId) }
          val pos = savedProd.isaacPosId?.let { posId -> loadIsaacPosById(db, posId) }
          val (unitUsd, tasaUsada) = PricingIntelligenceEngine.computeEffectiveUnitCostUsd(
            rawPrice = newPrice,
            producto = savedProd,
            catalogo = cat,
            posProduct = pos,
            settings = pricingSettings,
          )
          if (unitUsd != null && unitUsd > 0.0) {
            insertPriceHistoryRow(
              db = db,
              proveedorId = savedProd.proveedorId,
              productoId = id,
              isaacPosId = savedProd.isaacPosId,
              catalogoId = savedProd.catalogoId,
              nombreProducto = savedProd.nombre.trim(),
              unidad = savedProd.unidad.trim().ifBlank { "u" },
              precioOriginal = newPrice,
              moneda = cat?.moneda ?: MonedaCatalogo.USD,
              tasaUsadaBs = tasaUsada,
              costoUnitarioUsd = unitUsd,
              registradoEn = System.currentTimeMillis(),
            )
            insertedHistory = true
          }
        }
        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }

      reloadTables(productos = true, proveedores = true, historial = insertedHistory)
      id
    }
  }

  override suspend fun updateProductoPricingOverrides(
    productoId: Long,
    unidadesPorEmpaque: Double?,
    esGravado: Boolean?,
    pricingSettings: PricingSettings,
  ) = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      var recalculatedHistory = false
      db.beginTransaction()
      try {
        val cv = ContentValues().apply {
          if (unidadesPorEmpaque != null && unidadesPorEmpaque > 0.0 && unidadesPorEmpaque.isFinite()) {
            put("unidades_por_empaque", unidadesPorEmpaque)
          } else {
            putNull("unidades_por_empaque")
          }
          when (esGravado) {
            true -> put("es_gravado", 1)
            false -> put("es_gravado", 0)
            null -> putNull("es_gravado")
          }
        }
        db.update("productos", cv, "id = ?", arrayOf(productoId.toString()))

        // Recalibrar historial_precios del producto para no disparar falsas variaciones de costo
        val updatedProd = db.rawQuery(
          """
          SELECT id, proveedor_id, catalogo_id, codigo, nombre, unidad, precio, categoria,
                 imagen_ruta, pagina_pdf, stock_pos, precio_venta_pos, isaac_pos_id,
                 unidades_por_empaque, es_gravado
          FROM productos WHERE id = ?
          """.trimIndent(),
          arrayOf(productoId.toString()),
        ).use { c -> if (c.moveToFirst()) c.toProducto() else null }

        if (updatedProd != null) {
          val cat = updatedProd.catalogoId?.let { loadCatalogoById(db, it) }
          val pos = updatedProd.isaacPosId?.let { loadIsaacPosById(db, it) }
          val rowsToUpdate = mutableListOf<Pair<Long, Double>>()
          db.rawQuery(
            "SELECT id, precio_original FROM historial_precios WHERE producto_id = ?",
            arrayOf(productoId.toString()),
          ).use { c ->
            while (c.moveToNext()) {
              val hId = c.getLong(0)
              val rawPrice = c.getDouble(1)
              val (newUnitUsd, _) = PricingIntelligenceEngine.computeEffectiveUnitCostUsd(
                rawPrice = rawPrice,
                producto = updatedProd,
                catalogo = cat,
                posProduct = pos,
                settings = pricingSettings,
              )
              if (newUnitUsd != null && newUnitUsd > 0.0) {
                rowsToUpdate.add(hId to newUnitUsd)
              }
            }
          }
          for ((hId, newUnitUsd) in rowsToUpdate) {
            val hCv = ContentValues().apply { put("costo_unitario_usd", newUnitUsd) }
            db.update("historial_precios", hCv, "id = ?", arrayOf(hId.toString()))
            recalculatedHistory = true
          }
        }

        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }
      reloadTables(productos = true, historial = recalculatedHistory)
    }
  }

  override suspend fun deleteProducto(productoId: Long) = withContext(Dispatchers.IO) {
    val db = dbHelper.writableDatabase
    val imgPath = db.rawQuery("SELECT imagen_ruta FROM productos WHERE id = ?", arrayOf(productoId.toString())).use { c ->
      if (c.moveToFirst()) c.getStringOrNull(0) else null
    }
    db.delete("productos", "id = ?", arrayOf(productoId.toString()))
    if (!imgPath.isNullOrBlank()) {
      val stillUsed = db.rawQuery("SELECT COUNT(*) FROM productos WHERE imagen_ruta = ?", arrayOf(imgPath)).use { c ->
        if (c.moveToFirst()) c.getInt(0) > 0 else false
      }
      if (!stillUsed) {
        runCatching { File(imgPath).delete() }
      }
    }
    reloadTables(productos = true, proveedores = true)
  }

  override suspend fun saveImportedCatalog(
    proveedorId: Long,
    nombreArchivo: String,
    formato: CatalogoFormato,
    rutaLocal: String,
    productosImportados: List<ProductoImportado>,
    modoImportacion: ModoImportacionCatalogo,
    moneda: MonedaCatalogo,
    tasaFijaBs: Double?,
    modoIva: ModoIvaCatalogo,
    porcentajeIva: Double,
    pricingSettings: PricingSettings,
  ): CatalogImportSaveResult = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      val seleccionados = productosImportados.filter { it.seleccionado && it.nombre.isNotBlank() }
      val replaceAll = modoImportacion == ModoImportacionCatalogo.REEMPLAZAR_TODO
      val now = System.currentTimeMillis()
      var catalogoId = 0L
      var updatedCount = 0
      var insertedCount = 0
      var unlinkedCount = 0
      val obsoleteImagePaths = mutableListOf<String>()

      db.beginTransaction()
      try {
        val posById = loadIsaacPosCache(db).associateBy { it.productoId }
        val existingForProv = loadProductos(db).filter { it.proveedorId == proveedorId }
        val existingByCode = existingForProv
          .filter { it.codigo.isNotBlank() }
          .associateBy { it.codigo.trim().lowercase() }
          .toMutableMap()
        val existingByName = existingForProv
          .associateBy { IsaacPosSyncMatcher.normalizeKey(it.nombre) }
          .toMutableMap()
        val keptProductIds = mutableSetOf<Long>()

        val cleanTasaFija = tasaFijaBs?.takeIf { moneda == MonedaCatalogo.VES && it > 0.0 && it.isFinite() }
        val safeIva = porcentajeIva.coerceIn(0.0, 50.0)
        val catValues = ContentValues().apply {
          put("proveedor_id", proveedorId)
          put("nombre_archivo", nombreArchivo)
          put("formato", formato.name)
          put("ruta_local", rutaLocal)
          put("productos_importados", seleccionados.size)
          put("importado_en", now)
          put("moneda", moneda.name)
          if (cleanTasaFija != null) put("tasa_fija_bs", cleanTasaFija) else putNull("tasa_fija_bs")
          put("modo_iva", modoIva.name)
          put("porcentaje_iva", safeIva)
        }
        catalogoId = db.insertOrThrow("catalogos", null, catValues)

        val newCatalogModel = CatalogoArchivo(
          id = catalogoId,
          proveedorId = proveedorId,
          nombreArchivo = nombreArchivo,
          formato = formato,
          rutaLocal = rutaLocal,
          productosImportados = seleccionados.size,
          importadoEn = now,
          moneda = moneda,
          tasaFijaBs = cleanTasaFija,
          modoIva = modoIva,
          porcentajeIva = safeIva,
        )

        for (item in seleccionados) {
          val codeKey = item.codigo.trim().lowercase()
          val nameKey = IsaacPosSyncMatcher.normalizeKey(item.nombre)
          val prevMatch = codeKey.takeIf { it.isNotBlank() }?.let { existingByCode[it] }
            ?: existingByName[nameKey]

          if (prevMatch != null) {
            // Actualizar en sitio (tanto en ACTUALIZAR_Y_AGREGAR como en REEMPLAZAR_TODO)
            // para preservar producto_id en pedido_items (v_repedido_habitual), vínculo POS y foto previa
            val newUnit = item.unidad.trim().ifBlank { "u" }
            val finalUnit = if (newUnit.equals("u", true) && !prevMatch.unidad.equals("u", true)) {
              prevMatch.unidad
            } else {
              newUnit
            }
            val finalCode = if (prevMatch.codigo.isBlank() && item.codigo.isNotBlank()) item.codigo.trim() else prevMatch.codigo
            val finalName = if (replaceAll) item.nombre.trim() else prevMatch.nombre
            val finalCategory = if (item.categoria.isNotBlank()) item.categoria.trim() else prevMatch.categoria
            val finalImage = item.imagenRuta?.takeIf { it.isNotBlank() } ?: prevMatch.imagenRuta
            val finalPrice = item.precio ?: if (replaceAll) null else prevMatch.precio

            val updValues = ContentValues().apply {
              put("catalogo_id", catalogoId)
              put("codigo", finalCode)
              put("nombre", finalName)
              put("unidad", finalUnit)
              put("categoria", finalCategory)
              if (finalPrice != null) put("precio", finalPrice) else putNull("precio")
              if (finalImage != null) put("imagen_ruta", finalImage) else putNull("imagen_ruta")
              if (item.paginaPdf != null) put("pagina_pdf", item.paginaPdf)
            }
            db.update("productos", updValues, "id = ?", arrayOf(prevMatch.id.toString()))
            keptProductIds.add(prevMatch.id)
            updatedCount++
            if (prevMatch.isaacPosId.isNullOrBlank()) {
              unlinkedCount++
            }

            val updatedProd = prevMatch.copy(
              catalogoId = catalogoId,
              codigo = finalCode,
              nombre = finalName,
              unidad = finalUnit,
              categoria = finalCategory,
              precio = finalPrice,
              imagenRuta = finalImage,
            )
            if (finalCode.isNotBlank()) existingByCode[finalCode.lowercase()] = updatedProd
            existingByName[nameKey] = updatedProd

            val price = item.precio
            if (price != null && price > 0.0) {
              val pos = prevMatch.isaacPosId?.let { posById[it] }
              val (unitUsd, tasaUsada) = PricingIntelligenceEngine.computeEffectiveUnitCostUsd(
                rawPrice = price,
                producto = updatedProd,
                catalogo = newCatalogModel,
                posProduct = pos,
                settings = pricingSettings,
              )
              if (unitUsd != null && unitUsd > 0.0) {
                insertPriceHistoryRow(
                  db = db,
                  proveedorId = proveedorId,
                  productoId = prevMatch.id,
                  isaacPosId = prevMatch.isaacPosId,
                  catalogoId = catalogoId,
                  nombreProducto = updatedProd.nombre,
                  unidad = finalUnit,
                  precioOriginal = price,
                  moneda = moneda,
                  tasaUsadaBs = tasaUsada,
                  costoUnitarioUsd = unitUsd,
                  registradoEn = now,
                )
              }
            }
            continue
          }

          // Inserción nueva
          val finalUnit = item.unidad.trim().ifBlank { "u" }
          val prodValues = ContentValues().apply {
            put("proveedor_id", proveedorId)
            put("catalogo_id", catalogoId)
            put("codigo", item.codigo.trim())
            put("nombre", item.nombre.trim())
            put("unidad", finalUnit)
            if (item.precio != null) put("precio", item.precio) else putNull("precio")
            put("categoria", item.categoria.trim())
            if (item.imagenRuta != null) put("imagen_ruta", item.imagenRuta) else putNull("imagen_ruta")
            if (item.paginaPdf != null) put("pagina_pdf", item.paginaPdf) else putNull("pagina_pdf")
          }
          val newProdId = db.insertOrThrow("productos", null, prodValues)
          keptProductIds.add(newProdId)
          insertedCount++
          unlinkedCount++

          val insertedProd = Producto(
            id = newProdId,
            proveedorId = proveedorId,
            catalogoId = catalogoId,
            codigo = item.codigo.trim(),
            nombre = item.nombre.trim(),
            unidad = finalUnit,
            precio = item.precio,
            categoria = item.categoria.trim(),
          )
          if (codeKey.isNotBlank()) existingByCode[codeKey] = insertedProd
          existingByName[nameKey] = insertedProd

          val price = item.precio
          if (price != null && price > 0.0) {
            val (unitUsd, tasaUsada) = PricingIntelligenceEngine.computeEffectiveUnitCostUsd(
              rawPrice = price,
              producto = insertedProd,
              catalogo = newCatalogModel,
              posProduct = null,
              settings = pricingSettings,
            )
            if (unitUsd != null && unitUsd > 0.0) {
              insertPriceHistoryRow(
                db = db,
                proveedorId = proveedorId,
                productoId = newProdId,
                isaacPosId = null,
                catalogoId = catalogoId,
                nombreProducto = item.nombre.trim(),
                unidad = finalUnit,
                precioOriginal = price,
                moneda = moneda,
                tasaUsadaBs = tasaUsada,
                costoUnitarioUsd = unitUsd,
                registradoEn = now,
              )
            }
          }
        }

        // En REEMPLAZAR_TODO, eliminar únicamente los productos antiguos que ya no existen en el nuevo catálogo
        if (replaceAll) {
          val removed = existingForProv.filter { it.id !in keptProductIds }
          for (oldProd in removed) {
            db.delete("productos", "id = ?", arrayOf(oldProd.id.toString()))
            oldProd.imagenRuta?.takeIf { it.isNotBlank() }?.let { path ->
              val stillUsed = db.rawQuery("SELECT COUNT(*) FROM productos WHERE imagen_ruta = ?", arrayOf(path)).use { c ->
                if (c.moveToFirst()) c.getInt(0) > 0 else false
              }
              if (!stillUsed) obsoleteImagePaths.add(path)
            }
          }
        }

        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }

      obsoleteImagePaths.distinct().forEach { path -> runCatching { File(path).delete() } }

      reloadSync()
      CatalogImportSaveResult(
        catalogoId = catalogoId,
        updatedCount = updatedCount,
        insertedCount = insertedCount,
        unlinkedCount = unlinkedCount,
      )
    }
  }

  override suspend fun updateCatalogPricingConfig(
    catalogoId: Long,
    moneda: MonedaCatalogo,
    tasaFijaBs: Double?,
    modoIva: ModoIvaCatalogo,
    porcentajeIva: Double,
    pricingSettings: PricingSettings,
  ) = withContext(Dispatchers.IO) {
    val db = dbHelper.writableDatabase
    val cleanTasaFija = tasaFijaBs?.takeIf { moneda == MonedaCatalogo.VES && it > 0.0 && it.isFinite() }
    val safeIva = porcentajeIva.coerceIn(0.0, 50.0)
    val cv = ContentValues().apply {
      put("moneda", moneda.name)
      if (cleanTasaFija != null) put("tasa_fija_bs", cleanTasaFija) else putNull("tasa_fija_bs")
      put("modo_iva", modoIva.name)
      put("porcentaje_iva", safeIva)
    }

    val allProdsById = loadProductos(db).associateBy { it.id }
    val posById = loadIsaacPosCache(db).associateBy { it.productoId }
    val updatedCatalog = loadCatalogos(db).firstOrNull { it.id == catalogoId }?.copy(
      moneda = moneda,
      tasaFijaBs = cleanTasaFija,
      modoIva = modoIva,
      porcentajeIva = safeIva,
    )

    db.beginTransaction()
    try {
      db.update("catalogos", cv, "id = ?", arrayOf(catalogoId.toString()))

      // Recalibrar historial_precios asociado a este catálogo para evitar falsas alertas de subida
      if (updatedCatalog != null) {
        val histRows = mutableListOf<Triple<Long, Long?, Double>>()
        db.rawQuery(
          "SELECT id, producto_id, precio_original FROM historial_precios WHERE catalogo_id = ?",
          arrayOf(catalogoId.toString()),
        ).use { c ->
          while (c.moveToNext()) {
            histRows.add(Triple(c.getLong(0), c.getLongOrNull(1), c.getDouble(2)))
          }
        }
        for ((histId, prodId, rawPrice) in histRows) {
          val prod = prodId?.let { allProdsById[it] } ?: continue
          val pos = prod.isaacPosId?.let { posById[it] }
          val (unitUsd, tasaUsada) = PricingIntelligenceEngine.computeEffectiveUnitCostUsd(
            rawPrice = rawPrice,
            producto = prod,
            catalogo = updatedCatalog,
            posProduct = pos,
            settings = pricingSettings,
          )
          if (unitUsd != null && unitUsd > 0.0) {
            val hcv = ContentValues().apply {
              put("moneda", moneda.name)
              if (tasaUsada != null && tasaUsada > 0.0) put("tasa_usada_bs", tasaUsada) else putNull("tasa_usada_bs")
              put("costo_unitario_usd", unitUsd)
            }
            db.update("historial_precios", hcv, "id = ?", arrayOf(histId.toString()))
          }
        }
      }

      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
    reloadSync()
  }

  override suspend fun deleteCatalogo(catalogoId: Long, eliminarProductosAsociados: Boolean) =
    withContext(Dispatchers.IO) {
      val db = dbHelper.writableDatabase
      var ruta: String? = null
      db.rawQuery("SELECT ruta_local FROM catalogos WHERE id = ?", arrayOf(catalogoId.toString())).use { c ->
        if (c.moveToFirst()) ruta = c.getString(0)
      }
      val orphanImages = mutableListOf<String>()
      if (eliminarProductosAsociados) {
        db.rawQuery(
          "SELECT imagen_ruta FROM productos WHERE catalogo_id = ? AND imagen_ruta IS NOT NULL",
          arrayOf(catalogoId.toString()),
        ).use { c ->
          while (c.moveToNext()) {
            c.getStringOrNull(0)?.takeIf { it.isNotBlank() }?.let { orphanImages.add(it) }
          }
        }
      }
      db.beginTransaction()
      try {
        if (eliminarProductosAsociados) {
          db.delete("productos", "catalogo_id = ?", arrayOf(catalogoId.toString()))
        }
        db.delete("catalogos", "id = ?", arrayOf(catalogoId.toString()))
        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }
      ruta?.let { r ->
        val f = File(r)
        runCatching { f.delete() }
        // Limpiar carpetas de miniaturas asociadas a PDF o lotes multi-imagen
        val parent = f.parentFile
        if (parent != null) {
          runCatching { File(parent, "thumbs_${f.nameWithoutExtension}").deleteRecursively() }
          if (parent.name.startsWith("imgs_")) {
            val suffix = parent.name.removePrefix("imgs_")
            runCatching { parent.deleteRecursively() }
            parent.parentFile?.let { grand ->
              runCatching { File(grand, "thumbs_$suffix").deleteRecursively() }
            }
          }
        }
      }
      orphanImages.distinct().forEach { imgPath ->
        val stillUsed = db.rawQuery("SELECT COUNT(*) FROM productos WHERE imagen_ruta = ?", arrayOf(imgPath)).use { c ->
          if (c.moveToFirst()) c.getInt(0) > 0 else false
        }
        if (!stillUsed) runCatching { File(imgPath).delete() }
      }
      reloadSync()
    }

  override suspend fun syncIsaacPosProducts(
    remoteProducts: List<IsaacPosProducto>,
    remoteProviders: List<RemoteProviderSeed>,
  ): IsaacPosSyncSummary =
    withContext(Dispatchers.IO) {
      dbMutex.withLock {
      val db = dbHelper.writableDatabase
      val existingProviders = loadProveedoresBasic(db)
      val existingProducts = loadProductos(db)

      val plan = IsaacPosSyncMatcher.computeSyncPlan(
        remoteProducts = remoteProducts,
        localProveedores = existingProviders,
        localProductos = existingProducts,
        remoteProviders = remoteProviders,
      )

      db.beginTransaction()
      try {
        // 1. Reemplazar caché offline de Isaac POS (incluye con proveedor y sin proveedor para poder organizarlos)
        db.delete("isaac_pos_cache", null, null)
        val cacheStmt = db.compileStatement(
          """
          INSERT OR REPLACE INTO isaac_pos_cache (
            producto_id, sucursal_id, codigo_barra, nombre, categoria, precio_venta,
            stock_actual, proveedor_nombre_remoto, proveedor_telefono_remoto,
            unidad_pedido, costo_unitario, stock_minimo, sincronizado_en
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """.trimIndent()
        )
        try {
          for (pos in remoteProducts) {
            cacheStmt.clearBindings()
            cacheStmt.bindString(1, pos.productoId)
            cacheStmt.bindString(2, pos.sucursalId)
            cacheStmt.bindString(3, pos.codigoBarra)
            cacheStmt.bindString(4, pos.nombre)
            cacheStmt.bindString(5, "")
            if (pos.precioVenta != null) cacheStmt.bindDouble(6, pos.precioVenta) else cacheStmt.bindNull(6)
            cacheStmt.bindDouble(7, pos.stockActual)
            cacheStmt.bindString(8, pos.proveedorNombreRemoto)
            cacheStmt.bindString(9, pos.proveedorTelefonoRemoto)
            cacheStmt.bindString(10, pos.unidadPedido)
            if (pos.costoUnitario != null) cacheStmt.bindDouble(11, pos.costoUnitario) else cacheStmt.bindNull(11)
            cacheStmt.bindDouble(12, pos.stockMinimo)
            cacheStmt.bindLong(13, pos.sincronizadoEn)
            cacheStmt.executeInsert()
          }
        } finally {
          cacheStmt.close()
        }

        // 2. Actualizar stock y vínculo de productos locales emparejados (limpiando categorías previas de POS)
        for (upd in plan.localProductUpdates) {
          val cv = ContentValues().apply {
            put("stock_pos", upd.stockPos)
            if (upd.precioVentaPos != null) put("precio_venta_pos", upd.precioVentaPos)
            put("isaac_pos_id", upd.isaacPosId)
            if (upd.newCostIfMissing != null) put("precio", upd.newCostIfMissing)
            if (upd.newUnitIfGeneric != null) put("unidad", upd.newUnitIfGeneric)
          }
          db.update("productos", cv, "id = ?", arrayOf(upd.localProductId.toString()))
        }
        // Limpiar categorías heredadas de Isaac POS en productos sincronizados sin catálogo local
        val clearCatCv = ContentValues().apply { put("categoria", "") }
        db.update("productos", clearCatCv, "catalogo_id IS NULL AND isaac_pos_id IS NOT NULL", null)

        // 3. Crear todos los proveedores activos de Isaac POS (cloud_proveedores) y completar WhatsApp faltantes
        val provIdByNormName = existingProviders
          .associate { IsaacPosSyncMatcher.normalizeKey(it.nombre) to it.id }
          .toMutableMap()
        for (newProv in plan.providersToCreate) {
          val key = IsaacPosSyncMatcher.normalizeKey(newProv.nombre)
          if (!provIdByNormName.containsKey(key)) {
            val cv = ContentValues().apply {
              put("nombre", newProv.nombre.trim())
              put("telefono_whatsapp", newProv.telefonoWhatsApp.trim())
              put("notas", newProv.notas.trim().ifBlank { "Sincronizado desde Isaac POS" })
              put("creado_en", System.currentTimeMillis())
            }
            val id = db.insertOrThrow("proveedores", null, cv)
            provIdByNormName[key] = id
          }
        }
        for (phoneUpd in plan.providersToUpdatePhone) {
          val cv = ContentValues().apply { put("telefono_whatsapp", phoneUpd.telefonoWhatsApp) }
          db.update("proveedores", cv, "id = ?", arrayOf(phoneUpd.proveedorId.toString()))
        }

        for (insertItem in plan.productsToInsertByProviderName) {
          val provId = provIdByNormName[IsaacPosSyncMatcher.normalizeKey(insertItem.providerName)] ?: continue
          val pos = insertItem.posProduct
          val cv = ContentValues().apply {
            put("proveedor_id", provId)
            putNull("catalogo_id")
            put("codigo", pos.codigoBarra)
            put("nombre", pos.nombre)
            put("unidad", pos.unidadPedido.ifBlank { "u" })
            if (pos.costoUnitario != null) put("precio", pos.costoUnitario) else putNull("precio")
            put("categoria", "")
            put("stock_pos", pos.stockActual)
            if (pos.precioVenta != null) put("precio_venta_pos", pos.precioVenta) else putNull("precio_venta_pos")
            put("isaac_pos_id", pos.productoId)
          }
          db.insertOrThrow("productos", null, cv)
        }

        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }

      reloadSync()
      plan.summary
      }
    }

  override suspend fun assignIsaacPosProductsToProveedor(
    proveedorId: Long,
    posProducts: List<IsaacPosProducto>,
  ): Int = withContext(Dispatchers.IO) {
    if (posProducts.isEmpty()) return@withContext 0
    val db = dbHelper.writableDatabase
    val existingForProv = loadProductos(db).filter { it.proveedorId == proveedorId }
    val existingByPosId = existingForProv.mapNotNull { p -> p.isaacPosId?.let { it to p } }.toMap()
    val existingByCode = existingForProv.filter { it.codigo.isNotBlank() }.associateBy { it.codigo.trim().lowercase() }

    var addedOrUpdated = 0
    db.beginTransaction()
    try {
      for (pos in posProducts) {
        val existing = existingByPosId[pos.productoId]
          ?: pos.codigoBarra.takeIf { it.isNotBlank() }?.let { existingByCode[it.trim().lowercase()] }

        if (existing != null) {
          val cv = ContentValues().apply {
            put("stock_pos", pos.stockActual)
            if (pos.precioVenta != null) put("precio_venta_pos", pos.precioVenta)
            put("isaac_pos_id", pos.productoId)
            if (existing.precio == null && pos.costoUnitario != null) put("precio", pos.costoUnitario)
          }
          db.update("productos", cv, "id = ?", arrayOf(existing.id.toString()))
        } else {
          val cv = ContentValues().apply {
            put("proveedor_id", proveedorId)
            putNull("catalogo_id")
            put("codigo", pos.codigoBarra)
            put("nombre", pos.nombre)
            put("unidad", pos.unidadPedido.ifBlank { "u" })
            if (pos.costoUnitario != null) put("precio", pos.costoUnitario) else putNull("precio")
            put("categoria", "")
            put("stock_pos", pos.stockActual)
            if (pos.precioVenta != null) put("precio_venta_pos", pos.precioVenta) else putNull("precio_venta_pos")
            put("isaac_pos_id", pos.productoId)
          }
          db.insertOrThrow("productos", null, cv)
        }
        addedOrUpdated++
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }

    reloadSync()
    addedOrUpdated
  }

  override suspend fun updateIsaacPosCacheProvider(
    productoIds: List<String>,
    proveedorNombre: String,
    proveedorTelefono: String,
  ) = withContext(Dispatchers.IO) {
    val cleanIds = productoIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (cleanIds.isEmpty()) return@withContext
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
      put("proveedor_nombre_remoto", proveedorNombre.trim())
      if (proveedorTelefono.isNotBlank()) put("proveedor_telefono_remoto", proveedorTelefono.trim())
    }
    db.beginTransaction()
    try {
      for (pid in cleanIds) {
        db.update("isaac_pos_cache", cv, "producto_id = ?", arrayOf(pid))
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
    reloadTables(isaacPos = true)
  }

  override suspend fun reconcileCatalogLinks(
    proveedorId: Long,
    links: List<CatalogReconciliationLink>,
  ): Int = withContext(Dispatchers.IO) {
    if (links.isEmpty()) return@withContext 0
    val db = dbHelper.writableDatabase
    val existingById = loadProductos(db)
      .filter { it.proveedorId == proveedorId }
      .associateBy { it.id }
      .toMutableMap()

    var reconciledCount = 0
    db.beginTransaction()
    try {
      for (link in links) {
        val local = existingById[link.localProductId] ?: continue
        val pos = link.posProduct

        // Detectar duplicado previo con el mismo isaac_pos_id en este proveedor para fusionar sin perder historial
        val duplicate = existingById.values.firstOrNull { other ->
          other.id != local.id && other.isaacPosId == pos.productoId
        }

        val cv = ContentValues().apply {
          put("isaac_pos_id", pos.productoId)
          put("stock_pos", pos.stockActual)
          if (pos.precioVenta != null) put("precio_venta_pos", pos.precioVenta)
          if (local.codigo.isBlank() && pos.codigoBarra.isNotBlank()) {
            put("codigo", pos.codigoBarra)
          }
          if (local.precio == null) {
            val fallbackPrice = pos.costoUnitario ?: duplicate?.precio
            if (fallbackPrice != null) put("precio", fallbackPrice)
          }
          val remoteUnit = pos.unidadPedido.trim()
          if (local.unidad.trim().equals("u", ignoreCase = true) &&
            remoteUnit.isNotBlank() &&
            !remoteUnit.equals("u", ignoreCase = true)
          ) {
            put("unidad", remoteUnit)
          }
          val duplicateImage = duplicate?.imagenRuta
          if (local.imagenRuta.isNullOrBlank() && !duplicateImage.isNullOrBlank()) {
            put("imagen_ruta", duplicateImage)
          }
        }
        db.update("productos", cv, "id = ?", arrayOf(local.id.toString()))

        if (duplicate != null) {
          val relinkCv = ContentValues().apply { put("producto_id", local.id) }
          db.update("pedido_items", relinkCv, "producto_id = ?", arrayOf(duplicate.id.toString()))
          db.update("historial_precios", relinkCv, "producto_id = ?", arrayOf(duplicate.id.toString()))
          db.delete("productos", "id = ?", arrayOf(duplicate.id.toString()))
          existingById.remove(duplicate.id)
        }

        // Propagar isaac_pos_id al historial de precios de este producto
        val histPosCv = ContentValues().apply { put("isaac_pos_id", pos.productoId) }
        db.update(
          "historial_precios",
          histPosCv,
          "producto_id = ? AND (isaac_pos_id IS NULL OR isaac_pos_id = '')",
          arrayOf(local.id.toString()),
        )

        existingById[local.id] = local.copy(
          isaacPosId = pos.productoId,
          stockPos = pos.stockActual,
          precioVentaPos = pos.precioVenta,
        )
        reconciledCount++
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }

    reloadSync()
    reconciledCount
  }

  override suspend fun unlinkCatalogProductFromPos(localProductId: Long) = withContext(Dispatchers.IO) {
    val db = dbHelper.writableDatabase
    val cv = ContentValues().apply {
      putNull("isaac_pos_id")
      putNull("stock_pos")
      putNull("precio_venta_pos")
    }
    db.update("productos", cv, "id = ?", arrayOf(localProductId.toString()))
    reloadSync()
  }

  override suspend fun savePedido(pedido: Pedido): Long = withContext(Dispatchers.IO) {
    dbMutex.withLock {
    val db = dbHelper.writableDatabase
    var savedId = pedido.id
    db.beginTransaction()
    try {
      val resolvedOc = pedido.numeroOc.ifBlank {
        if (savedId != 0L) loadExistingOcNumber(db, savedId) else ""
      }.ifBlank { generateNextOcNumber(db, pedido.creadoEn) }

      val resolvedDueDate = pedido.fechaVencimiento ?: computeDueDateForOrder(
        db = db,
        proveedorId = pedido.proveedorId,
        estado = pedido.estado,
        baseTimestamp = pedido.enviadoEn ?: pedido.creadoEn,
      )

      val values = ContentValues().apply {
        put("proveedor_id", pedido.proveedorId)
        put("proveedor_nombre", pedido.proveedorNombre)
        put("proveedor_telefono", pedido.proveedorTelefono)
        put("estado", pedido.estado.name)
        put("notas", pedido.notas.trim())
        put("incluir_precios", if (pedido.incluirPrecios) 1 else 0)
        if (savedId == 0L) {
          put("creado_en", pedido.creadoEn)
        }
        if (pedido.enviadoEn != null) put("enviado_en", pedido.enviadoEn) else putNull("enviado_en")
        put("numero_oc", resolvedOc)
        put("estado_pago", pedido.estadoPago.name)
        put("monto_pagado", pedido.montoPagado.coerceAtLeast(0.0))
        if (resolvedDueDate != null) put("fecha_vencimiento", resolvedDueDate) else putNull("fecha_vencimiento")
        put("moneda", pedido.moneda.name)
        if (pedido.tasaAplicadaBs != null && pedido.tasaAplicadaBs > 0.0) {
          put("tasa_aplicada_bs", pedido.tasaAplicadaBs)
        } else {
          putNull("tasa_aplicada_bs")
        }
      }
      if (savedId == 0L) {
        savedId = db.insertOrThrow("pedidos", null, values)
      } else {
        db.update("pedidos", values, "id = ?", arrayOf(savedId.toString()))
        db.delete("pedido_items", "pedido_id = ?", arrayOf(savedId.toString()))
      }

      for (item in pedido.items) {
        val itemValues = ContentValues().apply {
          put("pedido_id", savedId)
          if (item.productoId != null) put("producto_id", item.productoId) else putNull("producto_id")
          put("codigo", item.codigo)
          put("nombre", item.nombre)
          put("unidad", item.unidad)
          if (item.precioUnitario != null) put("precio_unitario", item.precioUnitario) else putNull("precio_unitario")
          put("cantidad", item.cantidad)
          if (item.cantidadRecibida != null) put("cantidad_recibida", item.cantidadRecibida) else putNull("cantidad_recibida")
          if (item.costoFacturado != null) put("costo_facturado", item.costoFacturado) else putNull("costo_facturado")
        }
        db.insertOrThrow("pedido_items", null, itemValues)
      }

      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
    reloadTables(pedidos = true, proveedores = true)
    savedId
    }
  }

  override suspend fun saveMultiplePedidos(pedidos: List<Pedido>): List<Long> = withContext(Dispatchers.IO) {
    if (pedidos.isEmpty()) return@withContext emptyList()
    dbMutex.withLock {
    val db = dbHelper.writableDatabase
    val savedIds = mutableListOf<Long>()
    db.beginTransaction()
    try {
      for (pedido in pedidos) {
        if (pedido.items.isEmpty()) continue
        val resolvedOc = pedido.numeroOc.ifBlank { generateNextOcNumber(db, pedido.creadoEn) }
        val resolvedDueDate = pedido.fechaVencimiento ?: computeDueDateForOrder(
          db = db,
          proveedorId = pedido.proveedorId,
          estado = pedido.estado,
          baseTimestamp = pedido.enviadoEn ?: pedido.creadoEn,
        )
        val values = ContentValues().apply {
          put("proveedor_id", pedido.proveedorId)
          put("proveedor_nombre", pedido.proveedorNombre)
          put("proveedor_telefono", pedido.proveedorTelefono)
          put("estado", pedido.estado.name)
          put("notas", pedido.notas.trim())
          put("incluir_precios", if (pedido.incluirPrecios) 1 else 0)
          put("creado_en", pedido.creadoEn)
          if (pedido.enviadoEn != null) put("enviado_en", pedido.enviadoEn) else putNull("enviado_en")
          put("numero_oc", resolvedOc)
          put("estado_pago", pedido.estadoPago.name)
          put("monto_pagado", pedido.montoPagado.coerceAtLeast(0.0))
          if (resolvedDueDate != null) put("fecha_vencimiento", resolvedDueDate) else putNull("fecha_vencimiento")
          put("moneda", pedido.moneda.name)
          if (pedido.tasaAplicadaBs != null && pedido.tasaAplicadaBs > 0.0) {
            put("tasa_aplicada_bs", pedido.tasaAplicadaBs)
          } else {
            putNull("tasa_aplicada_bs")
          }
        }
        val newId = db.insertOrThrow("pedidos", null, values)
        for (item in pedido.items) {
          val itemValues = ContentValues().apply {
            put("pedido_id", newId)
            if (item.productoId != null) put("producto_id", item.productoId) else putNull("producto_id")
            put("codigo", item.codigo)
            put("nombre", item.nombre)
            put("unidad", item.unidad)
            if (item.precioUnitario != null) put("precio_unitario", item.precioUnitario) else putNull("precio_unitario")
            put("cantidad", item.cantidad)
          }
          db.insertOrThrow("pedido_items", null, itemValues)
        }
        savedIds.add(newId)
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
    reloadTables(pedidos = true, proveedores = true)
    savedIds
    }
  }

  override suspend fun updatePedidoEstado(pedidoId: Long, estado: PedidoEstado) =
    withContext(Dispatchers.IO) {
      dbMutex.withLock {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
          val values = ContentValues().apply {
            put("estado", estado.name)
            if (estado == PedidoEstado.ENVIADO) {
              put("enviado_en", now)
            }
            if (estado == PedidoEstado.RECIBIDO) {
              put("recibido_en", now)
            }
          }
          if (estado != PedidoEstado.BORRADOR) {
            var provId = 0L
            var existingOc = ""
            var existingDue: Long? = null
            db.rawQuery(
              "SELECT proveedor_id, numero_oc, fecha_vencimiento FROM pedidos WHERE id = ?",
              arrayOf(pedidoId.toString()),
            ).use { c ->
              if (c.moveToFirst()) {
                provId = c.getLong(0)
                existingOc = c.getStringOrNull(1).orEmpty()
                existingDue = c.getLongOrNull(2)
              }
            }
            if (existingOc.isBlank()) {
              values.put("numero_oc", generateNextOcNumber(db, now))
            }
            if (existingDue == null && provId > 0L) {
              computeDueDateForOrder(db, provId, estado, now)?.let {
                values.put("fecha_vencimiento", it)
              }
            }
          }
          db.update("pedidos", values, "id = ?", arrayOf(pedidoId.toString()))
          db.setTransactionSuccessful()
        } finally {
          db.endTransaction()
        }
        reloadTables(pedidos = true, proveedores = true)
      }
    }

  override suspend fun updatePedidoPago(
    pedidoId: Long,
    estadoPago: EstadoPagoPedido,
    montoPagado: Double,
    fechaVencimiento: Long?,
  ) = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      val cv = ContentValues().apply {
        put("estado_pago", estadoPago.name)
        put("monto_pagado", montoPagado.coerceAtLeast(0.0))
        if (fechaVencimiento != null) put("fecha_vencimiento", fechaVencimiento) else putNull("fecha_vencimiento")
      }
      db.update("pedidos", cv, "id = ?", arrayOf(pedidoId.toString()))
      reloadTables(pedidos = true, proveedores = true)
    }
  }

  override suspend fun savePedidoRecepcion(
    pedidoId: Long,
    itemsRecepcion: List<RecepcionItemInput>,
    notasRecepcion: String,
    actualizarCatalogoCostos: Boolean,
    pricingSettings: PricingSettings,
  ): Int = withContext(Dispatchers.IO) {
    dbMutex.withLock {
    val db = dbHelper.writableDatabase
    val now = System.currentTimeMillis()
    var updatedCatalogCosts = 0

    db.beginTransaction()
    try {
      var provId = 0L
      var existingOc = ""
      var existingDue: Long? = null
      db.rawQuery(
        "SELECT proveedor_id, numero_oc, fecha_vencimiento FROM pedidos WHERE id = ?",
        arrayOf(pedidoId.toString()),
      ).use { c ->
        if (c.moveToFirst()) {
          provId = c.getLong(0)
          existingOc = c.getStringOrNull(1).orEmpty()
          existingDue = c.getLongOrNull(2)
        }
      }

      val pedidoCv = ContentValues().apply {
        put("estado", PedidoEstado.RECIBIDO.name)
        put("recibido_en", now)
        put("notas_recepcion", notasRecepcion.trim())
        if (existingOc.isBlank()) {
          put("numero_oc", generateNextOcNumber(db, now))
        }
        if (existingDue == null && provId > 0L) {
          computeDueDateForOrder(db, provId, PedidoEstado.RECIBIDO, now)?.let {
            put("fecha_vencimiento", it)
          }
        }
      }
      db.update("pedidos", pedidoCv, "id = ?", arrayOf(pedidoId.toString()))

      for (entry in itemsRecepcion) {
        val itemCv = ContentValues().apply {
          put("cantidad_recibida", entry.cantidadRecibida.coerceAtLeast(0.0))
          if (entry.costoFacturado != null && entry.costoFacturado >= 0.0) {
            put("costo_facturado", entry.costoFacturado)
          } else {
            putNull("costo_facturado")
          }
        }
        db.update(
          "pedido_items",
          itemCv,
          "id = ? AND pedido_id = ?",
          arrayOf(entry.pedidoItemId.toString(), pedidoId.toString()),
        )

        if (actualizarCatalogoCostos && entry.productoId != null && entry.costoFacturado != null && entry.costoFacturado > 0.0) {
          var currentProd: Producto? = null
          db.rawQuery(
            """
            SELECT id, proveedor_id, catalogo_id, codigo, nombre, unidad, precio, categoria,
                   imagen_ruta, pagina_pdf, stock_pos, precio_venta_pos, isaac_pos_id,
                   unidades_por_empaque, es_gravado
            FROM productos WHERE id = ?
            """.trimIndent(),
            arrayOf(entry.productoId.toString()),
          ).use { c ->
            if (c.moveToFirst()) currentProd = c.toProducto()
          }
          val prod = currentProd
          if (prod != null) {
            val prevPrice = prod.precio
            val changed = prevPrice == null || abs(prevPrice - entry.costoFacturado) > 0.009
            if (changed) {
              val prodCv = ContentValues().apply { put("precio", entry.costoFacturado) }
              db.update("productos", prodCv, "id = ?", arrayOf(prod.id.toString()))
              val cat = prod.catalogoId?.let { loadCatalogoById(db, it) }
              val moneda = cat?.moneda ?: MonedaCatalogo.USD
              val pos = prod.isaacPosId?.let { loadIsaacPosById(db, it) }
              val (costUsd, tasaUsada) = PricingIntelligenceEngine.computeEffectiveUnitCostUsd(
                rawPrice = entry.costoFacturado,
                producto = prod.copy(precio = entry.costoFacturado),
                catalogo = cat,
                posProduct = pos,
                settings = pricingSettings,
              )
              if (costUsd != null && costUsd > 0.0) {
                insertPriceHistoryRow(
                  db = db,
                  proveedorId = prod.proveedorId,
                  productoId = prod.id,
                  isaacPosId = prod.isaacPosId,
                  catalogoId = prod.catalogoId,
                  nombreProducto = prod.nombre,
                  unidad = prod.unidad,
                  precioOriginal = entry.costoFacturado,
                  moneda = moneda,
                  tasaUsadaBs = tasaUsada,
                  costoUnitarioUsd = costUsd,
                  registradoEn = now,
                )
              }
              updatedCatalogCosts++
            }
          }
        }
      }

      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }

    reloadTables(
      pedidos = true,
      proveedores = true,
      productos = updatedCatalogCosts > 0,
      historial = updatedCatalogCosts > 0,
    )
    updatedCatalogCosts
    }
  }

  override suspend fun deletePedido(pedidoId: Long) = withContext(Dispatchers.IO) {
    dbMutex.withLock {
      val db = dbHelper.writableDatabase
      val receiptPaths = mutableListOf<String>()
      db.rawQuery(
        "SELECT comprobante_ruta FROM pedido_pagos WHERE pedido_id = ? AND comprobante_ruta IS NOT NULL",
        arrayOf(pedidoId.toString()),
      ).use { c ->
        while (c.moveToNext()) c.getStringOrNull(0)?.takeIf { it.isNotBlank() }?.let { receiptPaths.add(it) }
      }
      db.delete("pedidos", "id = ?", arrayOf(pedidoId.toString()))
      receiptPaths.distinct().forEach { path -> runCatching { File(path).delete() } }
      reloadTables(pedidos = true, proveedores = true)
    }
  }

  override suspend fun searchProductsFts(
    query: String,
    proveedorId: Long?,
    limit: Int,
  ): List<Producto> = withContext(Dispatchers.IO) {
    val db = dbHelper.readableDatabase
    val matchExpr = SqliteFtsQueryBuilder.buildMatchExpression(query) ?: return@withContext emptyList()
    val safeLimit = limit.coerceIn(1, 250)
    val result = mutableListOf<Producto>()
    val sql = buildString {
      append(
        """
        SELECT p.id, p.proveedor_id, p.catalogo_id, p.codigo, p.nombre, p.unidad, p.precio, p.categoria,
               p.imagen_ruta, p.pagina_pdf, p.stock_pos, p.precio_venta_pos, p.isaac_pos_id,
               p.unidades_por_empaque, p.es_gravado
        FROM productos p
        INNER JOIN productos_fts f ON p.id = f.docid
        WHERE productos_fts MATCH ?
        """.trimIndent()
      )
      if (proveedorId != null) {
        append(" AND p.proveedor_id = ?")
      }
      append(" ORDER BY p.nombre COLLATE NOCASE ASC LIMIT ?")
    }
    val args = if (proveedorId != null) {
      arrayOf(matchExpr, proveedorId.toString(), safeLimit.toString())
    } else {
      arrayOf(matchExpr, safeLimit.toString())
    }
    val ftsOk = runCatching {
      db.rawQuery(sql, args).use { c ->
        while (c.moveToNext()) result.add(c.toProducto())
      }
    }.isSuccess
    if (!ftsOk) {
      // Fallback resiliente a LIKE si el índice FTS4 reporta error
      val like = "%${query.trim().lowercase()}%"
      val fbSql = buildString {
        append(
          """
          SELECT id, proveedor_id, catalogo_id, codigo, nombre, unidad, precio, categoria,
                 imagen_ruta, pagina_pdf, stock_pos, precio_venta_pos, isaac_pos_id,
                 unidades_por_empaque, es_gravado
          FROM productos
          WHERE (LOWER(nombre) LIKE ? OR LOWER(codigo) LIKE ? OR LOWER(unidad) LIKE ?)
          """.trimIndent()
        )
        if (proveedorId != null) append(" AND proveedor_id = ?")
        append(" ORDER BY nombre COLLATE NOCASE ASC LIMIT ?")
      }
      val fbArgs = if (proveedorId != null) {
        arrayOf(like, like, like, proveedorId.toString(), safeLimit.toString())
      } else {
        arrayOf(like, like, like, safeLimit.toString())
      }
      runCatching {
        db.rawQuery(fbSql, fbArgs).use { c ->
          while (c.moveToNext()) result.add(c.toProducto())
        }
      }
    }
    result
  }

  override suspend fun getHabitualReorderSuggestions(
    proveedorId: Long,
    limit: Int,
  ): List<HabitualOrderSuggestion> = withContext(Dispatchers.IO) {
    val db = dbHelper.readableDatabase
    val list = mutableListOf<HabitualOrderSuggestion>()
    val threshold = lowStockThreshold
    db.rawQuery(
      """
      SELECT
        v.producto_id,
        p.nombre,
        p.unidad,
        v.veces_pedido,
        v.cantidad_promedio,
        v.ultima_cantidad,
        p.stock_pos,
        COALESCE(c.stock_minimo, CAST(? AS REAL)) AS stock_min
      FROM v_repedido_habitual v
      INNER JOIN productos p ON p.id = v.producto_id
      LEFT JOIN isaac_pos_cache c ON c.producto_id = p.isaac_pos_id
      WHERE v.proveedor_id = ?
      ORDER BY v.veces_pedido DESC, v.ultimo_pedido_en DESC
      LIMIT ?
      """.trimIndent(),
      arrayOf(threshold.toString(), proveedorId.toString(), limit.coerceIn(1, 100).toString()),
    ).use { c ->
      while (c.moveToNext()) {
        val avg = c.getDouble(4)
        val last = c.getDouble(5)
        val stock = c.getDoubleOrNull(6)
        val stockMin = c.getDouble(7)
        val baseQty = kotlin.math.ceil(avg).coerceAtLeast(1.0)
        // Si tiene stock abundante en POS (> 2x mínimo), sugerir cantidad moderada; si está en bajo stock, mantener habitual
        val suggested = if (stock != null && stock > maxOf(threshold, stockMin) * 2.0) {
          kotlin.math.max(1.0, kotlin.math.floor(avg * 0.5))
        } else {
          baseQty
        }
        list.add(
          HabitualOrderSuggestion(
            productoId = c.getLong(0),
            nombre = c.getString(1),
            unidad = c.getString(2),
            vecesPedido = c.getInt(3),
            cantidadPromedio = avg,
            ultimaCantidad = last,
            stockActualPos = stock,
            cantidadSugerida = suggested,
          )
        )
      }
    }
    list
  }

  private fun loadExistingOcNumber(db: android.database.sqlite.SQLiteDatabase, pedidoId: Long): String {
    return db.rawQuery("SELECT numero_oc FROM pedidos WHERE id = ?", arrayOf(pedidoId.toString())).use { c ->
      if (c.moveToFirst()) c.getStringOrNull(0).orEmpty() else ""
    }
  }

  private fun generateNextOcNumber(db: android.database.sqlite.SQLiteDatabase, timestampMillis: Long): String {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = timestampMillis }
    val year = cal.get(java.util.Calendar.YEAR)
    val prefix = "OC-$year-"
    val maxSeq = db.rawQuery(
      "SELECT MAX(CAST(SUBSTR(numero_oc, ?) AS INTEGER)) FROM pedidos WHERE numero_oc LIKE ?",
      arrayOf((prefix.length + 1).toString(), "$prefix%"),
    ).use { c ->
      if (c.moveToFirst() && !c.isNull(0)) c.getInt(0) else 0
    }
    val next = maxSeq + 1
    return "$prefix${next.toString().padStart(4, '0')}"
  }

  private fun computeDueDateForOrder(
    db: android.database.sqlite.SQLiteDatabase,
    proveedorId: Long,
    estado: PedidoEstado,
    baseTimestamp: Long,
  ): Long? {
    if (estado == PedidoEstado.BORRADOR) return null
    val diasCredito = db.rawQuery(
      "SELECT dias_credito FROM proveedores WHERE id = ?",
      arrayOf(proveedorId.toString()),
    ).use { c ->
      if (c.moveToFirst()) c.getInt(0) else 0
    }
    if (diasCredito <= 0) return null
    return baseTimestamp + diasCredito.toLong() * 24L * 60L * 60L * 1000L
  }

  private fun loadCatalogoById(db: android.database.sqlite.SQLiteDatabase, catalogoId: Long): CatalogoArchivo? {
    return db.rawQuery(
      """
      SELECT id, proveedor_id, nombre_archivo, formato, ruta_local, productos_importados, importado_en,
             moneda, tasa_fija_bs, modo_iva, porcentaje_iva
      FROM catalogos WHERE id = ?
      """.trimIndent(),
      arrayOf(catalogoId.toString()),
    ).use { c ->
      if (!c.moveToFirst()) return@use null
      val formato = runCatching { CatalogoFormato.valueOf(c.getString(3)) }.getOrDefault(CatalogoFormato.PDF)
      CatalogoArchivo(
        id = c.getLong(0),
        proveedorId = c.getLong(1),
        nombreArchivo = c.getString(2),
        formato = formato,
        rutaLocal = c.getString(4),
        productosImportados = c.getInt(5),
        importadoEn = c.getLong(6),
        moneda = MonedaCatalogo.fromDb(c.getStringOrNull(7)),
        tasaFijaBs = c.getDoubleOrNull(8),
        modoIva = ModoIvaCatalogo.fromDb(c.getStringOrNull(9)),
        porcentajeIva = c.getDoubleOrNull(10) ?: 16.0,
      )
    }
  }

  private fun loadIsaacPosById(db: android.database.sqlite.SQLiteDatabase, productoId: String): IsaacPosProducto? {
    return db.rawQuery(
      """
      SELECT producto_id, sucursal_id, codigo_barra, nombre, categoria, precio_venta,
             stock_actual, proveedor_nombre_remoto, proveedor_telefono_remoto,
             unidad_pedido, costo_unitario, stock_minimo, sincronizado_en
      FROM isaac_pos_cache WHERE producto_id = ?
      """.trimIndent(),
      arrayOf(productoId),
    ).use { c ->
      if (!c.moveToFirst()) return@use null
      IsaacPosProducto(
        productoId = c.getString(0),
        sucursalId = c.getString(1),
        codigoBarra = c.getString(2),
        nombre = c.getString(3),
        categoria = c.getString(4),
        precioVenta = c.getDoubleOrNull(5),
        stockActual = c.getDouble(6),
        proveedorNombreRemoto = c.getString(7),
        proveedorTelefonoRemoto = c.getString(8),
        unidadPedido = c.getString(9),
        costoUnitario = c.getDoubleOrNull(10),
        stockMinimo = c.getDouble(11),
        sincronizadoEn = c.getLong(12),
      )
    }
  }

  private fun reloadTables(
    proveedores: Boolean = false,
    productos: Boolean = false,
    catalogos: Boolean = false,
    pedidos: Boolean = false,
    isaacPos: Boolean = false,
    historial: Boolean = false,
  ) {
    val db = dbHelper.readableDatabase
    if (catalogos) _catalogos.value = loadCatalogos(db)
    if (productos) _productos.value = loadProductos(db)
    if (isaacPos) _isaacPosProductos.value = loadIsaacPosCache(db)
    if (pedidos) _pedidos.value = loadPedidos(db)
    if (historial) _historialPrecios.value = loadHistorialPrecios(db)
    if (proveedores) _proveedoresResumen.value = loadProveedoresFromView(db)
  }

  private fun reloadSync() {
    reloadTables(
      proveedores = true,
      productos = true,
      catalogos = true,
      pedidos = true,
      isaacPos = true,
      historial = true,
    )
  }

  private fun insertPriceHistoryRow(
    db: android.database.sqlite.SQLiteDatabase,
    proveedorId: Long,
    productoId: Long?,
    isaacPosId: String?,
    catalogoId: Long?,
    nombreProducto: String,
    unidad: String,
    precioOriginal: Double,
    moneda: MonedaCatalogo,
    tasaUsadaBs: Double?,
    costoUnitarioUsd: Double,
    registradoEn: Long,
  ) {
    val cv = ContentValues().apply {
      put("proveedor_id", proveedorId)
      if (productoId != null) put("producto_id", productoId) else putNull("producto_id")
      if (!isaacPosId.isNullOrBlank()) put("isaac_pos_id", isaacPosId) else putNull("isaac_pos_id")
      if (catalogoId != null) put("catalogo_id", catalogoId) else putNull("catalogo_id")
      put("nombre_producto", nombreProducto)
      put("unidad", unidad)
      put("precio_original", precioOriginal)
      put("moneda", moneda.name)
      if (tasaUsadaBs != null && tasaUsadaBs > 0.0) put("tasa_usada_bs", tasaUsadaBs) else putNull("tasa_usada_bs")
      put("costo_unitario_usd", costoUnitarioUsd)
      put("registrado_en", registradoEn)
    }
    db.insert("historial_precios", null, cv)
  }

  private fun loadProveedoresBasic(db: android.database.sqlite.SQLiteDatabase): List<Proveedor> {
    val list = mutableListOf<Proveedor>()
    db.rawQuery(
      """
      SELECT id, nombre, telefono_whatsapp, notas, creado_en,
             pedido_minimo_usd, pedido_minimo_bultos, dias_pedido, dias_despacho, dias_credito, logo_ruta
      FROM proveedores
      ORDER BY nombre COLLATE NOCASE ASC
      """.trimIndent(),
      null,
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          Proveedor(
            id = c.getLong(0),
            nombre = c.getString(1),
            telefonoWhatsApp = c.getString(2),
            notas = c.getString(3),
            creadoEn = c.getLong(4),
            pedidoMinimoUsd = c.getDoubleOrNull(5),
            pedidoMinimoBultos = c.getIntOrNull(6),
            diasPedido = c.getStringOrNull(7).orEmpty(),
            diasDespacho = c.getStringOrNull(8).orEmpty(),
            diasCredito = c.getIntOrNull(9) ?: 0,
            logoRuta = c.getStringOrNull(10),
          )
        )
      }
    }
    return list
  }

  /**
   * Consulta nativa directa sobre la Vista SQL `v_proveedores_resumen` más conteo indexado
   * de alertas de bajo stock (respetando `stock_minimo` de Isaac POS) y pagos vencidos.
   */
  private fun loadProveedoresFromView(db: android.database.sqlite.SQLiteDatabase): List<ProveedorResumen> {
    val threshold = lowStockThreshold
    val now = System.currentTimeMillis()

    val stockCountsByProv = mutableMapOf<Long, Pair<Int, Int>>()
    db.rawQuery(
      """
      SELECT pr.proveedor_id,
             SUM(CASE WHEN pr.stock_pos <= 0 THEN 1 ELSE 0 END) AS agotados,
             SUM(CASE WHEN pr.stock_pos > 0 AND pr.stock_pos <= MAX(CAST(? AS REAL), COALESCE(c.stock_minimo, CAST(? AS REAL))) THEN 1 ELSE 0 END) AS por_agotarse
      FROM productos pr
      LEFT JOIN isaac_pos_cache c ON c.producto_id = pr.isaac_pos_id
      WHERE pr.stock_pos IS NOT NULL
        AND pr.stock_pos <= MAX(CAST(? AS REAL), COALESCE(c.stock_minimo, CAST(? AS REAL)))
      GROUP BY pr.proveedor_id
      """.trimIndent(),
      arrayOf(threshold.toString(), threshold.toString(), threshold.toString(), threshold.toString()),
    ).use { c ->
      while (c.moveToNext()) {
        stockCountsByProv[c.getLong(0)] = c.getInt(1) to c.getInt(2)
      }
    }

    val overdueProvIds = mutableSetOf<Long>()
    db.rawQuery(
      """
      SELECT DISTINCT proveedor_id
      FROM pedidos
      WHERE estado IN ('ENVIADO', 'RECIBIDO')
        AND estado_pago != 'PAGADO'
        AND fecha_vencimiento IS NOT NULL
        AND fecha_vencimiento < ?
      """.trimIndent(),
      arrayOf(now.toString()),
    ).use { c ->
      while (c.moveToNext()) {
        overdueProvIds.add(c.getLong(0))
      }
    }

    val result = mutableListOf<ProveedorResumen>()
    db.rawQuery(
      """
      SELECT id, nombre, telefono_whatsapp, notas, creado_en,
             pedido_minimo_usd, pedido_minimo_bultos, dias_pedido, dias_despacho, dias_credito, logo_ruta,
             cantidad_productos, cantidad_catalogos, ultimo_catalogo_en,
             pedidos_pendientes_pago, monto_pendiente_pago
      FROM v_proveedores_resumen
      """.trimIndent(),
      null,
    ).use { c ->
      while (c.moveToNext()) {
        val provId = c.getLong(0)
        val prov = Proveedor(
          id = provId,
          nombre = c.getString(1),
          telefonoWhatsApp = c.getString(2),
          notas = c.getString(3),
          creadoEn = c.getLong(4),
          pedidoMinimoUsd = c.getDoubleOrNull(5),
          pedidoMinimoBultos = c.getIntOrNull(6),
          diasPedido = c.getStringOrNull(7).orEmpty(),
          diasDespacho = c.getStringOrNull(8).orEmpty(),
          diasCredito = c.getIntOrNull(9) ?: 0,
          logoRuta = c.getStringOrNull(10),
        )
        val (agotadosCount, porAgotarseCount) = stockCountsByProv[provId] ?: (0 to 0)
        result.add(
          ProveedorResumen(
            proveedor = prov,
            cantidadProductos = c.getInt(11),
            cantidadCatalogos = c.getInt(12),
            ultimoCatalogoEn = c.getLongOrNull(13),
            productosBajoStock = agotadosCount + porAgotarseCount,
            productosAgotados = agotadosCount,
            productosPorAgotarse = porAgotarseCount,
            pedidosPendientesPago = c.getInt(14),
            montoPendientePago = c.getDouble(15),
            tienePagosVencidos = provId in overdueProvIds,
          )
        )
      }
    }
    return result
  }

  private fun loadCatalogos(db: android.database.sqlite.SQLiteDatabase): List<CatalogoArchivo> {
    val result = mutableListOf<CatalogoArchivo>()
    db.rawQuery(
      """
      SELECT id, proveedor_id, nombre_archivo, formato, ruta_local, productos_importados, importado_en,
             moneda, tasa_fija_bs, modo_iva, porcentaje_iva
      FROM catalogos
      ORDER BY importado_en DESC
      """.trimIndent(),
      null,
    ).use { c ->
      while (c.moveToNext()) {
        val formato = runCatching { CatalogoFormato.valueOf(c.getString(3)) }.getOrDefault(CatalogoFormato.PDF)
        result.add(
          CatalogoArchivo(
            id = c.getLong(0),
            proveedorId = c.getLong(1),
            nombreArchivo = c.getString(2),
            formato = formato,
            rutaLocal = c.getString(4),
            productosImportados = c.getInt(5),
            importadoEn = c.getLong(6),
            moneda = MonedaCatalogo.fromDb(c.getStringOrNull(7)),
            tasaFijaBs = c.getDoubleOrNull(8),
            modoIva = ModoIvaCatalogo.fromDb(c.getStringOrNull(9)),
            porcentajeIva = c.getDoubleOrNull(10) ?: 16.0,
          )
        )
      }
    }
    return result
  }

  private fun loadProductos(db: android.database.sqlite.SQLiteDatabase): List<Producto> {
    val result = mutableListOf<Producto>()
    db.rawQuery(
      """
      SELECT id, proveedor_id, catalogo_id, codigo, nombre, unidad, precio, categoria,
             imagen_ruta, pagina_pdf, stock_pos, precio_venta_pos, isaac_pos_id,
             unidades_por_empaque, es_gravado
      FROM productos
      ORDER BY nombre COLLATE NOCASE ASC
      """.trimIndent(),
      null,
    ).use { c ->
      while (c.moveToNext()) {
        result.add(c.toProducto())
      }
    }
    return result
  }

  private fun loadHistorialPrecios(db: android.database.sqlite.SQLiteDatabase): List<HistorialPrecio> {
    val result = mutableListOf<HistorialPrecio>()
    db.rawQuery(
      """
      SELECT id, proveedor_id, producto_id, isaac_pos_id, catalogo_id, nombre_producto,
             unidad, precio_original, moneda, tasa_usada_bs, costo_unitario_usd, registrado_en
      FROM historial_precios
      ORDER BY registrado_en DESC, id DESC
      LIMIT 3000
      """.trimIndent(),
      null,
    ).use { c ->
      while (c.moveToNext()) {
        result.add(
          HistorialPrecio(
            id = c.getLong(0),
            proveedorId = c.getLong(1),
            productoId = c.getLongOrNull(2),
            isaacPosId = c.getStringOrNull(3),
            catalogoId = c.getLongOrNull(4),
            nombreProducto = c.getString(5),
            unidad = c.getString(6),
            precioOriginal = c.getDouble(7),
            moneda = MonedaCatalogo.fromDb(c.getStringOrNull(8)),
            tasaUsadaBs = c.getDoubleOrNull(9),
            costoUnitarioUsd = c.getDouble(10),
            registradoEn = c.getLong(11),
          )
        )
      }
    }
    return result
  }

  private fun loadIsaacPosCache(db: android.database.sqlite.SQLiteDatabase): List<IsaacPosProducto> {
    val result = mutableListOf<IsaacPosProducto>()
    db.rawQuery(
      """
      SELECT producto_id, sucursal_id, codigo_barra, nombre, categoria, precio_venta,
             stock_actual, proveedor_nombre_remoto, proveedor_telefono_remoto,
             unidad_pedido, costo_unitario, stock_minimo, sincronizado_en
      FROM isaac_pos_cache
      ORDER BY CASE WHEN proveedor_nombre_remoto = '' THEN 1 ELSE 0 END,
               LOWER(proveedor_nombre_remoto) ASC,
               CASE WHEN stock_actual > 0 THEN 0 ELSE 1 END,
               LOWER(nombre) ASC
      """.trimIndent(),
      null,
    ).use { c ->
      while (c.moveToNext()) {
        result.add(
          IsaacPosProducto(
            productoId = c.getString(0),
            sucursalId = c.getString(1),
            codigoBarra = c.getString(2),
            nombre = c.getString(3),
            categoria = c.getString(4),
            precioVenta = c.getDoubleOrNull(5),
            stockActual = c.getDouble(6),
            proveedorNombreRemoto = c.getString(7),
            proveedorTelefonoRemoto = c.getString(8),
            unidadPedido = c.getString(9),
            costoUnitario = c.getDoubleOrNull(10),
            stockMinimo = c.getDouble(11),
            sincronizadoEn = c.getLong(12),
          )
        )
      }
    }
    return result
  }

  private fun loadPedidos(db: android.database.sqlite.SQLiteDatabase): List<Pedido> {
    val itemsByPedido = mutableMapOf<Long, MutableList<PedidoItem>>()
    db.rawQuery(
      """
      SELECT id, pedido_id, producto_id, codigo, nombre, unidad, precio_unitario, cantidad,
             cantidad_recibida, costo_facturado
      FROM pedido_items
      ORDER BY id ASC
      """.trimIndent(),
      null,
    ).use { c ->
      while (c.moveToNext()) {
        val item = PedidoItem(
          id = c.getLong(0),
          pedidoId = c.getLong(1),
          productoId = c.getLongOrNull(2),
          codigo = c.getString(3),
          nombre = c.getString(4),
          unidad = c.getString(5),
          precioUnitario = c.getDoubleOrNull(6),
          cantidad = c.getDouble(7),
          cantidadRecibida = c.getDoubleOrNull(8),
          costoFacturado = c.getDoubleOrNull(9),
        )
        itemsByPedido.getOrPut(item.pedidoId) { mutableListOf() }.add(item)
      }
    }

    val pagosByPedido = mutableMapOf<Long, MutableList<PedidoPago>>()
    db.rawQuery(
      """
      SELECT id, pedido_id, monto, moneda, tasa_bcv, metodo, referencia, comprobante_ruta, registrado_en, notas
      FROM pedido_pagos
      ORDER BY registrado_en DESC, id DESC
      """.trimIndent(),
      null,
    ).use { c ->
      while (c.moveToNext()) {
        val pago = PedidoPago(
          id = c.getLong(0),
          pedidoId = c.getLong(1),
          monto = c.getDouble(2),
          moneda = MonedaCatalogo.fromDb(c.getStringOrNull(3)),
          tasaBcv = c.getDoubleOrNull(4),
          metodo = c.getStringOrNull(5).orEmpty().ifBlank { "Transferencia" },
          referencia = c.getStringOrNull(6).orEmpty(),
          comprobanteRuta = c.getStringOrNull(7),
          registradoEn = c.getLong(8),
          notas = c.getStringOrNull(9).orEmpty(),
        )
        pagosByPedido.getOrPut(pago.pedidoId) { mutableListOf() }.add(pago)
      }
    }

    val result = mutableListOf<Pedido>()
    db.rawQuery(
      """
      SELECT id, proveedor_id, proveedor_nombre, proveedor_telefono, estado, notas,
             incluir_precios, creado_en, enviado_en,
             numero_oc, estado_pago, monto_pagado, fecha_vencimiento,
             recibido_en, notas_recepcion, moneda, tasa_aplicada_bs
      FROM pedidos
      ORDER BY creado_en DESC
      """.trimIndent(),
      null,
    ).use { c ->
      while (c.moveToNext()) {
        val id = c.getLong(0)
        result.add(
          Pedido(
            id = id,
            proveedorId = c.getLong(1),
            proveedorNombre = c.getString(2),
            proveedorTelefono = c.getString(3),
            estado = PedidoEstado.fromDb(c.getString(4)),
            notas = c.getString(5),
            incluirPrecios = c.getInt(6) != 0,
            creadoEn = c.getLong(7),
            enviadoEn = c.getLongOrNull(8),
            numeroOc = c.getStringOrNull(9).orEmpty(),
            estadoPago = EstadoPagoPedido.fromDb(c.getStringOrNull(10)),
            montoPagado = c.getDoubleOrNull(11) ?: 0.0,
            fechaVencimiento = c.getLongOrNull(12),
            recibidoEn = c.getLongOrNull(13),
            notasRecepcion = c.getStringOrNull(14).orEmpty(),
            moneda = MonedaCatalogo.fromDb(c.getStringOrNull(15)),
            tasaAplicadaBs = c.getDoubleOrNull(16),
            items = itemsByPedido[id].orEmpty(),
            pagos = pagosByPedido[id].orEmpty(),
          )
        )
      }
    }
    return result
  }

  private fun Cursor.toProducto(): Producto = Producto(
    id = getLong(0),
    proveedorId = getLong(1),
    catalogoId = getLongOrNull(2),
    codigo = getString(3),
    nombre = getString(4),
    unidad = getString(5),
    precio = getDoubleOrNull(6),
    categoria = getString(7),
    imagenRuta = getStringOrNull(8),
    paginaPdf = getIntOrNull(9),
    stockPos = getDoubleOrNull(10),
    precioVentaPos = getDoubleOrNull(11),
    isaacPosId = getStringOrNull(12),
    unidadesPorEmpaque = getDoubleOrNull(13),
    esGravado = getIntOrNull(14)?.let { it != 0 },
  )
}
