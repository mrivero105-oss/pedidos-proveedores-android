package com.pedidos.proveedores.data.local

import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.model.Proveedor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2SqliteAndCommercialTest {

  @Test
  fun ftsQueryBuilderStripsAccentsOperatorsAndPunctuation() {
    assertEquals("azucar* cafe*", SqliteFtsQueryBuilder.buildMatchExpression("Azúcar Café"))
    assertEquals(
      "harina* pan* 1kg*",
      SqliteFtsQueryBuilder.buildMatchExpression("Harina \"PAN\" OR (1kg) AND pan"),
    )
    assertNull(SqliteFtsQueryBuilder.buildMatchExpression("   "))
    assertNull(SqliteFtsQueryBuilder.buildMatchExpression("AND OR NOT NEAR ***"))
  }

  @Test
  fun ftsQueryBuilderCapsTokenCountAtEight() {
    val expr = SqliteFtsQueryBuilder.buildMatchExpression("uno dos tres cuatro cinco seis siete ocho nueve diez")
    assertEquals("uno* dos* tres* cuatro* cinco* seis* siete* ocho*", expr)
  }

  @Test
  fun proveedorDaysAndCommercialTermsHelpersWork() {
    val parsed = Proveedor.parseDaysCsv("5, 1, 3, 9, 0, abc, 1")
    assertEquals(setOf(1, 3, 5), parsed)
    assertEquals("1,3,5", Proveedor.formatDaysCsv(parsed))
    assertEquals("Lun, Mié, Vie", Proveedor.formatDaysReadable("5,1,3"))

    val prov = Proveedor(
      nombre = "Distribuidora Alfa",
      pedidoMinimoUsd = 80.0,
      diasPedido = "1,4",
      diasCredito = 15,
    )
    assertTrue(prov.tieneCondicionesComerciales())
    assertTrue(prov.tocaPedirEnDia(1))
    assertTrue(prov.tocaPedirEnDia(4))
    assertFalse(prov.tocaPedirEnDia(2))

    val bare = Proveedor(nombre = "Básico")
    assertFalse(bare.tieneCondicionesComerciales())
  }

  @Test
  fun pedidoPaymentBalanceAndOverdueLogicAreAccurate() {
    val now = 1_700_000_000_000L
    val items = listOf(
      PedidoItem(nombre = "Harina PAN", cantidad = 4.0, precioUnitario = 25.0),
    )

    val pendienteVencido = Pedido(
      id = 1L,
      proveedorId = 1L,
      proveedorNombre = "Polar",
      estado = PedidoEstado.ENVIADO,
      estadoPago = EstadoPagoPedido.PENDIENTE,
      montoPagado = 0.0,
      fechaVencimiento = now - 86_400_000L,
      items = items,
    )
    assertEquals(100.0, pendienteVencido.saldoPendiente, 0.001)
    assertTrue(pendienteVencido.estaVencido(now))

    val abonadoAlDia = pendienteVencido.copy(
      estadoPago = EstadoPagoPedido.ABONADO,
      montoPagado = 35.0,
      fechaVencimiento = now + 86_400_000L,
    )
    assertEquals(65.0, abonadoAlDia.saldoPendiente, 0.001)
    assertFalse(abonadoAlDia.estaVencido(now))

    val pagado = pendienteVencido.copy(
      estadoPago = EstadoPagoPedido.PAGADO,
      montoPagado = 100.0,
    )
    assertEquals(0.0, pagado.saldoPendiente, 0.001)
    assertFalse(pagado.estaVencido(now))

    val borrador = pendienteVencido.copy(estado = PedidoEstado.BORRADOR)
    assertFalse(borrador.estaVencido(now))
  }

  @Test
  fun businessProfileConfiguredFlagWorks() {
    assertFalse(BusinessProfile().isConfigured)
    assertFalse(BusinessProfile(nombreNegocio = "   ", rif = "J-12345678-9").isConfigured)
    assertTrue(BusinessProfile(nombreNegocio = "Abasto Isaac C.A.").isConfigured)
  }
}
