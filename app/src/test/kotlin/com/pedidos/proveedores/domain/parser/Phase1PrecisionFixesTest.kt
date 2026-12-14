package com.pedidos.proveedores.domain.parser

import com.pedidos.proveedores.data.local.PricingSettings
import com.pedidos.proveedores.domain.model.IsaacPosProducto
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.Proveedor
import com.pedidos.proveedores.domain.pricing.PricingIntelligenceEngine
import com.pedidos.proveedores.domain.reconcile.CatalogReconciler
import com.pedidos.proveedores.domain.whatsapp.WhatsAppOrderFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1PrecisionFixesTest {

  @Test
  fun priceParser_handlesZeroCommaThreeDecimals_refAndVesAndFormulas() {
    assertEquals(0.5, PriceParser.parse("0,500")!!, 0.0001)
    assertEquals(18.5, PriceParser.parse("Ref. 18.50")!!, 0.0001)
    assertEquals(1250.0, PriceParser.parse("VES 1.250,00")!!, 0.0001)
    assertEquals(12.5, PriceParser.parse("12,50 US$")!!, 0.0001)
    assertEquals(13.3489655, PriceParser.parse("13.3489655")!!, 0.0001)
  }

  @Test
  fun xlsxOpenXmlNumeric_preventsFormulaNulls_x1000Bug_andScientificBarcode() {
    assertEquals("7591234567890", XlsxCatalogParser.formatOpenXmlNumericValue("7.59123456789E12"))
    val threeDecimals = XlsxCatalogParser.formatOpenXmlNumericValue("1.375")
    assertEquals(1.375, PriceParser.parse(threeDecimals)!!, 0.0001)
    val formulaVal = XlsxCatalogParser.formatOpenXmlNumericValue("13.348965517241379")
    assertEquals(13.349, PriceParser.parse(formulaVal)!!, 0.001)
  }

  @Test
  fun whatsAppParser_handlesThousandsNoDecimals_ref_disponible_andPerUnitDualPrices() {
    val msg = """
      LISTA ACTUALIZADA
      Harina PAN 1kg Bs. 1.250
      Aceite Mazeite 1L Bs 18.500
      Disponible Café Amanecer 200g x 20 $18.50
      Arroz Primor 1kg (Bulto x 20) $19.00 / $0.95 c/u
      Atún Margarita 140g Bulto x 48 - $0.85 c/u
      Azúcar Montalbán 1kg Ref. 1.45
    """.trimIndent()

    val res = WhatsAppCatalogTextParser.parse(msg)
    assertEquals(6, res.productos.size)

    val harina = res.productos.first { it.nombre.contains("Harina PAN") }
    assertEquals(1250.0, harina.precio!!, 0.01)

    val aceite = res.productos.first { it.nombre.contains("Aceite Mazeite") }
    assertEquals(18500.0, aceite.precio!!, 0.01)

    val cafe = res.productos.first { it.nombre.contains("Café Amanecer") }
    assertEquals(18.5, cafe.precio!!, 0.01)

    val arroz = res.productos.first { it.nombre.contains("Arroz Primor") }
    assertEquals(19.0, arroz.precio!!, 0.01)
    assertTrue(arroz.unidad.lowercase().contains("20"))

    val atun = res.productos.first { it.nombre.contains("Atún Margarita") }
    assertEquals(0.85, atun.precio!!, 0.01)
    assertEquals("u", atun.unidad)

    val azucar = res.productos.first { it.nombre.contains("Azúcar") }
    assertEquals(1.45, azucar.precio!!, 0.01)
  }

  @Test
  fun whatsAppOrderFormatter_supportsBsSymbolAndSanitizesIntlZeroPhone() {
    assertEquals("584141234567", WhatsAppOrderFormatter.sanitizePhone("+58 0414-1234567"))
    assertEquals("584121234567", WhatsAppOrderFormatter.sanitizePhone("00584121234567"))

    val pedido = Pedido(
      proveedorId = 1L,
      proveedorNombre = "Distribuidora Oriente",
      incluirPrecios = true,
      items = listOf(PedidoItem(nombre = "Harina PAN", unidad = "bulto", precioUnitario = 1250.0, cantidad = 2.0)),
    )
    val text = WhatsAppOrderFormatter.format(pedido, incluirPrecios = true, currencySymbol = "Bs. ")
    assertTrue(text.contains("Bs. 1.250,00"))
    assertTrue(text.contains("Bs. 2.500,00"))
  }

  @Test
  fun reconciler_doesNotPenalizeLiquidProductWithBulkWeightInUnit() {
    val local = Producto(
      id = 10L,
      proveedorId = 1L,
      nombre = "Aceite Mazeite 1L",
      unidad = "bulto x 12 u (11kg)",
      precio = 24.0,
    )
    val pos = IsaacPosProducto(
      productoId = "pos-1",
      nombre = "Aceite Mazeite 1L",
      stockActual = 3.0,
      proveedorNombreRemoto = "Distribuidora",
    )
    val report = CatalogReconciler.reconcile(
      catalogProducts = listOf(local),
      allProviderProducts = listOf(local),
      allPosProducts = listOf(pos),
      providerName = "Distribuidora",
    )
    assertEquals(1, report.sugeridos.size)
    assertTrue(report.sugeridos.first().best.score >= 0.90)
  }

  @Test
  fun pricingEngine_extractsPackWithUnicodeMultiplyAndMatchesEanAcrossSuppliers() {
    assertEquals(20.0, PricingIntelligenceEngine.extractPackUnitsFromProductName("Harina PAN 1kg × 20")!!, 0.01)

    val provA = Proveedor(id = 1L, nombre = "Prov A")
    val provB = Proveedor(id = 2L, nombre = "Prov B")
    val pos = IsaacPosProducto(
      productoId = "p100",
      codigoBarra = "7591016000017",
      nombre = "Harina PAN 1kg",
      stockActual = 2.0,
      stockMinimo = 10.0,
    )
    val prodA = Producto(id = 1L, proveedorId = 1L, codigo = "7591016000017", nombre = "Harina PAN", unidad = "u", precio = 1.20, isaacPosId = "p100")
    // Prov B sin isaacPosId aún, pero con mismo EAN-13
    val prodB = Producto(id = 2L, proveedorId = 2L, codigo = "7591016000017", nombre = "Harina PAN Maiz", unidad = "u", precio = 1.05, isaacPosId = null)

    val summary = PricingIntelligenceEngine.analyze(
      proveedores = listOf(provA, provB),
      productos = listOf(prodA, prodB),
      catalogos = emptyList(),
      posProducts = listOf(pos),
      historialPrecios = emptyList(),
      settings = PricingSettings(tasaBsPorUsd = 40.0),
    )
    assertEquals(1, summary.comparisons.size)
    assertNotNull(summary.comparisons.first().stockPos)
    assertEquals(2L, summary.comparisons.first().cheapestOffer.proveedor.id)
  }
}
