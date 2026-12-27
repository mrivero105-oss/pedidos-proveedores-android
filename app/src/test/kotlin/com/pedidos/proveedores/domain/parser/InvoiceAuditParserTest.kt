package com.pedidos.proveedores.domain.parser

import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.PedidoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class InvoiceAuditParserTest {

  @Test
  fun parsesGeminiInvoiceJsonAndMatchesOrderItems() {
    val json = """
      ```json
      {
        "numeroFactura": "FAC-9981",
        "moneda": "USD",
        "total": 115.0,
        "lineas": [
          {"codigo": "7591234567890", "nombre": "Harina Maíz Blanco", "cantidad": 4, "costoUnitario": 20.5},
          {"codigo": "", "nombre": "Aceite Girasol 1L", "cantidad": 2, "costoUnitario": 16.5}
        ]
      }
      ```
    """.trimIndent()

    val audit = InvoiceAuditParser.parseGeminiInvoiceJson(json)
    assertEquals("FAC-9981", audit.numeroFactura)
    assertEquals(MonedaCatalogo.USD, audit.monedaDetectada)
    assertEquals(2, audit.lineas.size)

    val orderItems = listOf(
      PedidoItem(id = 10, codigo = "7591234567890", nombre = "Harina Pan 1kg", cantidad = 5.0, precioUnitario = 19.0),
      PedidoItem(id = 11, codigo = "", nombre = "Aceite Girasol 1L", cantidad = 2.0, precioUnitario = 15.0),
    )
    val matched = InvoiceAuditParser.matchToOrderItems(orderItems, audit)
    assertEquals(2, matched.size)
    assertNotNull(matched[10L])
    assertEquals(4.0, matched[10L]!!.cantidadRecibida, 0.001)
    assertEquals(20.5, matched[10L]!!.costoFacturado!!, 0.001)
    assertEquals(16.5, matched[11L]!!.costoFacturado!!, 0.001)
  }

  @Test
  fun parsesBasicOcrFallbackLines() {
    val raw = """
      FACTURA: F-4421
      3 Bulto Arroz Primor 1kg $18.50
      TOTAL $55.50
    """.trimIndent()
    val audit = InvoiceAuditParser.parseFromOcrText(raw)
    assertEquals("F-4421", audit.numeroFactura)
    assertEquals(MonedaCatalogo.USD, audit.monedaDetectada)
    assertEquals(1, audit.lineas.size)
    assertEquals(3.0, audit.lineas[0].cantidadFacturada!!, 0.001)
    assertEquals(18.5, audit.lineas[0].costoUnitarioFacturado!!, 0.001)
  }
}
