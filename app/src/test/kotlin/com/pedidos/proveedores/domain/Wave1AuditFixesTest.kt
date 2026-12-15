package com.pedidos.proveedores.domain

import com.pedidos.proveedores.data.local.PricingSettings
import com.pedidos.proveedores.data.local.SqliteFtsQueryBuilder
import com.pedidos.proveedores.domain.model.CatalogoArchivo
import com.pedidos.proveedores.domain.model.CatalogoFormato
import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.Proveedor
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.domain.pricing.PricingIntelligenceEngine
import com.pedidos.proveedores.ui.IsaacPosSyncUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Wave1AuditFixesTest {

  @Test
  fun parseDecimalInput_preservesThreeDecimalUsdWithoutThousandsMultiplication() {
    assertEquals(1.25, PriceParser.parseDecimalInput("1.250")!!, 0.0001)
    assertEquals(1.25, PriceParser.parseDecimalInput("1,250")!!, 0.0001)
    assertEquals(2.375, PriceParser.parseDecimalInput("2.375")!!, 0.0001)
    assertEquals(0.5, PriceParser.parseDecimalInput("0,500")!!, 0.0001)
  }

  @Test
  fun priceParser_distinguishesUsdThreeDecimalsFromVesThousands() {
    assertEquals(1.25, PriceParser.parse("USD 1.250")!!, 0.0001)
    assertEquals(2.375, PriceParser.parse("Ref. 2.375")!!, 0.0001)
    assertEquals(18500.0, PriceParser.parse("Bs. 18.500")!!, 0.0001)
    assertEquals(18500.0, PriceParser.parse("$ 18.500")!!, 0.0001)
    assertEquals(1250.5, PriceParser.parse("$1.250,50")!!, 0.0001)
    assertEquals("46,1234", PriceParser.formatRate(46.1234))
  }

  @Test
  fun ftsQueryBuilder_keepsLowercaseBrandWordsWhileFilteringUppercaseOperators() {
    assertEquals("not* mayo* 500g*", SqliteFtsQueryBuilder.buildMatchExpression("Not Mayo 500g"))
    assertEquals("harina* pan*", SqliteFtsQueryBuilder.buildMatchExpression("Harina OR PAN"))
  }

  @Test
  fun pedido_totalEfectivoAndSaldoUseReceivedTotalAndPersistedCurrency() {
    val pedidoVes = Pedido(
      id = 42L,
      proveedorId = 1L,
      proveedorNombre = "Distribuidora Norte",
      estado = PedidoEstado.RECIBIDO,
      estadoPago = EstadoPagoPedido.ABONADO,
      montoPagado = 256.0,
      recibidoEn = 1_700_000_000_000L,
      moneda = MonedaCatalogo.VES,
      items = listOf(
        PedidoItem(
          id = 1L,
          pedidoId = 42L,
          nombre = "Harina 1kg",
          precioUnitario = 28.0,
          cantidad = 10.0,
          cantidadRecibida = 8.0,
          costoFacturado = 32.0,
        )
      ),
    )

    assertEquals("Bs. ", pedidoVes.simboloMoneda)
    assertEquals(280.0, pedidoVes.totalEstimado!!, 0.01)
    assertEquals(256.0, pedidoVes.totalRecibido!!, 0.01)
    assertEquals(256.0, pedidoVes.totalEfectivo!!, 0.01)
    assertEquals(0.0, pedidoVes.saldoPendiente, 0.01)
  }

  @Test
  fun optimalOrderPlan_setsUsdCurrencyEvenWhenSourceCatalogWasVes() {
    val prov = Proveedor(id = 1L, nombre = "Prov VES")
    val catVes = CatalogoArchivo(
      id = 10L,
      proveedorId = 1L,
      nombreArchivo = "lista_bs.pdf",
      formato = CatalogoFormato.PDF,
      rutaLocal = "/tmp/lista_bs.pdf",
      productosImportados = 1,
      moneda = MonedaCatalogo.VES,
      tasaFijaBs = 50.0,
    )
    val prod = Producto(
      id = 100L,
      proveedorId = 1L,
      catalogoId = 10L,
      codigo = "7591234567890",
      nombre = "Arroz 1kg",
      unidad = "u",
      precio = 100.0, // Bs 100 / 50 = $2 USD
      stockPos = 0.0,
    )
    val settings = PricingSettings(tasaBsPorUsd = 50.0)
    val summary = PricingIntelligenceEngine.analyze(
      proveedores = listOf(prov),
      productos = listOf(prod),
      catalogos = listOf(catVes),
      posProducts = emptyList(),
      historialPrecios = emptyList(),
      settings = settings,
    )
    val plan = PricingIntelligenceEngine.buildOptimalOrderPlan(
      allOffers = summary.allOffers,
      lowStockThreshold = 5.0,
      onlyLowStock = true,
      minSavingsPercent = 0.0,
    )
    val drafts = PricingIntelligenceEngine.buildDraftPedidosFromPlan(plan)
    assertEquals(1, drafts.size)
    assertEquals(MonedaCatalogo.USD, drafts.first().moneda)
    assertEquals("$", drafts.first().simboloMoneda)
    val unitPrice = drafts.first().items.first().precioUnitario
    assertNotNull(unitPrice)
    assertEquals(2.0, unitPrice!!, 0.01)
  }

  @Test
  fun testSuccessState_isDistinctFromErrorState() {
    val okState: IsaacPosSyncUiState = IsaacPosSyncUiState.TestSuccess("Conexión exitosa")
    assertFalse(okState is IsaacPosSyncUiState.Error)
    assertTrue(okState is IsaacPosSyncUiState.TestSuccess)
  }
}
