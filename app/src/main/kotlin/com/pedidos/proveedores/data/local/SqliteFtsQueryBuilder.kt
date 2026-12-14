package com.pedidos.proveedores.data.local

import java.text.Normalizer

/**
 * Construye expresiones seguras `MATCH` para SQLite FTS4 (`tokenize=unicode61`).
 * Permite búsqueda multi-palabra tolerante al orden y sin acentos (ej. `"pan 1kg"` -> `"pan* 1kg*"`).
 */
object SqliteFtsQueryBuilder {

  private val combiningMarks = Regex("\\p{InCombiningDiacriticalMarks}+")
  private val nonTokenChars = Regex("[^a-zA-Z0-9]+")
  private val reservedOps = setOf("and", "or", "not", "near")

  fun buildMatchExpression(rawQuery: String): String? {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return null
    val normalized = Normalizer.normalize(trimmed.lowercase(), Normalizer.Form.NFD)
      .replace(combiningMarks, "")
    val tokens = nonTokenChars.split(normalized)
      .map { it.trim() }
      .filter { it.isNotEmpty() && it !in reservedOps }
      .distinct()
      .take(8)
    if (tokens.isEmpty()) return null
    return tokens.joinToString(" ") { "$it*" }
  }
}
