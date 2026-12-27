package com.pedidos.proveedores.domain.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.pricing.PriceChangeItem
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Exportador tabular real CSV (UTF-8 con BOM para Excel en español) y Excel OpenXML (.xlsx)
 * sin dependencias externas pesadas. Compatible con JVM tests y Android API 26–36.
 */
object OrderTabularExporter {

  enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    CSV("csv", "text/csv", "CSV"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel (.xlsx)"),
  }

  data class SheetTable(
    val sheetName: String,
    val headers: List<String>,
    val rows: List<List<Any?>>,
  )

  fun buildPurchaseOrderTable(pedido: Pedido): SheetTable {
    val oc = pedido.numeroOc.ifBlank { "OC-${pedido.id}" }
    val headers = listOf(
      "OC",
      "Proveedor",
      "Código",
      "Producto",
      "Presentación",
      "Cant. Pedida",
      "Costo Pedido (${pedido.moneda.codigo})",
      "Subtotal Pedido",
      "Cant. Recibida",
      "Costo Facturado",
      "Subtotal Real",
      "Diferencia",
    )
    val rows = pedido.items.map { item ->
      listOf(
        oc,
        pedido.proveedorNombre,
        item.codigo,
        item.nombre,
        item.unidad,
        item.cantidad,
        item.precioUnitario,
        item.subtotal,
        item.cantidadRecibida,
        item.costoFacturado ?: if (item.cantidadRecibida != null) item.precioUnitario else null,
        item.subtotalRecibido,
        item.diferenciaSubtotal,
      )
    }
    return SheetTable(
      sheetName = sanitizeSheetName(oc),
      headers = headers,
      rows = rows,
    )
  }

