package com.pedidos.proveedores.ui

import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.OrderFraction
import com.pedidos.proveedores.domain.model.PedidoPago
import com.pedidos.proveedores.domain.model.Producto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OrderDraftAndPaymentTest {

  @Test
  fun multiDraftControllerIsolatesDraftsPerSupplierAndPersistsJson() {
    val controller = OrderDraftController()
    val d1 = OrderDraftState(proveedorId = 1L, quantitiesByProductId = mapOf(10L to 3.0))
    val d2 = OrderDraftState(proveedorId = 2L, quantitiesByProductId = mapOf(20L to 5.0))
    controller.store(d1)
    controller.store(d2)

    assertEquals(3.0, controller.getForProveedor(1L)?.quantitiesByProductId?.get(10L))
    assertEquals(5.0, controller.getForProveedor(2L)?.quantitiesByProductId?.get(20L))

    val encoded = controller.encodeDraft(d1)!!
    val decoded = controller.decodeDraft(encoded)!!
    assertEquals(1L, decoded.proveedorId)
    assertEquals(3.0, decoded.quantitiesByProductId[10L])

    controller.removeForProveedor(1L)
    assertNull(controller.getForProveedor(1L))
    assertEquals(1, controller.draftCountsByProveedor().size)
  }

  @Test
  fun applyFractionDividesHalfBoxPrice() {
    val controller = OrderDraftController()
    val prod = Producto(id = 99L, proveedorId = 1L, nombre = "Harina", unidad = "bulto x 20", precio = 20.0)
    val updated = controller.applyFraction(OrderDraftState(proveedorId = 1L), prod, OrderFraction.MEDIA_CAJA)
    assertEquals(10.0, updated.customPricesByProductId[99L]!!, 0.001)
  }

  @Test
  fun paymentConvertsBolivaresToUsdOrderCurrency() {
    val paymentBs = PedidoPago(
      pedidoId = 1L,
      monto = 4500.0,
      moneda = MonedaCatalogo.VES,
      tasaBcv = 90.0,
    )
    assertEquals(50.0, paymentBs.montoEnMonedaPedido(MonedaCatalogo.USD), 0.001)
    assertEquals(4500.0, paymentBs.montoEnMonedaPedido(MonedaCatalogo.VES), 0.001)
  }
}
