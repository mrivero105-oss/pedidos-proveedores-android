package com.pedidos.proveedores.domain.model

import kotlin.math.ceil

/**
 * Calcula la cantidad sugerida de reposición en empaques de pedido (bultos/cajas/paquetes/unidades)
 * combinando el stock real de Isaac POS, el stock mínimo objetivo y el promedio histórico del proveedor.
 */
object ReplenishmentCalculator {

  data class Suggestion(
    val missingUnits: Double,
    val suggestedPacks: Double,
    val targetStockUnits: Double,
    val reason: String,
  )

  fun suggestPacks(
    stockActualPos: Double?,
    minStockPos: Double?,
    globalThreshold: Double = 5.0,
    habitualAverageQty: Double? = null,
    unitsPerPack: Double? = null,
  ): Suggestion {
    val packSize = unitsPerPack?.takeIf { it > 1.0 && it.isFinite() } ?: 1.0
    val effectiveMin = maxOf(globalThreshold.coerceAtLeast(0.0), minStockPos?.coerceAtLeast(0.0) ?: 0.0)
    val currentStock = stockActualPos?.coerceAtLeast(0.0)

    if (currentStock == null) {
      val base = habitualAverageQty?.takeIf { it > 0.0 && it.isFinite() }?.let { ceil(it) } ?: 1.0
      return Suggestion(
        missingUnits = base * packSize,
        suggestedPacks = base.coerceAtLeast(1.0),
        targetStockUnits = base * packSize,
        reason = if (habitualAverageQty != null && habitualAverageQty > 0.0) "Según historial habitual" else "Sin dato de stock POS",
      )
    }

    // Objetivo: cubrir al menos 1.5x del stock mínimo (o el consumo habitual si es mayor)
    val minTargetUnits = (effectiveMin * 1.5).coerceAtLeast(effectiveMin + 1.0)
    val habitualUnits = habitualAverageQty?.takeIf { it > 0.0 && it.isFinite() }?.let { it * packSize } ?: 0.0
    val targetUnits = maxOf(minTargetUnits, habitualUnits)

    val missing = (targetUnits - currentStock).coerceAtLeast(0.0)
    if (missing <= 0.0001) {
      return Suggestion(
        missingUnits = 0.0,
        suggestedPacks = 0.0,
        targetStockUnits = targetUnits,
        reason = "Stock suficiente",
      )
    }

    val rawPacks = ceil(missing / packSize).coerceAtLeast(1.0)
    val reason = when {
      currentStock <= 0.0 -> "Agotado · reponer objetivo ${formatQty(targetUnits)} u"
      packSize > 1.0 -> "Faltan ${formatQty(missing)} u (empaque x ${formatQty(packSize)})"
      else -> "Faltan ${formatQty(missing)} u para objetivo"
    }
    return Suggestion(
      missingUnits = missing,
      suggestedPacks = rawPacks,
      targetStockUnits = targetUnits,
      reason = reason,
    )
  }

  private fun formatQty(value: Double): String {
    return if (kotlin.math.abs(value - value.toLong()) < 0.001) value.toLong().toString()
    else String.format(java.util.Locale.US, "%.1f", value)
  }
}
