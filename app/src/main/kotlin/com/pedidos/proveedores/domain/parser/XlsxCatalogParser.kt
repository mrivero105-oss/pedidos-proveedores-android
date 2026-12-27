package com.pedidos.proveedores.domain.parser

import com.pedidos.proveedores.domain.model.ProductoImportado
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.StringReader
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/**
 * Lector streaming nativo y liviano de libros Excel (.xlsx / OpenXML) mediante SAX.
 * Evita cargar árboles DOM en RAM (previniendo OOM en catálogos grandes), protege contra XXE
 * y funciona de forma idéntica en Android API 26–36 y tests JVM.
 */
object XlsxCatalogParser {

  data class XlsxParseOutput(
    val productos: List<ProductoImportado>,
    val advertencia: String? = null,
  )

  private val ole2Header = byteArrayOf(
    0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte()
  )

  private const val MAX_TOTAL_UNZIPPED_BYTES = 64 * 1024 * 1024
  private const val MAX_COLUMNS_PER_ROW = 64

  fun parse(inputStream: InputStream): XlsxParseOutput {
    val buffered = BufferedInputStream(inputStream)
    buffered.mark(8)
    val header = ByteArray(4)
    val headerRead = buffered.read(header)
    buffered.reset()

    if (headerRead >= 4 &&
      header[0] == ole2Header[0] &&
      header[1] == ole2Header[1] &&
      header[2] == ole2Header[2] &&
      header[3] == ole2Header[3]
    ) {
      return XlsxParseOutput(
        productos = emptyList(),
        advertencia = "Este archivo usa formato Excel antiguo (.xls). Guárdalo como Excel moderno (.xlsx) o CSV para importarlo automáticamente.",
      )
    }

    val entries = mutableMapOf<String, ByteArray>()
    var totalReadBytes = 0
    ZipInputStream(buffered).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val normalizedName = entry.name.replace("\\", "/").removePrefix("/")
          if (isRelevantXlsxXmlEntry(normalizedName)) {
            val remaining = MAX_TOTAL_UNZIPPED_BYTES - totalReadBytes
            if (remaining > 0) {
              val data = readBoundedBytes(zis, remaining)
              totalReadBytes += data.size
              entries[normalizedName] = data
            }
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    if (entries.isEmpty()) {
      return XlsxParseOutput(
        productos = emptyList(),
        advertencia = "No se pudo leer el archivo Excel (.xlsx). Verifica que el archivo no esté dañado o protegido con contraseña.",
      )
    }

    val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
    val sheetInfos = resolveSheetEntries(entries)

    if (sheetInfos.isEmpty()) {
      return XlsxParseOutput(
        productos = emptyList(),
        advertencia = "El archivo Excel no contiene hojas de cálculo legibles.",
      )
    }

    val allProducts = mutableListOf<ProductoImportado>()
    var nextTempId = 1
    val useSheetAsCategory = sheetInfos.size > 1

    for ((sheetName, sheetPath) in sheetInfos) {
      val sheetBytes = entries[sheetPath] ?: continue
      val rows = parseWorksheet(sheetBytes, sharedStrings)
      val defaultCat = if (useSheetAsCategory && !isGenericSheetName(sheetName)) sheetName else ""
      val mapped = TabularCatalogMapper.mapRows(
        rows = rows,
        defaultCategory = defaultCat,
        startTempId = nextTempId,
      )
      allProducts.addAll(mapped)
      nextTempId += mapped.size
    }

    val warning = if (allProducts.isEmpty()) {
      "No se detectaron productos en las hojas del Excel. Verifica que tenga columnas con nombre de producto y precio."
    } else null

    return XlsxParseOutput(productos = allProducts, advertencia = warning)
  }

  private fun isGenericSheetName(name: String): Boolean {
    val lower = name.trim().lowercase()
    return Regex("^(hoja|sheet|pagina|page)\\s*\\d*$").matches(lower)
  }

  private fun isRelevantXlsxXmlEntry(path: String): Boolean {
    val lower = path.lowercase()
    return lower == "xl/sharedstrings.xml" ||
      lower == "xl/workbook.xml" ||
      lower == "xl/_rels/workbook.xml.rels" ||
      (lower.startsWith("xl/worksheets/") && lower.endsWith(".xml"))
  }

  private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    var total = 0
    while (true) {
      val read = input.read(buf)
      if (read == -1) break
      val allowed = minOf(read, maxBytes - total)
      if (allowed > 0) {
        out.write(buf, 0, allowed)
        total += allowed
      }
      if (total >= maxBytes) break
    }
    return out.toByteArray()
  }

  private fun parseWithSecureSax(xmlBytes: ByteArray, handler: DefaultHandler) {
    val factory = SAXParserFactory.newInstance().apply {
      isNamespaceAware = false
      listOf(
        "http://apache.org/xml/features/disallow-doctype-decl" to true,
        "http://xml.org/sax/features/external-general-entities" to false,
        "http://xml.org/sax/features/external-parameter-entities" to false,
        "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false,
      ).forEach { (feature, value) ->
        runCatching { setFeature(feature, value) }
      }
    }
    val reader = factory.newSAXParser().xmlReader
    reader.entityResolver = org.xml.sax.EntityResolver { _, _ -> InputSource(StringReader("")) }
    reader.contentHandler = handler
    reader.parse(InputSource(ByteArrayInputStream(xmlBytes)))
  }

  private fun localName(qName: String?): String =
    qName?.substringAfter(':').orEmpty()

  private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
    val strings = ArrayList<String>()
    val handler = object : DefaultHandler() {
      private var inSi = false
      private var inT = false
      private var inRPh = false
      private val current = StringBuilder()

      override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
        when (localName(qName)) {
          "si" -> { inSi = true; current.clear() }
          "rPh" -> if (inSi) inRPh = true
          "t" -> if (inSi && !inRPh) inT = true
        }
      }

