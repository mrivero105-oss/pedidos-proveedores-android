package com.pedidos.proveedores.domain.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.pedidos.proveedores.data.local.BusinessProfile
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.Proveedor
import com.pedidos.proveedores.domain.parser.PriceParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Genera una Orden de Compra formal en formato PDF A4 usando la API nativa `PdfDocument` de Android
 * (0 MB extra al APK) y la comparte hacia WhatsApp, correo o cualquier visor mediante FileProvider.
 */
object PurchaseOrderPdfGenerator {

  private const val PAGE_WIDTH = 595 // A4 en pt (72 dpi)
  private const val PAGE_HEIGHT = 842
  private const val MARGIN = 36f

  suspend fun generatePdf(
    context: Context,
    pedido: Pedido,
    proveedor: Proveedor?,
    businessProfile: BusinessProfile,
    currencySymbol: String = "$",
    bcvRateBs: Double = 0.0,
  ): File = withContext(Dispatchers.IO) {
    val outDir = File(context.cacheDir, "purchase_orders").apply { mkdirs() }
    // Limpiar PDFs temporales > 48h
    val cutoff = System.currentTimeMillis() - 48L * 60L * 60L * 1000L
    outDir.listFiles()?.forEach { f ->
      if (f.lastModified() < cutoff) runCatching { f.delete() }
    }

    val ocCode = pedido.numeroOc.ifBlank { "OC-${pedido.id}" }
    val safeFileName = "${ocCode.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.pdf"
    val outFile = File(outDir, safeFileName)

    val pdf = PdfDocument()
    try {
      val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0C4A6E") }
      val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E") }
      val rowAltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
      val boxBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
      val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
      }

      val titleWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 18f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val subWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E0F2FE")
        textSize = 10f
      }
      val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0C4A6E")
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        textSize = 9.5f
      }
      val textBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        textSize = 9.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#475569")
        textSize = 8.5f
      }
      val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 8.8f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }

      val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-ES"))
      val shortDateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("es-ES"))
      val contentW = PAGE_WIDTH - MARGIN * 2

      // Columnas de la tabla (con espacio amplio para montos en Bs. como "Bs. 12.500,00" sin solapamiento)
      val colNumX = MARGIN + 6f
      val colCodeX = MARGIN + 24f
      val colNameX = MARGIN + 90f
      val colUnitX = if (pedido.incluirPrecios) MARGIN + 266f else MARGIN + 356f
      val colQtyX = if (pedido.incluirPrecios) MARGIN + 334f else MARGIN + 450f
      val colPriceRightX = MARGIN + 448f
      val colSubX = MARGIN + contentW - 6f
      val nameMaxWidth = if (pedido.incluirPrecios) 170f else 258f
      val unitMaxWidth = if (pedido.incluirPrecios) 64f else 88f

      val rightAlignText = Paint(textPaint).apply { textAlign = Paint.Align.RIGHT }
      val rightAlignBold = Paint(textBoldPaint).apply { textAlign = Paint.Align.RIGHT }
      val rightAlignHeader = Paint(tableHeaderPaint).apply { textAlign = Paint.Align.RIGHT }

      var pageNum = 1
      var currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
      var canvas = currentPage.canvas
      var y = MARGIN

      fun drawTableHeader() {
        canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + contentW, y + 22f), 4f, 4f, accentPaint)
        val ty = y + 14.5f
        canvas.drawText("#", colNumX, ty, tableHeaderPaint)
        canvas.drawText("CÓDIGO", colCodeX, ty, tableHeaderPaint)
        canvas.drawText("PRODUCTO", colNameX, ty, tableHeaderPaint)
        canvas.drawText("EMPAQUE", colUnitX, ty, tableHeaderPaint)
        canvas.drawText("CANT.", colQtyX, ty, tableHeaderPaint)
        if (pedido.incluirPrecios) {
          canvas.drawText("COSTO", colPriceRightX, ty, rightAlignHeader)
          canvas.drawText("SUBTOTAL", colSubX, ty, rightAlignHeader)
        }
        y += 26f
      }

      fun startNextPage() {
        canvas.drawText("Isaac Orders · $ocCode · Página $pageNum", MARGIN, PAGE_HEIGHT - 18f, mutedPaint)
        pdf.finishPage(currentPage)
        pageNum++
        currentPage = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        canvas = currentPage.canvas
        y = MARGIN
        canvas.drawText("ORDEN DE COMPRA $ocCode (continuación)", MARGIN, y + 12f, sectionPaint)
        y += 22f
        drawTableHeader()
      }

      // 1. Cabecera superior corporativa
      canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + contentW, y + 66f), 8f, 8f, headerBgPaint)
      canvas.drawText("ORDEN DE COMPRA", MARGIN + 14f, y + 26f, titleWhitePaint)
      canvas.drawText(
        businessProfile.nombreNegocio.ifBlank { "Isaac Orders · Gestión de Compras" },
        MARGIN + 14f,
        y + 44f,
        subWhitePaint,
      )
      if (businessProfile.rif.isNotBlank()) {
        canvas.drawText("RIF: ${businessProfile.rif}", MARGIN + 14f, y + 57f, subWhitePaint)
      }
      val rightHeaderTitle = Paint(titleWhitePaint).apply { textAlign = Paint.Align.RIGHT; textSize = 15f }
      val rightHeaderSub = Paint(subWhitePaint).apply { textAlign = Paint.Align.RIGHT }
      canvas.drawText(ocCode, MARGIN + contentW - 14f, y + 26f, rightHeaderTitle)
      canvas.drawText("Fecha: ${dateFmt.format(Date(pedido.creadoEn))}", MARGIN + contentW - 14f, y + 44f, rightHeaderSub)
      canvas.drawText("Estado: ${pedido.estado.etiqueta}", MARGIN + contentW - 14f, y + 57f, rightHeaderSub)
      y += 78f

      // 2. Bloques Comprador vs Proveedor
      val halfW = (contentW - 12f) / 2f
      val boxH = 74f
      canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + halfW, y + boxH), 6f, 6f, boxBgPaint)
      canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + halfW, y + boxH), 6f, 6f, borderPaint)
      canvas.drawText("PROVEEDOR", MARGIN + 10f, y + 15f, sectionPaint)
      canvas.drawText(truncateText(pedido.proveedorNombre, textBoldPaint, halfW - 20f), MARGIN + 10f, y + 30f, textBoldPaint)
      if (pedido.proveedorTelefono.isNotBlank()) {
        canvas.drawText("WhatsApp: ${pedido.proveedorTelefono}", MARGIN + 10f, y + 43f, mutedPaint)
      }
      val creditLabel = when {
        proveedor != null && proveedor.diasCredito > 0 -> "Condición: Crédito ${proveedor.diasCredito} días"
        else -> "Condición: Contado"
      }
      canvas.drawText(creditLabel, MARGIN + 10f, y + 56f, mutedPaint)
      pedido.fechaVencimiento?.let { due ->
        canvas.drawText("Vencimiento: ${shortDateFmt.format(Date(due))}", MARGIN + 10f, y + 68f, mutedPaint)
      }

      val rightBoxX = MARGIN + halfW + 12f
      canvas.drawRoundRect(RectF(rightBoxX, y, rightBoxX + halfW, y + boxH), 6f, 6f, boxBgPaint)
      canvas.drawRoundRect(RectF(rightBoxX, y, rightBoxX + halfW, y + boxH), 6f, 6f, borderPaint)
      canvas.drawText("DATOS DE ENTREGA", rightBoxX + 10f, y + 15f, sectionPaint)
      canvas.drawText(
        truncateText(businessProfile.nombreNegocio.ifBlank { "Comprador (sin perfil)" }, textBoldPaint, halfW - 20f),
        rightBoxX + 10f,
        y + 30f,
        textBoldPaint,
      )
      if (businessProfile.direccion.isNotBlank()) {
        canvas.drawText(
          truncateText(businessProfile.direccion, mutedPaint, halfW - 20f),
          rightBoxX + 10f,
          y + 44f,
          mutedPaint,
        )
      }
      if (businessProfile.telefono.isNotBlank()) {
        canvas.drawText("Tel.: ${businessProfile.telefono}", rightBoxX + 10f, y + 57f, mutedPaint)
      }
      y += boxH + 14f

      // 3. Tabla de productos
      drawTableHeader()
      val rowH = 21f
      pedido.items.forEachIndexed { idx, item ->
        if (y + rowH > PAGE_HEIGHT - 110f) {
          startNextPage()
        }
        if (idx % 2 == 1) {
          canvas.drawRect(MARGIN, y - 3f, MARGIN + contentW, y + rowH - 3f, rowAltPaint)
        }
        val ty = y + 11f
        canvas.drawText("${idx + 1}", colNumX, ty, mutedPaint)
        canvas.drawText(truncateText(item.codigo.ifBlank { "—" }, mutedPaint, 62f), colCodeX, ty, mutedPaint)
        canvas.drawText(truncateText(item.nombre, textPaint, nameMaxWidth), colNameX, ty, textPaint)
        canvas.drawText(truncateText(item.unidad.ifBlank { "u" }, mutedPaint, unitMaxWidth), colUnitX, ty, mutedPaint)
        canvas.drawText(PriceParser.formatQuantity(item.cantidad), colQtyX, ty, textBoldPaint)
        if (pedido.incluirPrecios && item.precioUnitario != null) {
          canvas.drawText(
            truncateText(PriceParser.formatCurrency(item.precioUnitario, currencySymbol), rightAlignText, 76f),
            colPriceRightX,
            ty,
            rightAlignText,
          )
          canvas.drawText(
            truncateText(PriceParser.formatCurrency(item.precioUnitario * item.cantidad, currencySymbol), rightAlignBold, 80f),
            colSubX,
            ty,
            rightAlignBold,
          )
        }
        y += rowH
      }

      // 4. Totales y Notas
      if (y + 96f > PAGE_HEIGHT - 36f) {
        startNextPage()
      }
      y += 10f
      val summaryH = if (pedido.incluirPrecios && pedido.totalEstimado != null && currencySymbol == "$" && bcvRateBs > 0.0) 64f else 48f
      canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + contentW, y + summaryH), 6f, 6f, boxBgPaint)
      canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + contentW, y + summaryH), 6f, 6f, borderPaint)

      canvas.drawText("Total ítems: ${pedido.items.size} línea(s)", MARGIN + 12f, y + 18f, textBoldPaint)
      canvas.drawText("Cantidad total: ${PriceParser.formatQuantity(pedido.totalCantidad)} empaques/u", MARGIN + 12f, y + 34f, mutedPaint)

      if (pedido.incluirPrecios && pedido.totalEstimado != null) {
        val total = pedido.totalEstimado!!
        val bigTotalPaint = Paint(sectionPaint).apply { textAlign = Paint.Align.RIGHT; textSize = 13f }
        canvas.drawText(
          "TOTAL: ${PriceParser.formatCurrency(total, currencySymbol)}",
          MARGIN + contentW - 12f,
          y + 24f,
          bigTotalPaint,
        )
        if (currencySymbol == "$" && bcvRateBs > 0.0) {
          val eqBs = total * bcvRateBs
          val rightMuted = Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
          canvas.drawText(
            "Ref. BCV (${PriceParser.formatRate(bcvRateBs)}): ${PriceParser.formatCurrency(eqBs, "Bs. ")}",
            MARGIN + contentW - 12f,
            y + 44f,
            rightMuted,
          )
        }
      }
      y += summaryH + 12f

      if (pedido.notas.isNotBlank()) {
        val noteLines = wrapText(pedido.notas.trim(), textPaint, contentW)
        val neededNotesH = 26f + noteLines.size * 13f
        if (y + minOf(neededNotesH, 60f) > PAGE_HEIGHT - 36f) {
          startNextPage()
        }
        canvas.drawText("Notas de pedido / despacho:", MARGIN, y + 10f, sectionPaint)
        y += 22f
        for (line in noteLines) {
          if (y + 16f > PAGE_HEIGHT - 32f) {
            startNextPage()
          }
          canvas.drawText(line, MARGIN, y, textPaint)
          y += 13f
        }
      }

      canvas.drawText("Generado con Isaac Orders · $ocCode · Página $pageNum", MARGIN, PAGE_HEIGHT - 18f, mutedPaint)
      pdf.finishPage(currentPage)

      FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
      outFile
    } finally {
      pdf.close()
    }
  }

  fun sharePdf(context: Context, pdfFile: File, ocLabel: String): Boolean {
    if (!pdfFile.exists()) return false
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "application/pdf"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, "Orden de Compra $ocLabel")
      putExtra(Intent.EXTRA_TEXT, "Adjunto Orden de Compra $ocLabel generada con Isaac Orders.")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
      context.startActivity(Intent.createChooser(intent, "Compartir Orden de Compra ($ocLabel)").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      })
      true
    }.getOrDefault(false)
  }

  private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
    if (paint.measureText(text) <= maxWidth) return text
    var end = text.length
    while (end > 3 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
      end--
    }
    return text.substring(0, end.coerceAtLeast(1)) + "…"
  }

  private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    val lines = mutableListOf<String>()
    for (paragraph in text.split('\n')) {
      val words = paragraph.split(Regex("\\s+")).filter { it.isNotBlank() }
      var current = ""
      for (w in words) {
        val candidate = if (current.isEmpty()) w else "$current $w"
        if (paint.measureText(candidate) <= maxWidth) {
          current = candidate
        } else {
          if (current.isNotEmpty()) lines.add(current)
          current = w
        }
      }
      if (current.isNotEmpty()) lines.add(current)
    }
    return lines
  }
}
