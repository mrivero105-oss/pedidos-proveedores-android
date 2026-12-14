package com.pedidos.proveedores.domain.isaacpos

import com.pedidos.proveedores.domain.model.IsaacPosProducto
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.Proveedor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IsaacPosUnassignedSyncTest {

  @Test
  fun unassignedProductsNeverCreateFakeProvidersButStillUpdateLinkedLocalStock() {
    val localProv = Proveedor(id = 1L, nombre = "Distribuidora Polar")
    val localLinkedProduct = Producto(
      id = 10L,
      proveedorId = 1L,
      codigo = "7591000111222",
      nombre = "Harina PAN 1kg",
      unidad = "bulto",
      precio = 20.0,
      isaacPosId = "pos-unassigned-linked",
      stockPos = 15.0,
    )

    val remoteProducts = listOf(
      IsaacPosProducto(
        productoId = "pos-unassigned-linked",
        codigoBarra = "7591000111222",
        nombre = "Harina PAN 1kg",
        stockActual = 2.0,
        stockMinimo = 5.0,
        proveedorNombreRemoto = "",
      ),
      IsaacPosProducto(
        productoId = "pos-unassigned-orphan",
        codigoBarra = "7599999888777",
        nombre = "Producto Suelto Sin Proveedor",
        categoria = "Abarrotes",
        stockActual = 12.0,
        proveedorNombreRemoto = "",
      ),
      IsaacPosProducto(
        productoId = "pos-with-provider",
        codigoBarra = "7590000111000",
        nombre = "Arroz Mary 1kg",
        stockActual = 8.0,
        proveedorNombreRemoto = "Distribuidora Polar",
      ),
    )

    val plan = IsaacPosSyncMatcher.computeSyncPlan(
      remoteProducts = remoteProducts,
      localProveedores = listOf(localProv),
      localProductos = listOf(localLinkedProduct),
    )

    // Ningún proveedor falso creado desde categorías ni vacíos
    assertTrue(plan.providersToCreate.isEmpty())
    // Solo se inserta en proveedor el que sí tiene proveedor asignado
    assertEquals(1, plan.productsToInsertByProviderName.size)
    assertEquals("pos-with-provider", plan.productsToInsertByProviderName.first().posProduct.productoId)
    // Conteo exacto de productos sin proveedor en Isaac POS
    assertEquals(2, plan.summary.sinProveedorAsignado)
    // El producto ya vinculado localmente recibe su stock real actualizado aunque siga sin proveedor en el servidor
    assertEquals(1, plan.localProductUpdates.size)
    assertEquals(10L, plan.localProductUpdates.first().localProductId)
    assertEquals(2.0, plan.localProductUpdates.first().stockPos, 0.001)
    assertEquals(1, plan.summary.enBajoStock)
  }
}
