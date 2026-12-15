package com.pedidos.proveedores.data.local

import java.text.Normalizer

/**
 * Construye expresiones seguras `MATCH` para SQLite FTS4 (`tokenize=unicode61`).
 * Permite búsqueda multi-palabra tolerante al orden y sin acentos (ej. `"pan 1kg"` -> `"pan* 1kg*"`).
 */
object SqliteFtsQueryBuilder {

  private val combiningMarks = Regex("\\p{InCombiningDiacriticalMarks}+")
  private val nonTokenChars = Regex("[^a-zA-Z0-9]+")
  private val reservedUpperOps = setOf("AND", "OR", "NOT", "NEAR")

  fun buildMatchExpression(rawQuery: String): String? {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return null
    val normalizedNoAccents = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
      .replace(combiningMarks, "")
    // En SQLite FTS4 los operadores reservados (AND/OR/NOT/NEAR) solo aplican en MAYÚSCULAS;
    // filtramos únicamente los operadores en mayúsculas antes de pasar a minúsculas para permitir
    // marcas/palabras reales como "Not Mayo" o "NotMilk".
    val tokens = nonTokenChars.split(normalizedNoAccents)
      .map { it.trim() }
      .filter { it.isNotEmpty() && it !in reservedUpperOps }
      .map { it.lowercase() }
      .distinct()
      .take(8)
    if (tokens.isEmpty()) return null
    return tokens.joinToString(" ") { "$it*" }
  }
}
