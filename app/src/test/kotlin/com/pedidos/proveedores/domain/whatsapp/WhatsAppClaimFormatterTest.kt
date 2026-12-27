package com.pedidos.proveedores.domain.whatsapp

import com.pedidos.proveedores.data.local.BusinessProfile
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.model.PedidoItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppClaimFormatterTest {

  @Test
  fun sanitizesMarkdownAndFormatsDeliveryDiscrepancyClaim() {
    val pedido = Pedido(
      id = 7,
      proveedorId = 1,
      proveedorNombre = "Dist_Central *Mayor*",
      numeroOc = "OC-2026-0042",
      estado = PedidoEstado.RECIBIDO,
      recibidoEn = 1_766_000_000_000L,
      notasRecepcion = "Enviar nota de crédito",
      items = listOf(
        PedidoItem(id = 1, nombre = "Azúcar ~Refinada~ 1kg", unidad = "bulto", cantidad = 5.0, precioUnitario = 18.0, cantidadRecibida = 3.0, costoFacturado = 20.0),
        PedidoItem(id = 2, nombre = "Sal 1kg", unidad = "bulto", cantidad = 2.0, precioUnitario = 5.0, cantidadRecibida = 2.0, costoFacturado = 5.0),
      ),
    )
    val profile = BusinessProfile(nombreNegocio = "Abasto Isaac", rif = "J-12345678-9")
    val claim = WhatsAppOrderFormatter.formatDeliveryDiscrepancyClaim(pedido, "$", profile)

    assertTrue(claim.contains("OC-2026-0042"))
    assertTrue(claim.contains("Abasto Isaac"))
    assertTrue(claim.contains("Azúcar Refinada 1kg"))
    assertTrue(claim.contains("faltan 2"))
    assertFalse(claim.contains("Sal 1kg"))
    assertFalse(claim.contains("~"))
    assertFalse(claim.contains("_"))
  }
}
