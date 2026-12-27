package com.pedidos.proveedores.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxStreamingParserTest {

  @Test
  fun saxParserReadsSharedStringsIgnoresRubyAndPreservesEanAndCols() {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      fun put(path: String, xml: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(xml.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
      }
      put(
        "xl/sharedStrings.xml",
        """<sst><si><t>Codigo</t></si><si><t>Producto</t></si><si><t>Precio</t></si><si><t>Café </t><rPh><t>NO</t></rPh><t>Amanecer</t></si></sst>""",
      )
      put(
        "xl/workbook.xml",
        """<workbook><sheets><sheet name="Lista" r:id="rId1"/></sheets></workbook>""",
      )
      put(
        "xl/_rels/workbook.xml.rels",
        """<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""",
      )
      put(
        "xl/worksheets/sheet1.xml",
        """
        <worksheet><sheetData>
          <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="D1" t="s"><v>2</v></c></row>
          <row r="2"><c r="A2"><v>7.59123456789E12</v></c><c r="B2" t="s"><v>3</v></c><c r="D2"><v>13.375</v></c></row>
        </sheetData></worksheet>
        """.trimIndent(),
      )
    }

    val out = XlsxCatalogParser.parse(ByteArrayInputStream(baos.toByteArray()))
    assertEquals(1, out.productos.size)
    assertEquals("7591234567890", out.productos[0].codigo)
    assertEquals("Café Amanecer", out.productos[0].nombre)
    assertEquals(13.375, out.productos[0].precio ?: 0.0, 0.0001)
  }
}
