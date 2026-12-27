package com.pedidos.proveedores.domain.voice

import com.pedidos.proveedores.domain.isaacpos.IsaacPosSyncMatcher
import com.pedidos.proveedores.domain.model.OrderFraction
import com.pedidos.proveedores.domain.model.Producto

data class VoiceParsedEntry(
  val rawSegment: String,
  val quantity: Double,
  val fraction: OrderFraction?,
  val searchText: String,
  val matchedProduct: Producto?,
  val confidence: Double,
)

/**
 * Parser en español de dictado de pedidos por voz (ej.: "dos bultos de harina pan, media caja de aceite, 3 paquetes de pasta").
 * Lógica pura sin dependencias de Android para testeo unitario directo.
 */
object VoiceOrderParser {

  private val numberWords = mapOf(
    "un" to 1.0,
    "uno" to 1.0,
    "una" to 1.0,
    "dos" to 2.0,
    "tres" to 3.0,
    "cuatro" to 4.0,
    "cinco" to 5.0,
    "seis" to 6.0,
    "siete" to 7.0,
    "ocho" to 8.0,
    "nueve" to 9.0,
    "diez" to 10.0,
    "once" to 11.0,
    "doce" to 12.0,
    "docena" to 12.0,
    "quince" to 15.0,
    "veinte" to 20.0,
    "media" to 0.5,
    "medio" to 0.5,
  )

  private val stopWords = setOf("de", "del", "la", "el", "los", "las", "por", "favor", "agrega", "agregar", "pon", "pide", "pedir", "necesito", "quiero", "dame", "traeme")
  private val segmentSplitRegex = Regex("""(?i)\s*(?:,|;|\by\b(?=\s+(?:\d+|un|uno|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|media|medio|bulto|caja|paquete|unidad)))\s*""")

  fun parseAndMatch(
    spokenText: String,
    catalogProducts: List<Producto>,
  ): List<VoiceParsedEntry> {
    if (spokenText.isBlank()) return emptyList()

    val segments = spokenText
      .trim()
      .split(segmentSplitRegex)
      .map { it.trim() }
      .filter { it.length >= 2 }

    return segments.mapNotNull { segment ->
      parseSingleSegment(segment, catalogProducts)
    }
  }

  private fun parseSingleSegment(
    segment: String,
    catalogProducts: List<Producto>,
  ): VoiceParsedEntry? {
    val clean = segment.replace(Regex("""[.!¡¿?]+"""), " ").trim()
    val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return null

    var qty = 1.0
    var fraction: OrderFraction? = null
    var consumedQty = false
    val productTokens = mutableListOf<String>()

    var i = 0
    while (i < tokens.size) {
      val low = tokens[i].lowercase()
      val nextLow = tokens.getOrNull(i + 1)?.lowercase().orEmpty()

      // Caso especial: "media caja" / "medio bulto" -> cantidad 1 de presentación MEDIA_CAJA
      if ((low == "media" || low == "medio") && (nextLow.startsWith("caj") || nextLow.startsWith("bult"))) {
        if (!consumedQty) qty = 1.0
        fraction = OrderFraction.MEDIA_CAJA
        consumedQty = true
        i += 2
        continue
      }
      // Caso especial: "dos medias cajas" -> cantidad 2 de presentación MEDIA_CAJA
      if ((low == "medias" || low == "medios") && (nextLow.startsWith("caj") || nextLow.startsWith("bult"))) {
        fraction = OrderFraction.MEDIA_CAJA
        i += 2
        continue
      }

      if (!consumedQty && productTokens.isEmpty()) {
        val numeric = low.replace(',', '.').toDoubleOrNull()
        val fromWord = numberWords[low]
        if (numeric != null && numeric > 0.0) {
          qty = numeric
          consumedQty = true
          i++
          continue
        } else if (fromWord != null) {
          qty = fromWord
          consumedQty = true
          i++
          continue
        }
      }

      if (fraction == null) {
        val detectedFraction = when {
          low in setOf("bulto", "bultos", "caja", "cajas", "fardo", "fardos", "saco", "sacos") -> OrderFraction.BULTO
          low in setOf("paquete", "paquetes", "pack", "packs", "display", "displays") -> OrderFraction.PAQUETE
          low in setOf("unidad", "unidades", "u", "und", "unds", "pieza", "piezas") -> OrderFraction.UNIDAD
          else -> null
        }
        if (detectedFraction != null) {
          fraction = detectedFraction
          i++
          continue
        }
      }

      if (low !in stopWords) {
        productTokens.add(tokens[i])
      }
      i++
    }

    val searchText = productTokens.joinToString(" ").trim()
    if (searchText.isBlank()) return null

    val (bestProd, score) = findBestCatalogMatch(searchText, catalogProducts)
    return VoiceParsedEntry(
      rawSegment = segment,
      quantity = qty.coerceAtLeast(0.5),
      fraction = fraction,
      searchText = searchText,
      matchedProduct = bestProd,
      confidence = score,
    )
  }

  private fun findBestCatalogMatch(
    query: String,
    catalogProducts: List<Producto>,
  ): Pair<Producto?, Double> {
    if (catalogProducts.isEmpty()) return null to 0.0
    val normQuery = IsaacPosSyncMatcher.normalizeKey(query)
    val qTokens = normQuery.split(' ').filter { it.length >= 2 }.toSet()
    if (qTokens.isEmpty()) return null to 0.0

    var best: Producto? = null
    var bestScore = 0.0
    for (prod in catalogProducts) {
      val normName = IsaacPosSyncMatcher.normalizeKey(prod.nombre)
      val nameTokens = normName.split(' ').filter { it.length >= 2 }.toSet()
      if (nameTokens.isEmpty()) continue
      val exactSubstringBonus = if (normName.contains(normQuery)) 0.35 else 0.0
      val overlap = qTokens.count { qt ->
        nameTokens.any { nt -> nt == qt || (qt.length >= 4 && nt.startsWith(qt)) || (nt.length >= 4 && qt.startsWith(nt)) }
      }.toDouble()
      val baseScore = overlap / qTokens.size.toDouble()
      val score = (baseScore + exactSubstringBonus).coerceAtMost(1.0)
      if (score > bestScore) {
        bestScore = score
        best = prod
      }
    }
    return if (bestScore >= 0.45) best to bestScore else null to bestScore
  }
}