      override fun characters(ch: CharArray, start: Int, length: Int) {
        if (inSi && inT) current.appendRange(ch, start, start + length)
      }

      override fun endElement(uri: String?, localName: String?, qName: String?) {
        when (localName(qName)) {
          "t" -> inT = false
          "rPh" -> inRPh = false
          "si" -> {
            if (inSi) {
              strings.add(current.toString())
              inSi = false
            }
          }
        }
      }
    }
    parseWithSecureSax(xmlBytes, handler)
    return strings
  }

  private fun resolveSheetEntries(entries: Map<String, ByteArray>): List<Pair<String, String>> {
    val workbookBytes = entries["xl/workbook.xml"]
    val relsBytes = entries["xl/_rels/workbook.xml.rels"]

    if (workbookBytes != null && relsBytes != null) {
      val relMap = mutableMapOf<String, String>()
      parseWithSecureSax(
        relsBytes,
        object : DefaultHandler() {
          override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            if (localName(qName) == "Relationship" && attributes != null) {
              val id = attributes.getValue("Id").orEmpty()
              val target = attributes.getValue("Target").orEmpty().replace("\\", "/").removePrefix("/")
              val fullPath = if (target.startsWith("xl/")) target else "xl/$target"
              if (id.isNotBlank()) relMap[id] = fullPath
            }
          }
        },
      )

      val result = mutableListOf<Pair<String, String>>()
      var sheetIdx = 0
      parseWithSecureSax(
        workbookBytes,
        object : DefaultHandler() {
          override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            if (localName(qName) == "sheet" && attributes != null) {
              sheetIdx++
              val name = attributes.getValue("name")?.takeIf { it.isNotBlank() } ?: "Hoja $sheetIdx"
              val rId = attributes.getValue("r:id") ?: attributes.getValue("id").orEmpty()
              val path = relMap[rId]
              if (path != null && entries.containsKey(path)) {
                result.add(name to path)
              }
            }
          }
        },
      )
      if (result.isNotEmpty()) return result
    }

    return entries.keys
      .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
      .sorted()
      .mapIndexed { idx, path -> "Hoja ${idx + 1}" to path }
  }

  private fun parseWorksheet(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    val handler = object : DefaultHandler() {
      private var inRow = false
      private var inCell = false
      private var inValue = false
      private var inText = false
      private var cellType = ""
      private var cellColIdx = 0
      private var fallbackCol = 0
      private var maxCol = -1
      private val cellBuffer = StringBuilder()
      private val cellsByCol = mutableMapOf<Int, String>()

      override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
        when (localName(qName)) {
          "row" -> {
            inRow = true
            cellsByCol.clear()
            maxCol = -1
            fallbackCol = 0
          }
          "c" -> if (inRow) {
            inCell = true
            cellType = attributes?.getValue("t").orEmpty()
            val ref = attributes?.getValue("r").orEmpty()
            cellColIdx = if (ref.isNotBlank()) columnRefToIndex(ref) else fallbackCol
            fallbackCol = cellColIdx + 1
            cellBuffer.clear()
          }
          "v" -> if (inCell) { inValue = true; cellBuffer.clear() }
          "t" -> if (inCell && cellType == "inlineStr") { inText = true }
        }
      }

      override fun characters(ch: CharArray, start: Int, length: Int) {
        if (inValue || inText) {
          cellBuffer.appendRange(ch, start, start + length)
        }
      }

      override fun endElement(uri: String?, localName: String?, qName: String?) {
        when (localName(qName)) {
          "v" -> inValue = false
          "t" -> inText = false
          "c" -> if (inCell) {
            if (cellColIdx < MAX_COLUMNS_PER_ROW) {
              val raw = cellBuffer.toString()
              val resolved = when (cellType) {
                "s" -> {
                  val idx = raw.trim().toIntOrNull()
                  if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                }
                "inlineStr", "str", "e" -> raw
                "b" -> if (raw.trim() == "1") "Sí" else "No"
                else -> formatOpenXmlNumericValue(raw)
              }.trim()
              if (resolved.isNotEmpty()) {
                cellsByCol[cellColIdx] = resolved
                if (cellColIdx > maxCol) maxCol = cellColIdx
              }
            }
            inCell = false
            inValue = false
            inText = false
          }
          "row" -> if (inRow) {
            if (maxCol >= 0 && cellsByCol.isNotEmpty()) {
              rows.add((0..maxCol).map { col -> cellsByCol[col].orEmpty() })
            }
            inRow = false
          }
        }
      }
    }
    parseWithSecureSax(xmlBytes, handler)
    return rows
  }

  internal fun formatOpenXmlNumericValue(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val bd = runCatching { BigDecimal(trimmed) }.getOrNull() ?: return trimmed
    val stripped = bd.stripTrailingZeros()
    if (stripped.scale() <= 0) {
      return stripped.toBigInteger().toString()
    }
    val rounded = if (stripped.scale() > 4) {
      bd.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros()
    } else {
      stripped
    }
    if (rounded.scale() <= 0) {
      return rounded.toBigInteger().toString()
    }
    if (rounded.scale() == 3) {
      return rounded.setScale(4, RoundingMode.HALF_UP).toPlainString()
    }
    return rounded.toPlainString()
  }

  internal fun columnRefToIndex(cellRef: String): Int {
    var col = 0
    for (ch in cellRef) {
      if (ch.isLetter()) {
        col = col * 26 + (ch.uppercaseChar() - 'A' + 1)
      } else {
        break
      }
    }
    return (col - 1).coerceAtLeast(0)
  }
}
