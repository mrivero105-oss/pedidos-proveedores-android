package com.pedidos.proveedores.domain.parser

import com.pedidos.proveedores.domain.model.ModoIvaCatalogo
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.ProductoImportado

/**
 * Extrae productos y sus costos de compra a partir del texto obtenido de un catálogo PDF.
 * Lógica pura en Kotlin (testeable en JVM) que reconoce líneas tabulares y libres de listas
 * de precios con código/SKU opcional, nombre del producto, empaque/unidad, indicadores fiscales
 * (G)/(E)/+IVA y costo (USD, Ref., Bs., etc.).
 */
object PdfTextProductExtractor {

  // Precio al final de línea: "$1.250,50", "USD 45.00", "Ref. 18.50", "Bs. 850,00", "12,50"
  private val trailingPriceRegex = Regex(
    """(?i)(?:^|\s)((?:usd|us\${'$'}|u\${'$'}s|ves|ref\.?|ars|mxn|cop|clp|pen|uyu|bs\.?[sd]?|s/|eur|€|\${'$'}|£)?\s*\d{1,3}(?:[.,]\d{3})*(?:[.,]\d{1,4})?|\d+(?:[.,]\d{1,4}))(?:\s*(?:usd|us\${'$'}|ves|ref\.?|bs\.?[sd]?|€|\${'$'}))?\s*$"""
  )

  // Etiquetas frecuentes al final de línea DESPUÉS del precio (IVA, disponibilidad, sufijos de unidad)
  private val trailingTagSuffixRegex = Regex(
    """(?i)(?:\s*(?:\([ge]\)|\+?\s*iva|iva\s*inc\.?|exento|gravado|disp\.?|disponible|agotado|sin\s+stock|c/?u|x\s*bto|/?bto|/?bulto|/?caja|/?unid\.?))+\s*$"""
  )

  // Columnas no monetarias que suelen aparecer a la derecha del precio en tablas PDF
  private val trailingNonPriceColumnTokens = setOf(
    "g", "e", "(g)", "(e)", "iva", "+iva", "exento", "gravado", "disp", "disp.", "disponible",
    "agotado", "si", "no", "activo", "inactivo", "ok", "16%", "0%"
  )

  // Código/SKU típico al inicio: "ART-001", "1045", "P_204", "SKU123"
  private val leadingCodeRegex = Regex(
    """^([A-Za-z]{0,5}[-_.]?\d{2,14}[A-Za-z0-9\-_.]*)\s+(.+)$"""
  )

  // Separador tabular dentro de PDFs (2+ espacios o tab)
  private val columnSplitRegex = Regex("""\s{2,}|\t+""")

  private val noiseLineRegex = Regex(
    """(?i)^(p[aá]gina\s*\d+|page\s*\d+|tel[eé]fono|whatsapp|email|correo|www\.|http|direcci[oó]n|lista\s+de\s+precios|cat[aá]logo|precios\s+sujetos|vigencia|subtotal|total\s+general|iva\s+incluido).*"""
  )

  private val headerOnlyWords = setOf(
    "codigo", "sku", "producto", "descripcion", "detalle", "articulo", "precio", "costo", "unidad", "lista", "presentacion", "importe", "valor", "iva", "bulto"
  )

  fun detectPricingHints(rawText: String): Pair<MonedaCatalogo?, ModoIvaCatalogo?> {
    if (rawText.isBlank()) return null to null
    val vesHits = Regex("""(?i)\b(?:bs\.?[sd]?|ves|bol[ií]vares)\b""").findAll(rawText).count()
    val usdHits = Regex("""(?i)(?:\$|usd|us\$|\bref\.?\s*\d)""").findAll(rawText).count()
    val moneda = when {
      vesHits > 0 && vesHits >= usdHits * 2 -> MonedaCatalogo.VES
      usdHits > 0 -> MonedaCatalogo.USD
      else -> null
    }
    val modoIva = when {
      Regex("""(?i)iva\s+incluido|incluye\s+iva""").containsMatchIn(rawText) -> ModoIvaCatalogo.INCLUIDO
      Regex("""(?i)\+\s*iva|m[aá]s\s+iva|precios?\s+sin\s+iva""").containsMatchIn(rawText) -> {
        val hasTaxMarkers = Regex("""(?i)\([ge]\)|\bexento\b""").containsMatchIn(rawText)
        if (hasTaxMarkers) ModoIvaCatalogo.SOLO_GRAVADOS else ModoIvaCatalogo.TODO_CATALOGO
      }
      else -> null
    }
    return moneda to modoIva
  }

