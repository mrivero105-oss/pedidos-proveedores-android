package com.pedidos.proveedores.domain.parser

import com.pedidos.proveedores.domain.isaacpos.IsaacPosSyncMatcher
import com.pedidos.proveedores.domain.model.InvoiceAuditLine
import com.pedidos.proveedores.domain.model.InvoiceAuditResult
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.model.RecepcionItemInput
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class GeminiInvoiceDto(
  val numeroFactura: String? = null,
  val moneda: String? = null,
  val subtotal: Double? = null,
  val iva: Double? = null,
  val total: Double? = null,
  val lineas: List<GeminiInvoiceLineDto> = emptyList(),
)

@Serializable
private data class GeminiInvoiceLineDto(
  val codigo: String? = null,
  val nombre: String = "",
  val cantidad: Double? = null,
  val costoUnitario: Double? = null,
  val subtotal: Double? = null,
)

/**
 * Parsea respuestas de auditoría de facturas/notas de entrega (Gemini JSON o OCR offline)
 * y empareja cada línea contra los ítems de la Orden de Compra para 3-Way Matching.
 */
object InvoiceAuditParser {

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
  }

  fun parseGeminiInvoiceJson(rawModelText: String): InvoiceAuditResult {
    val cleaned = GeminiResponseParser.stripMarkdownCodeFences(rawModelText).trim()
    if (cleaned.isEmpty()) {
      return InvoiceAuditResult(advertencia = "La IA devolvió una respuesta vacía para la factura.")
    }
    val dto = runCatching { json.decodeFromString<GeminiInvoiceDto>(cleaned) }.getOrNull()
      ?: return InvoiceAuditResult(advertencia = "No se pudo interpretar el formato JSON de la factura.")

    val moneda = when (dto.moneda.orEmpty().trim().uppercase()) {
      "VES", "BS", "BS.", "BSS", "BSD" -> MonedaCatalogo.VES
      "USD", "$", "REF" -> MonedaCatalogo.USD
      else -> null
    }
    val lines = dto.lineas.mapNotNull { line ->
      val cleanName = line.nombre.replace(Regex("\\s+"), " ").trim()
      if (cleanName.length < 2 && line.codigo.isNullOrBlank()) return@mapNotNull null
      InvoiceAuditLine(
        codigo = line.codigo.orEmpty().trim(),
        nombre = cleanName.ifBlank { line.codigo.orEmpty().trim() },
        cantidadFacturada = line.cantidad?.takeIf { it >= 0.0 && it.isFinite() },
        costoUnitarioFacturado = line.costoUnitario?.takeIf { it >= 0.0 && it.isFinite() },
        subtotalFacturado = line.subtotal?.takeIf { it >= 0.0 && it.isFinite() },
      )
    }
    return InvoiceAuditResult(
      numeroFactura = dto.numeroFactura.orEmpty().trim(),
      monedaDetectada = moneda,
      subtotal = dto.subtotal?.takeIf { it >= 0.0 && it.isFinite() },
      iva = dto.iva?.takeIf { it >= 0.0 && it.isFinite() },
      totalFactura = dto.total?.takeIf { it >= 0.0 && it.isFinite() },
      lineas = lines,
      fuente = "IA Gemini Vision",
      advertencia = if (lines.isEmpty()) "No se detectaron líneas legibles en la factura." else null,
    )
  }

  /**
   * Fallback offline básico a partir del texto OCR de la nota/factura.
   */
  fun parseFromOcrText(rawText: String): InvoiceAuditResult {
    if (rawText.isBlank()) {
      return InvoiceAuditResult(fuente = "OCR Offline", advertencia = "No se detectó texto en la imagen.")
    }
    val invoiceNum = Regex("""(?i)(?:factura|fact\.?|nota\s+de\s+entrega|control|n[°ºro.]*)\s*[:#-]?\s*([A-Z0-9-]{4,20})""")
      .find(rawText)?.groupValues?.getOrNull(1).orEmpty()
    val moneda = when {
      Regex("""(?i)\b(bs\.?[sd]?|ves|bol[ií]vares)\b""").containsMatchIn(rawText) -> MonedaCatalogo.VES
      Regex("""(?i)(\$|usd|ref\.?)""").containsMatchIn(rawText) -> MonedaCatalogo.USD
      else -> null
    }

    val lines = mutableListOf<InvoiceAuditLine>()
    val lineRegex = Regex("""^\s*(\d+(?:[.,]\d+)?)\s+(?:x\s+)?(.+?)\s+(?:\$|bs\.?|usd|ref\.?)?\s*(\d{1,3}(?:[.,]\d{3})*(?:[.,]\d{2})|\d+(?:[.,]\d{1,4})?)\s*$""", RegexOption.IGNORE_CASE)
    for (rawLine in rawText.lineSequence()) {
      val trimmed = rawLine.trim()
      if (trimmed.length < 6) continue
      val m = lineRegex.matchEntire(trimmed) ?: continue
      val qty = PriceParser.parseDecimalInput(m.groupValues[1]) ?: continue
      val desc = m.groupValues[2].trim()
      if (desc.length < 3 || Regex("""(?i)^(subtotal|total|iva|base|exento|descuento)\b""").containsMatchIn(desc)) continue
      val amount = PriceParser.parse(m.groupValues[3]) ?: continue
      lines.add(
        InvoiceAuditLine(
          nombre = desc,
          cantidadFacturada = qty,
          costoUnitarioFacturado = amount,
        )
      )
    }

    return InvoiceAuditResult(
      numeroFactura = invoiceNum,
      monedaDetectada = moneda,
      lineas = lines,
      fuente = "OCR Offline",
      advertencia = if (lines.isEmpty()) "OCR no logró estructurar filas automáticamente. Configura IA Gemini para leer facturas complejas." else null,
    )
  }

  /**
   * Empareja las líneas detectadas en la factura con los ítems de la Orden de Compra
   * por código exacto o similitud de tokens de nombre.
   */
  fun matchToOrderItems(
    orderItems: List<PedidoItem>,
    audit: InvoiceAuditResult,
  ): Map<Long, RecepcionItemInput> {
    val matches = linkedMapOf<Long, RecepcionItemInput>()
    val usedLines = mutableSetOf<Int>()

    // Paso 1: Coincidencia exacta por código / EAN
    for (item in orderItems) {
      val code = item.codigo.trim().lowercase()
      if (code.isEmpty()) continue
      val foundIdx = audit.lineas.withIndex().firstOrNull { (i, line) ->
        i !in usedLines && line.codigo.isNotBlank() && line.codigo.trim().lowercase() == code
      }?.index ?: -1
      if (foundIdx >= 0) {
        val line = audit.lineas[foundIdx]
        usedLines.add(foundIdx)
        matches[item.id] = RecepcionItemInput(
          pedidoItemId = item.id,
          productoId = item.productoId,
          cantidadRecibida = line.cantidadFacturada ?: item.cantidad,
          costoFacturado = line.costoUnitarioFacturado ?: inferUnitCost(line, item.cantidad) ?: item.precioUnitario,
        )
      }
    }

    // Paso 2: Similitud de tokens en nombre para los ítems restantes
    for (item in orderItems) {
      if (matches.containsKey(item.id)) continue
      val itemTokens = tokenize(item.nombre)
      if (itemTokens.isEmpty()) continue

      var bestIdx = -1
      var bestScore = 0.0
      for ((i, line) in audit.lineas.withIndex()) {
        if (i in usedLines) continue
        val lineTokens = tokenize(line.nombre)
        if (lineTokens.isEmpty()) continue
        val overlap = itemTokens.intersect(lineTokens).size.toDouble()
        val score = overlap / maxOf(itemTokens.size, lineTokens.size).toDouble()
        if (score > bestScore && score >= 0.45) {
          bestScore = score
          bestIdx = i
        }
      }
      if (bestIdx >= 0) {
        val line = audit.lineas[bestIdx]
        usedLines.add(bestIdx)
        matches[item.id] = RecepcionItemInput(
          pedidoItemId = item.id,
          productoId = item.productoId,
          cantidadRecibida = line.cantidadFacturada ?: item.cantidad,
          costoFacturado = line.costoUnitarioFacturado ?: inferUnitCost(line, item.cantidad) ?: item.precioUnitario,
        )
      }
    }

    return matches
  }

  private fun inferUnitCost(line: InvoiceAuditLine, fallbackQty: Double): Double? {
    val sub = line.subtotalFacturado ?: return null
    val q = line.cantidadFacturada ?: fallbackQty
    if (q <= 0.0) return null
    return sub / q
  }

  private fun tokenize(text: String): Set<String> {
    return IsaacPosSyncMatcher.normalizeKey(text)
      .split(' ')
      .filter { it.length >= 2 }
      .toSet()
  }
}
