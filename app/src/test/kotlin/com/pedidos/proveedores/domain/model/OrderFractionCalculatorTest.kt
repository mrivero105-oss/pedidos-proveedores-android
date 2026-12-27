package com.pedidos.proveedores.domain.model

import com.pedidos.proveedores.domain.whatsapp.WhatsAppOrderFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderFractionCalculatorTest {

  private val harinaBulto24 = Producto(
    id = 1L,
    proveedorId = 10L,
    nombre = "Harina PAN 1kg",
    unidad = "bulto x 24",
    precio = 24.0,
  )

  private val aceiteCaja12 = Producto(
    id = 2L,
    proveedorId = 10L,
    nombre = "Aceite Mazeite 1L",
    unidad = "caja x 12",
    precio = 30.0,
  )

  private val pastaUnidad = Producto(
    id = 3L,
    proveedorId = 10L,
    nombre = "Pasta Primor 1kg",
    unidad = "u",
    precio = 1.50,
    unidadesPorEmpaque = 12.0,
  )

  @Test
  fun bulto24_fractionedToUnidadAndMediaCajaComputesProportionalPrice() {
    val unidad = OrderFractionCalculator.resolve(harinaBulto24, OrderFraction.UNIDAD)
    assertEquals("unidad", unidad.unitLabel)
    assertEquals(1.0, unidad.estimatedPrice!!, 0.001)
    assertFalse(unidad.isCatalogBaseUnit)

    val halfBox = OrderFractionCalculator.resolve(harinaBulto24, OrderFraction.MEDIA_CAJA)
    assertEquals("media caja (12 u)", halfBox.unitLabel)
    assertEquals(12.0, halfBox.estimatedPrice!!, 0.001)
    assertFalse(halfBox.isCatalogBaseUnit)

    val bulto = OrderFractionCalculator.resolve(harinaBulto24, OrderFraction.BULTO)
    assertEquals("bulto x 24", bulto.unitLabel)
    assertEquals(24.0, bulto.estimatedPrice!!, 0.001)
    assertTrue(bulto.isCatalogBaseUnit)
  }

  @Test
  fun bulto24_fractionedToPaqueteClearsPriceInsteadOfChargingFullBulto() {
    val paq = OrderFractionCalculator.resolve(harinaBulto24, OrderFraction.PAQUETE)
    assertEquals("paquete", paq.unitLabel)
    assertNull(paq.estimatedPrice)
    assertFalse(paq.isCatalogBaseUnit)
  }

  @Test
  fun unitCatalogWithKnownPackSizeScalesToMediaCajaAndBulto() {
    val halfBox = OrderFractionCalculator.resolve(pastaUnidad, OrderFraction.MEDIA_CAJA)
    assertEquals("media caja (6 u)", halfBox.unitLabel)
    assertEquals(9.0, halfBox.estimatedPrice!!, 0.001)

    val bulto = OrderFractionCalculator.resolve(pastaUnidad, OrderFraction.BULTO)
    assertEquals("bulto x 12", bulto.unitLabel)
    assertEquals(18.0, bulto.estimatedPrice!!, 0.001)

    val unit = OrderFractionCalculator.resolve(pastaUnidad, OrderFraction.UNIDAD)
    assertEquals("unidad", unit.unitLabel)
    assertEquals(1.50, unit.estimatedPrice!!, 0.001)
    assertTrue(unit.isCatalogBaseUnit)
  }

  @Test
  fun detectsActiveFractionForAllSupportedLabels() {
    assertEquals(OrderFraction.MEDIA_CAJA, OrderFractionCalculator.detectActiveFraction("media caja (6 u)", "caja x 12"))
    assertEquals(OrderFraction.PAQUETE, OrderFractionCalculator.detectActiveFraction("paquete", "bulto x 24"))
    assertEquals(OrderFraction.UNIDAD, OrderFractionCalculator.detectActiveFraction("unidad", "bulto x 24"))
    assertEquals(OrderFraction.BULTO, OrderFractionCalculator.detectActiveFraction("caja x 12", "caja x 12"))
  }

  @Test
  fun whatsAppOrderFormatterPrintsFractionedPresentationsCleanly() {
    val resHalf = OrderFractionCalculator.resolve(aceiteCaja12, OrderFraction.MEDIA_CAJA)
    val pedido = Pedido(
      id = 1L,
      proveedorId = 10L,
      proveedorNombre = "Distribuidora Norte",
      incluirPrecios = true,
      items = listOf(
        PedidoItem(
          productoId = aceiteCaja12.id,
          nombre = aceiteCaja12.nombre,
          unidad = resHalf.unitLabel,
          precioUnitario = resHalf.estimatedPrice,
          cantidad = 1.0,
        ),
        PedidoItem(
          productoId = harinaBulto24.id,
          nombre = harinaBulto24.nombre,
          unidad = "unidad",
          precioUnitario = 1.0,
          cantidad = 6.0,
        ),
      ),
    )
    val msg = WhatsAppOrderFormatter.format(pedido)
    assertTrue(msg.contains("Cant.: 1 media caja (6 u) × $15,00 = $15,00"))
    assertTrue(msg.contains("Cant.: 6 unidad × $1,00 = $6,00"))
    assertTrue(msg.contains("Total estimado:* $21,00"))
  }
}
