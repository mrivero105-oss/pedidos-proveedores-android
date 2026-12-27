package com.pedidos.proveedores.domain.export

import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.parser.XlsxCatalogParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class OrderTabularExporterTest {

  @Test
  fun encodesValidCsvWithBomAndFormulaNeutralization() {
    val pedido = Pedido(
      id = 1,
      proveedorId = 1,
      proveedorNombre = "=MALICIOSO",
      numeroOc = "OC-2026-0001",
      items = listOf(
        PedidoItem(nombre = "Harina Pan", unidad = "bulto", cantidad = 3.0, precioUnitario = 19.5),
      ),
    )
    val table = OrderTabularExporter.buildPurchaseOrderTable(pedido)
    val csvBytes = OrderTabularExporter.encodeCsvBytes(table)
    assertEquals(0xEF.toByte(), csvBytes[0])
    assertEquals(0xBB.toByte(), csvBytes[1])
    assertEquals(0xBF.toByte(), csvBytes[2])
    val text = String(csvBytes, Charsets.UTF_8)
    assertTrue(text.contains("'=MALICIOSO"))
    assertTrue(text.contains("Harina Pan"))
  }

  @Test
  fun generatedXlsxIsReadableByStreamingParser() {
    val table = OrderTabularExporter.SheetTable(
      sheetName = "OC-2026-0002",
      headers = listOf("Codigo", "Producto", "Unidad", "Precio"),
      rows = listOf(
        listOf("7591000000012", "Café Amanecer 200g", "bulto x 20", 24.5),
        listOf("7591000000029", "Arroz Primor 1kg", "bulto x 24", 18.75),
      ),
    )
    val xlsxBytes = OrderTabularExporter.encodeXlsxBytes(table)
    val parsed = XlsxCatalogParser.parse(ByteArrayInputStream(xlsxBytes))
    assertEquals(2, parsed.productos.size)
    assertEquals("Café Amanecer 200g", parsed.productos[0].nombre)
    assertEquals(24.5, parsed.productos[0].precio ?: 0.0, 0.001)
  }
}
