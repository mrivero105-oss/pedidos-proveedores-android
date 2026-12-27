package com.pedidos.proveedores.domain.voice

import com.pedidos.proveedores.domain.model.OrderFraction
import com.pedidos.proveedores.domain.model.Producto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class VoiceOrderParserTest {

  private val catalog = listOf(
    Producto(id = 1, proveedorId = 1, nombre = "Harina Pan 1kg", unidad = "bulto x 20", precio = 19.5),
    Producto(id = 2, proveedorId = 1, nombre = "Aceite Mazeite 1L", unidad = "caja x 12", precio = 32.0),
    Producto(id = 3, proveedorId = 1, nombre = "Café Amanecer 200g", unidad = "paquete x 10", precio = 18.0),
  )

  @Test
  fun parsesSpanishNumbersFractionsAndCatalogMatches() {
    val entries = VoiceOrderParser.parseAndMatch(
      "dos bultos de harina pan, media caja de aceite mazeite y 3 paquetes de café amanecer",
      catalog,
    )
    assertEquals(3, entries.size)

    assertEquals(2.0, entries[0].quantity, 0.001)
    assertEquals(OrderFraction.BULTO, entries[0].fraction)
    assertEquals(1L, entries[0].matchedProduct?.id)

    assertEquals(1.0, entries[1].quantity, 0.001)
    assertEquals(OrderFraction.MEDIA_CAJA, entries[1].fraction)
    assertEquals(2L, entries[1].matchedProduct?.id)

    assertEquals(3.0, entries[2].quantity, 0.001)
    assertEquals(OrderFraction.PAQUETE, entries[2].fraction)
    assertNotNull(entries[2].matchedProduct)
    assertEquals(3L, entries[2].matchedProduct?.id)
  }
}