  fun extractFromText(rawText: String): List<ProductoImportado> {
    if (rawText.isBlank()) return emptyList()

    val rawLines = rawText.lineSequence()
      .map { it.replace('\u00A0', ' ').trim() }
      .filter { it.length >= 3 }
      .toList()

    val productos = mutableListOf<ProductoImportado>()
    val seenKeys = mutableSetOf<String>()
    var tempId = 1

    for (line in rawLines) {
      if (isNoiseLine(line)) continue

      val parsed = parseTabularLine(line) ?: parseFreeformLine(line) ?: continue
      val cleanName = parsed.nombre.trim().trim('-', '|', '•', '*', '.')
      if (cleanName.length < 2 || !cleanName.any { it.isLetter() }) continue

      val dedupKey = "${parsed.codigo.lowercase()}|${cleanName.lowercase()}|${parsed.precio}"
      if (!seenKeys.add(dedupKey)) continue

      productos.add(
        ProductoImportado(
          tempId = tempId++,
          codigo = parsed.codigo.trim(),
          nombre = cleanName,
          unidad = parsed.unidad.ifBlank { TabularCatalogMapper.inferUnitFromName(cleanName) ?: "u" },
          precio = parsed.precio,
          categoria = "",
          seleccionado = true,
        )
      )
    }

    return productos
  }

  private data class ParsedRow(
    val codigo: String,
    val nombre: String,
    val unidad: String,
    val precio: Double?,
  )

  private fun parseTabularLine(line: String): ParsedRow? {
    val rawParts = line.split(columnSplitRegex).map { it.trim() }.filter { it.isNotEmpty() }
    if (rawParts.size < 2) return null

    // Si casi todos los tokens son palabras de encabezado de tabla, descartar
    val headerMatches = rawParts.count { TabularCatalogMapper.normalizeHeader(it) in headerOnlyWords }
    if (headerMatches >= 2) return null

    // Descartar columnas de etiquetas al final (ej. "(G)", "(E)", "IVA", "Disp.")
    val parts = rawParts.toMutableList()
    while (parts.size > 2 && parts.last().lowercase() in trailingNonPriceColumnTokens) {
      parts.removeAt(parts.lastIndex)
    }

    // Extraer precio(s) desde la derecha: soporta 1 columna de costo o 2 (costo bulto + costo unitario)
    var lastPrice = parseColumnPrice(parts.last())
    var dropCount = if (lastPrice != null) 1 else 0
    if (lastPrice != null && parts.size >= 3) {
      val prevColPrice = parseColumnPrice(parts[parts.size - 2])
      if (prevColPrice != null && prevColPrice > 0.0) {
        // Dos columnas de precio (ej. Costo Bulto $24.00 | Costo Unit. $1.00): priorizar el del bulto (mayor)
        lastPrice = maxOf(lastPrice, prevColPrice)
        dropCount = 2
      }
    }

    val remaining = if (dropCount > 0) parts.dropLast(dropCount) else parts.toList()
    if (remaining.isEmpty()) return null

    return when (remaining.size) {
      1 -> {
        val only = remaining[0]
        if (lastPrice == null) return null
        val (code, name) = splitLeadingCode(only)
        ParsedRow(codigo = code, nombre = name, unidad = "", precio = lastPrice)
      }
      2 -> {
        val first = remaining[0]
        val second = remaining[1]
        if (looksLikeCode(first) && second.any { it.isLetter() }) {
          ParsedRow(codigo = first, nombre = second, unidad = "", precio = lastPrice)
        } else if (looksLikeUnit(second) && first.any { it.isLetter() }) {
          val (code, name) = splitLeadingCode(first)
          ParsedRow(codigo = code, nombre = name, unidad = second, precio = lastPrice)
        } else if (lastPrice != null) {
          val (code, name) = splitLeadingCode("$first $second")
          ParsedRow(codigo = code, nombre = name, unidad = "", precio = lastPrice)
        } else {
          null
        }
      }
      else -> {
        val first = remaining.first()
        val last = remaining.last()
        val hasCode = looksLikeCode(first)
        val hasUnit = looksLikeUnit(last)
        val startIdx = if (hasCode) 1 else 0
        val endIdx = if (hasUnit && remaining.size - startIdx >= 2) remaining.size - 1 else remaining.size
        val name = remaining.subList(startIdx, endIdx).joinToString(" ")
        if (name.isBlank()) return null
        ParsedRow(
          codigo = if (hasCode) first else "",
          nombre = name,
          unidad = if (hasUnit && endIdx < remaining.size) last else "",
          precio = lastPrice,
        )
      }
    }
  }

