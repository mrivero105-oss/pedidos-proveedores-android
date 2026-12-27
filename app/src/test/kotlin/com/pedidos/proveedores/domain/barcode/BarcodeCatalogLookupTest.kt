package com.pedidos.proveedores.domain.barcode

import com.pedidos.proveedores.domain.model.IsaacPosProducto
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.Proveedor
import org.junit.Assert.assertEquals
import org.junit.Test

class BarcodeCatalogLookupTest {

  @Test
  fun matchesUpcAndEanAndSortsSuppliersByLowestCost() {
    val provA = Proveedor(id = 1, nombre = "Proveedor Caro")
    val provB = Proveedor(id = 2, nombre = "Proveedor Barato")
    val prods = listOf(
      Producto(id = 1, proveedorId = 1, codigo = "0759123456789", nombre = "Producto X", precio = 22.0),
      Producto(id = 2, proveedorId = 2, codigo = "759123456789", nombre = "Producto X", precio = 18.5),
    )
    val pos = listOf(
      IsaacPosProducto(productoId = "p1", codigoBarra = "0759123456789", nombre = "Producto X", stockActual = 1.0),
    )
    val result = BarcodeCatalogLookup.lookup("759123456789", prods, listOf(provA, provB), pos)
    assertEquals(2, result.localProducts.size)
    assertEquals(2L, result.localProducts[0].first.proveedorId)
    assertEquals("p1", result.posProduct?.productoId)
  }
}
