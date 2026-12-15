package com.pedidos.proveedores.domain.model

import com.pedidos.proveedores.ui.screens.formatSyncFreshness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockAlertClassificationTest {

  @Test
  fun classifyStockAlertSeparatesOutOfStockLowStockAndHealthyRespectingPosMin() {
    assertNull(classifyStockAlert(stock = null, minStock = 5.0, globalThreshold = 5.0))
    assertEquals(StockAlertLevel.AGOTADO, classifyStockAlert(stock = 0.0, minStock = 5.0, globalThreshold = 5.0))
    assertEquals(StockAlertLevel.AGOTADO, classifyStockAlert(stock = -2.0, minStock = 5.0, globalThreshold = 5.0))

    // Respeta el mayor entre umbral global (5) y stock mínimo del producto en Isaac POS (12)
    assertEquals(StockAlertLevel.POR_AGOTARSE, classifyStockAlert(stock = 10.0, minStock = 12.0, globalThreshold = 5.0))
    assertEquals(StockAlertLevel.POR_AGOTARSE, classifyStockAlert(stock = 12.0, minStock = 12.0, globalThreshold = 5.0))
    assertEquals(StockAlertLevel.SALUDABLE, classifyStockAlert(stock = 13.0, minStock = 12.0, globalThreshold = 5.0))

    // Si el mínimo POS es menor (2), usa el umbral global (5)
    assertEquals(StockAlertLevel.POR_AGOTARSE, classifyStockAlert(stock = 4.0, minStock = 2.0, globalThreshold = 5.0))
    assertEquals(StockAlertLevel.SALUDABLE, classifyStockAlert(stock = 6.0, minStock = 2.0, globalThreshold = 5.0))
  }

  @Test
  fun formatSyncFreshnessFormatsMinutesHoursAndOldDatesCleanly() {
    val now = 1_797_300_000_000L
    assertEquals("Sin sincronizar", formatSyncFreshness(null, now))
    assertEquals("Actualizado ahora", formatSyncFreshness(now - 20_000L, now))
    assertEquals("Hace 12 min", formatSyncFreshness(now - 12L * 60_000L, now))
    assertEquals("Hace 3 h", formatSyncFreshness(now - 3L * 3_600_000L, now))
    val old = formatSyncFreshness(now - 48L * 3_600_000L, now)
    assertTrue(old.contains("/"))
  }
}