  private fun parseColumnPrice(token: String): Double? {
    val clean = token.replace(trailingTagSuffixRegex, "").trim()
    if (clean.isEmpty()) return null
    // Evitar confundir un código de barras largo con un precio
    if (clean.all { it.isDigit() } && clean.length >= 7) return null
    return PriceParser.parse(clean)?.takeIf { it > 0.0 }
  }

  private fun parseFreeformLine(line: String): ParsedRow? {
    val strippedLine = line.replace(trailingTagSuffixRegex, "").trim()
    val priceMatch = trailingPriceRegex.find(strippedLine)
    if (priceMatch != null) {
      val priceToken = priceMatch.groupValues[1]
      val parsedPrice = PriceParser.parse(priceToken)?.takeIf { it > 0.0 }
      if (parsedPrice != null) {
        var beforePrice = strippedLine.substring(0, priceMatch.range.first).trim().trimEnd('-', '.', ':', '|', '/')
        var resolvedPrice = parsedPrice
        // Si venían dos precios juntos (ej. "$24.00 / $1.00 c/u"), conservar el costo del empaque (mayor)
        val dualMatch = trailingPriceRegex.find(beforePrice)
        if (dualMatch != null) {
          val firstPrice = PriceParser.parse(dualMatch.groupValues[1])?.takeIf { it > 0.0 }
          if (firstPrice != null) {
            val beforeFirst = beforePrice.substring(0, dualMatch.range.first).trim().trimEnd('-', '.', ':', '|', '/')
            if (beforeFirst.length >= 2 && beforeFirst.any { it.isLetter() }) {
              resolvedPrice = maxOf(firstPrice, parsedPrice)
              beforePrice = beforeFirst
            }
          }
        }
        if (beforePrice.length >= 2 && beforePrice.any { it.isLetter() }) {
          val (code, name) = splitLeadingCode(beforePrice)
          return ParsedRow(codigo = code, nombre = name, unidad = "", precio = resolvedPrice)
        }
      }
    }

    // Fallback sin precio: solo aceptar si tiene código claro al inicio + descripción
    val codeMatch = leadingCodeRegex.matchEntire(strippedLine)
    if (codeMatch != null) {
      val code = codeMatch.groupValues[1]
      val rest = codeMatch.groupValues[2].trim()
      if (rest.length >= 4 && rest.count { it.isLetter() } >= 3 && !isDateOrPhone(code, rest)) {
        return ParsedRow(codigo = code, nombre = rest, unidad = "", precio = null)
      }
    }

    return null
  }

  private fun splitLeadingCode(text: String): Pair<String, String> {
    val match = leadingCodeRegex.matchEntire(text.trim())
    if (match != null) {
      val candidateCode = match.groupValues[1]
      val rest = match.groupValues[2].trim()
      // Evitar tomar cantidades como "10 kg de harina" como si "10" fuera un código
      val startsWithUnit = Regex("""(?i)^(kg|g|gr|l|lt|ml|cc|cm|mm|m|x|un|u|u\.)\b""").containsMatchIn(rest)
      if (!startsWithUnit && rest.any { it.isLetter() } && candidateCode.length >= 3) {
        return candidateCode to rest
      }
    }
    return "" to text.trim()
  }

  private fun looksLikeCode(token: String): Boolean {
    if (token.length !in 2..18 || token.contains(' ')) return false
    return token.any { it.isDigit() } && token.all { it.isLetterOrDigit() || it in "-_./" }
  }

  private fun looksLikeUnit(token: String): Boolean {
    if (token.length > 14) return false
    return Regex(
      """(?i)^(u|un|und|unid|unidad|unidades|kg|kilo|kilos|g|gr|l|lt|lts|litro|litros|ml|caja|cajas|caj|pack|paq|paquete|bulto|bolsa|doc|docena|fardo|botella|lata|m|mt|mts|x\d+)$"""
    ).matches(token.trim())
  }

  private fun isNoiseLine(line: String): Boolean {
    if (noiseLineRegex.matches(line)) return true
    if (line.all { !it.isLetterOrDigit() }) return true
    val words = line.split(Regex("\\s+")).map { TabularCatalogMapper.normalizeHeader(it) }
    if (words.size in 2..6 && words.count { it in headerOnlyWords } >= 2 && words.none { it.any(Char::isDigit) }) {
      return true
    }
    return false
  }

  private fun isDateOrPhone(code: String, rest: String): Boolean {
    if (Regex("""^\d{1,2}/\d{1,2}/\d{2,4}$""").matches(code)) return true
    if (rest.startsWith("-") && rest.drop(1).trim().all { it.isDigit() || it == '-' || it == ' ' }) return true
    return false
  }
}