  fun buildPayablesTable(pedidos: List<Pedido>): SheetTable {
    val df = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("es-ES"))
    val headers = listOf(
      "OC",
      "Proveedor",
      "Fecha",
      "Vencimiento",
      "Estado Pedido",
      "Estado Pago",
      "Moneda",
      "Total",
      "Abonado",
      "Saldo Pendiente",
      "Notas",
    )
    val rows = pedidos
      .filter { it.estado != PedidoEstado.BORRADOR }
      .map { p ->
        val total = p.totalEfectivo ?: 0.0
        listOf(
          p.numeroOc.ifBlank { "OC-${p.id}" },
          p.proveedorNombre,
          df.format(Date(p.creadoEn)),
          p.fechaVencimiento?.let { df.format(Date(it)) }.orEmpty(),
          p.estado.etiqueta,
          if (p.estaVencido()) "Vencido" else p.estadoPago.etiqueta,
          p.moneda.codigo,
          total,
          p.montoPagado,
          if (p.estadoPago == EstadoPagoPedido.PAGADO) 0.0 else p.saldoPendiente,
          p.notas,
        )
      }
    return SheetTable("CuentasPorPagar", headers, rows)
  }

  fun buildCostVariationsTable(alerts: List<PriceChangeItem>): SheetTable {
    val df = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("es-ES"))
    val headers = listOf(
      "Producto",
      "Proveedor",
      "Empaque",
      "Costo Anterior (USD/u)",
      "Costo Actual (USD/u)",
      "Variación %",
      "Fecha Cambio",
    )
    val rows = alerts.map { a ->
      listOf(
        a.productName,
        a.proveedorNombre,
        a.unidad,
        a.previousUnitCostUsd,
        a.currentUnitCostUsd,
        a.deltaPercent,
        df.format(Date(a.currentDateMillis)),
      )
    }
    return SheetTable("VariacionCostos", headers, rows)
  }

  fun encodeCsvBytes(table: SheetTable): ByteArray {
    val sb = StringBuilder()
    sb.append('\uFEFF') // BOM UTF-8 para acentos correctos en Microsoft Excel
    sb.append(table.headers.joinToString(";") { escapeCsvCell(it) }).append("\r\n")
    for (row in table.rows) {
      sb.append(row.joinToString(";") { escapeCsvCell(formatCellForCsv(it)) }).append("\r\n")
    }
    return sb.toString().toByteArray(Charsets.UTF_8)
  }

  fun encodeXlsxBytes(table: SheetTable): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zos ->
      fun putXml(path: String, content: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
      }

      putXml(
        "[Content_Types].xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>""".trimIndent(),
      )

      putXml(
        "_rels/.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".trimIndent(),
      )

      putXml(
        "xl/_rels/workbook.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""".trimIndent(),
      )

      val safeSheet = escapeXml(sanitizeSheetName(table.sheetName))
      putXml(
        "xl/workbook.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="$safeSheet" sheetId="1" r:id="rId1"/></sheets>
</workbook>""".trimIndent(),
      )

      putXml(
        "xl/styles.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1F2A6B"/></patternFill></fill>
  </fills>
  <borders count="1"><border/></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>""".trimIndent(),
      )

      val sheetXml = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        append("""<row r="1">""")
        table.headers.forEachIndexed { colIdx, text ->
          val ref = "${columnIndexToRef(colIdx)}1"
          append("""<c r="$ref" t="inlineStr" s="1"><is><t xml:space="preserve">${escapeXml(text)}</t></is></c>""")
        }
        append("""</row>""")
        table.rows.forEachIndexed { rowIdx, row ->
          val rNum = rowIdx + 2
          append("""<row r="$rNum">""")
          row.forEachIndexed { colIdx, raw ->
            if (raw != null) {
              val ref = "${columnIndexToRef(colIdx)}$rNum"
              if (raw is Number && raw.toDouble().isFinite()) {
                val formatted = String.format(Locale.US, "%.4f", raw.toDouble()).trimEnd('0').trimEnd('.')
                append("""<c r="$ref"><v>${formatted.ifEmpty { "0" }}</v></c>""")
              } else {
                val txt = raw.toString()
                if (txt.isNotEmpty()) {
                  append("""<c r="$ref" t="inlineStr"><is><t xml:space="preserve">${escapeXml(txt)}</t></is></c>""")
                }
              }
            }
          }
          append("""</row>""")
        }
        append("""</sheetData></worksheet>""")
      }
      putXml("xl/worksheets/sheet1.xml", sheetXml)
    }
    return out.toByteArray()
  }

  fun writeExportFile(
    context: Context,
    baseFileName: String,
    table: SheetTable,
    format: ExportFormat,
  ): File {
    val outDir = File(context.cacheDir, "tabular_exports").apply { mkdirs() }
    val cutoff = System.currentTimeMillis() - 48L * 60L * 60L * 1000L
    outDir.listFiles()?.forEach { f -> if (f.lastModified() < cutoff) runCatching { f.delete() } }

    val safeBase = baseFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64).ifBlank { "exportacion" }
    val outFile = File(outDir, "$safeBase.${format.extension}")
    val bytes = when (format) {
      ExportFormat.CSV -> encodeCsvBytes(table)
      ExportFormat.XLSX -> encodeXlsxBytes(table)
    }
    FileOutputStream(outFile).use { it.write(bytes) }
    return outFile
  }

  fun shareExportFile(
    context: Context,
    file: File,
    format: ExportFormat,
    title: String,
  ): Boolean {
    if (!file.exists()) return false
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = format.mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, title)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
      context.startActivity(Intent.createChooser(intent, "Exportar $title (${format.label})").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      })
      true
    }.getOrDefault(false)
  }

  private fun escapeCsvCell(value: String): String {
    val neutralized = if (value.isNotEmpty() && value[0] in charArrayOf('=', '+', '-', '@')) "'$value" else value
    return if (neutralized.contains(';') || neutralized.contains('"') || neutralized.contains('\n') || neutralized.contains('\r')) {
      "\"${neutralized.replace("\"", "\"\"")}\""
    } else {
      neutralized
    }
  }

  private fun formatCellForCsv(raw: Any?): String = when (raw) {
    null -> ""
    is Double -> if (!raw.isFinite()) "" else String.format(Locale.US, "%.4f", raw).trimEnd('0').trimEnd('.').replace('.', ',')
    is Float -> if (!raw.isFinite()) "" else String.format(Locale.US, "%.2f", raw).replace('.', ',')
    else -> raw.toString()
  }

  private fun sanitizeSheetName(raw: String): String {
    return raw.replace(Regex("""[\\/*?:\[\]]"""), " ").trim().take(31).ifBlank { "Datos" }
  }

  private fun escapeXml(raw: String): String {
    val cleaned = buildString(raw.length) {
      for (ch in raw) {
        if (ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20) append(ch)
      }
    }
    return cleaned
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")
  }

  internal fun columnIndexToRef(index: Int): String {
    var n = index
    val sb = StringBuilder()
    do {
      sb.append(('A' + (n % 26)))
      n = (n / 26) - 1
    } while (n >= 0)
    return sb.reverse().toString()
  }
}
