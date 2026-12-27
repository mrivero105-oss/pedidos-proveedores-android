package com.pedidos.proveedores.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplenishmentCalculatorTest {

  @Test
  fun computesCeilPacksFromStockDeficit() {
    val res = ReplenishmentCalculator.suggestPacks(
      stockActualPos = 2.0,
      minStockPos = 10.0,
      globalThreshold = 5.0,
      unitsPerPack = 6.0,
    )
    // objetivo = 15u, faltan 13u, empaque x 6 -> ceil(13/6) = 3
    assertEquals(15.0, res.targetStockUnits, 0.001)
    assertEquals(13.0, res.missingUnits, 0.001)
    assertEquals(3.0, res.suggestedPacks, 0.001)
  }

  @Test
  fun returnsZeroWhenStockCoversTarget() {
    val res = ReplenishmentCalculator.suggestPacks(
      stockActualPos = 40.0,
      minStockPos = 10.0,
      globalThreshold = 5.0,
      unitsPerPack = 1.0,
    )
    assertEquals(0.0, res.suggestedPacks, 0.001)
  }

  @Test
  fun usesHabitualAverageWhenStockUnknown() {
    val res = ReplenishmentCalculator.suggestPacks(
      stockActualPos = null,
      minStockPos = null,
      habitualAverageQty = 3.2,
      unitsPerPack = 12.0,
    )
    assertEquals(4.0, res.suggestedPacks, 0.001)
    assertTrue(res.reason.contains("habitual"))
  }
}
