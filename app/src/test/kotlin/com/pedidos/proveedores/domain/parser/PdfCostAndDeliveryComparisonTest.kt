package com.pedidos.proveedores.domain.parser

import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.ModoIvaCatalogo
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.model.PedidoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfCostAndDeliveryComparisonTest {

  @Test
  fun pdfTextExtractorHandlesTaxTagsDualCostsAndRefPrefix() {
    val sample = """
      LISTA DE PRECIOS MAYORISTAS +IVA
      COD001   HARINA PAN 1KG X 20   Bulto   $24.00   $1.20   (E)
      COD002   ACEITE MAZEITE 1L X 12   Caja   Ref. 31.50   (G)
      ARROZ MARY 1KG X 24 $19.00 / $0.79 c/u +IVA
      CAFE AMANECER 200G X 24  USD 42.80 Disp.
    """.trimIndent()

    val items = PdfTextProductExtractor.extractFromText(sample)
    assertEquals(4, items.size)

    assertEquals(24.00, items[0].precio!!, 0.001)
    assertEquals(31.50, items[1].precio!!, 0.001)
    assertEquals(19.00, items[2].precio!!, 0.001)
    assertEquals(42.80, items[3].precio!!, 0.001)

    val (moneda, iva) = PdfTextProductExtractor.detectPricingHints(sample)
    assertEquals(MonedaCatalogo.USD, moneda)
    assertEquals(ModoIvaCatalogo.SOLO_GRAVADOS, iva)
  }

  @Test
  fun pdfProductSheetParserExtractsExplicitRowCostWithoutConfusingBarcodeOrPermit() {
    val page = PdfPageLayout(
      pageNumber = 1,
      width = 600f,
      height = 800f,
      spans = listOf(
        PdfSpan(60f, 180f, 220f, 32f, 28f, "Café Amanecer"),
        PdfSpan(60f, 480f, 180f, 14f, 12f, "Cantidad de unidades por bulto: 24"),
        PdfSpan(40f, 600f, 110f, 12f, 10f, "Pesos y Gramajes"),
        PdfSpan(220f, 600f, 110f, 12f, 10f, "Permisos Sanitarios"),
        PdfSpan(360f, 600f, 110f, 12f, 10f, "Código de Barras"),
        PdfSpan(500f, 600f, 60f, 12f, 10f, "Costo"),
        PdfSpan(40f, 640f, 140f, 12f, 10f, "200g 4.8kg"),
        PdfSpan(220f, 640f, 80f, 12f, 10f, "A-159.570"),
        PdfSpan(360f, 640f, 120f, 12f, 10f, "7595461000032"),
        PdfSpan(500f, 640f, 60f, 12f, 10f, "$28.50"),
      ),
    )

    val items = PdfProductSheetParser.extractFromPages(listOf(page))
    assertEquals(1, items.size)
    assertEquals("7595461000032", items[0].codigo)
    assertNotNull(items[0].precio)
    assertEquals(28.50, items[0].precio!!, 0.001)
  }

  @Test
  fun pedidoDeliveryComparisonDetectsShortagesCostIncreasesAndRealBalance() {
    val itemExacto = PedidoItem(
      id = 1L,
      nombre = "Arroz Mary 1kg",
      unidad = "bulto",
      precioUnitario = 20.0,
      cantidad = 5.0,
      cantidadRecibida = 5.0,
      costoFacturado = 20.0,
    )
    assertFalse(itemExacto.tieneDiscrepanciaEntrega)
    assertEquals(100.0, itemExacto.subtotal!!, 0.001)
    assertEquals(100.0, itemExacto.subtotalRecibido!!, 0.001)

    val itemConFaltanteYAlza = PedidoItem(
      id = 2L,
      nombre = "Harina PAN 1kg",
      unidad = "bulto",
      precioUnitario = 18.0,
      cantidad = 10.0,
      cantidadRecibida = 8.0,
      costoFacturado = 19.50,
    )
    assertTrue(itemConFaltanteYAlza.tieneDiscrepanciaEntrega)
    assertEquals(-2.0, itemConFaltanteYAlza.diferenciaCantidad!!, 0.001)
    assertEquals(1.50, itemConFaltanteYAlza.diferenciaCostoUnitario!!, 0.001)
    assertEquals(180.0, itemConFaltanteYAlza.subtotal!!, 0.001)
    assertEquals(156.0, itemConFaltanteYAlza.subtotalRecibido!!, 0.001)
    assertEquals(-24.0, itemConFaltanteYAlza.diferenciaSubtotal!!, 0.001)

    val pedido = Pedido(
      id = 10L,
      proveedorId = 1L,
      proveedorNombre = "Distribuidora Polar",
      estado = PedidoEstado.RECIBIDO,
      estadoPago = EstadoPagoPedido.ABONADO,
      montoPagado = 100.0,
      recibidoEn = 1_700_000_000_000L,
      items = listOf(itemExacto, itemConFaltanteYAlza),
    )

    assertTrue(pedido.tieneRecepcionRegistrada)
    assertEquals(280.0, pedido.totalEstimado!!, 0.001)
    assertEquals(256.0, pedido.totalRecibido!!, 0.001)
    assertEquals(-24.0, pedido.diferenciaTotalEntrega!!, 0.001)
    assertEquals(1, pedido.cantidadDiscrepanciasEntrega)
    assertEquals(1, pedido.itemsFaltantesCount)
    assertEquals(1, pedido.itemsConAlzaCostoCount)
    // El saldo pendiente usa el monto real recibido (256 - 100 = 156), no el pedido original (280)
    assertEquals(156.0, pedido.saldoPendiente, 0.001)
  }
}
