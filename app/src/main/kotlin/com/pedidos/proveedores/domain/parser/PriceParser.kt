package com.pedidos.proveedores.domain.parser

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object PriceParser {

  private val currencyPrefixRegex = Regex(
    """(?i)^(usd|us\${'$'}|u\${'$'}s|ves|ref\.?|ars|mxn|cop|clp|pen|uyu|bs\.?[sd]?|s/|eur|€|\${'$'}|£)\s*"""
  )
  private val currencySuffixRegex = Regex(
    """(?i)\s*(usd|us\${'$'}|ves|ref\.?|ars|mxn|cop|clp|pen|uyu|bs\.?[sd]?|eur|€|\${'$'}|£)$"""
  )
  private val usdCurrencyHintRegex = Regex("""(?i)(^|\s)(usd|us\${'$'}|u\${'$'}s|ref\.?)(\s|\d|$)""")
  private val numericCandidateRegex = Regex("""^\d{1,3}([.,]\d{3})*([.,]\d{1,4})?$|^\d+([.,]\d{1,8})?$""")

  /**
   * Parsea entrada numérica manual (teclado decimal en recepción/formularios) sin heurística de miles:
   * `"1.250"` o `"1,250"` siempre significa `1.25`.
   */
  fun parseDecimalInput(raw: String?): Double? {
    if (raw.isNullOrBlank()) return null
    val cleaned = raw.trim()
      .replace("\u00A0", "")
      .replace(currencyPrefixRegex, "")
      .replace(currencySuffixRegex, "")
      .replace(" ", "")
      .trim()
    if (cleaned.isEmpty()) return null
    val lastDot = cleaned.lastIndexOf('.')
    val lastComma = cleaned.lastIndexOf(',')
    val normalized = when {
      lastDot >= 0 && lastComma >= 0 -> {
        if (lastComma > lastDot) cleaned.replace(".", "").replace(",", ".")
        else cleaned.replace(",", "")
      }
      lastComma >= 0 -> {
        if (cleaned.count { it == ',' } == 1) cleaned.replace(",", ".")
        else cleaned.replace(",", "")
      }
      lastDot >= 0 -> {
        if (cleaned.count { it == '.' } == 1) cleaned
        else cleaned.replace(".", "")
      }
      else -> cleaned
    }
    val value = normalized.toDoubleOrNull() ?: return null
    return if (value >= 0.0 && value.isFinite()) value else null
  }

  /**
   * Parsea precios en formatos habituales de América Latina, España y EE. UU.:
   * - "$1.250,50" -> 1250.50
   * - "$1,250.50" -> 1250.50
   * - "18.500" -> 18500.0
   * - "$1.250" -> 1.25 (3 decimales en USD)
   * - "12,50" -> 12.50
   * - "USD 45.90" -> 45.90
   */
  fun parse(raw: String?): Double? {
    if (raw.isNullOrBlank()) return null
    val rawTrim = raw.trim()
    val hasExplicitUsdHint = usdCurrencyHintRegex.containsMatchIn(rawTrim)
    var cleaned = rawTrim
      .replace("\u00A0", " ")
      .replace(currencyPrefixRegex, "")
      .replace(currencySuffixRegex, "")
      .replace(" ", "")
      .trim()

    if (cleaned.isEmpty()) return null
    if (!numericCandidateRegex.matches(cleaned)) return null

    val lastDot = cleaned.lastIndexOf('.')
    val lastComma = cleaned.lastIndexOf(',')

    val normalized = when {
      // Ambos separadores presentes: el último es decimal
      lastDot >= 0 && lastComma >= 0 -> {
        if (lastComma > lastDot) {
          cleaned.replace(".", "").replace(",", ".")
        } else {
          cleaned.replace(",", "")
        }
      }
      // Solo comas
      lastComma >= 0 -> {
        val commaCount = cleaned.count { it == ',' }
        val digitsAfter = cleaned.length - lastComma - 1
        val beforeSep = cleaned.substring(0, lastComma)
        if (commaCount == 1 && digitsAfter in 1..2) {
          cleaned.replace(",", ".")
        } else if (commaCount == 1 && digitsAfter == 3 && (beforeSep == "0" || (hasExplicitUsdHint && beforeSep.length <= 2))) {
          // Ej: "0,500" o "$1,250" -> decimal
          cleaned.replace(",", ".")
        } else if (digitsAfter == 3 && beforeSep.length in 1..3 && beforeSep != "0") {
          // Ej: 1,500 o 12,500 -> miles
          cleaned.replace(",", "")
        } else if (commaCount > 1) {
          cleaned.replace(",", "")
        } else {
          cleaned.replace(",", ".")
        }
      }
      // Solo puntos
      lastDot >= 0 -> {
        val dotCount = cleaned.count { it == '.' }
        val digitsAfter = cleaned.length - lastDot - 1
        val beforeSep = cleaned.substring(0, lastDot)
        if (dotCount > 1) {
          // Ej: 1.250.000 -> miles
          cleaned.replace(".", "")
        } else if (dotCount == 1 && digitsAfter == 3 && (beforeSep == "0" || (hasExplicitUsdHint && beforeSep.length <= 2))) {
          // Ej: "$1.250" o "USD 2.375" -> decimal de 3 cifras
          cleaned
        } else if (digitsAfter == 3 && beforeSep.length in 1..3 && beforeSep != "0") {
          // Ej: 18.500 -> miles (muy frecuente en listas de proveedores en Bs.)
          cleaned.replace(".", "")
        } else {
          cleaned
        }
      }
      else -> cleaned
    }

    val value = normalized.toDoubleOrNull() ?: return null
    return if (value >= 0.0 && value.isFinite()) value else null
  }

  fun formatCurrency(amount: Double, symbol: String = "$"): String {
    val symbols = DecimalFormatSymbols(Locale.forLanguageTag("es-ES")).apply {
      groupingSeparator = '.'
      decimalSeparator = ','
    }
    val formatter = DecimalFormat("#,##0.00", symbols)
    return "$symbol${formatter.format(amount)}"
  }

  fun formatQuantity(quantity: Double): String {
    return if (quantity % 1.0 == 0.0) {
      quantity.toLong().toString()
    } else {
      val symbols = DecimalFormatSymbols(Locale.forLanguageTag("es-ES")).apply {
        decimalSeparator = ','
      }
      DecimalFormat("0.##", symbols).format(quantity)
    }
  }

  fun formatRate(rate: Double): String {
    val symbols = DecimalFormatSymbols(Locale.forLanguageTag("es-ES")).apply {
      groupingSeparator = '.'
      decimalSeparator = ','
    }
    return DecimalFormat("#,##0.00##", symbols).format(rate)
  }
}
