package com.pedidos.proveedores.domain.whatsapp

import com.pedidos.proveedores.data.local.BusinessProfile
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.parser.PriceParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object WhatsAppOrderFormatter {

  fun sanitizeMarkdown(raw: String): String {
    return raw
      .replace("*", "")
      .replace("_", " ")
      .replace("~", "")
      .replace("`", "")
      .replace(Regex("\\s+"), " ")
      .trim()
  }

  fun format(
    pedido: Pedido,
    incluirPrecios: Boolean = pedido.incluirPrecios,
    currencySymbol: String = "$",
    businessProfile: BusinessProfile? = null,
  ): String {
    val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-ES"))
    val fechaTexto = dateFormat.format(Date(pedido.creadoEn))

    return buildString {
      val headerTitle = if (pedido.numeroOc.isNotBlank()) {
        "*PEDIDO A PROVEEDOR (${sanitizeMarkdown(pedido.numeroOc)})*"
      } else {
        "*PEDIDO A PROVEEDOR*"
      }
      appendLine(headerTitle)
      if (businessProfile != null && businessProfile.isConfigured) {
        val rifSuffix = if (businessProfile.rif.isNotBlank()) " · ${sanitizeMarkdown(businessProfile.rif)}" else ""
        appendLine("*De:* ${sanitizeMarkdown(businessProfile.nombreNegocio)}$rifSuffix")
      }
      appendLine("*Proveedor:* ${sanitizeMarkdown(pedido.proveedorNombre)}")
      appendLine("*Fecha:* $fechaTexto")
      appendLine()
      appendLine("*Detalle:*")

      pedido.items.forEachIndexed { index, item ->
        val codeSuffix = if (item.codigo.isNotBlank()) " [${sanitizeMarkdown(item.codigo)}]" else ""
        appendLine("${index + 1}. *${sanitizeMarkdown(item.nombre)}*$codeSuffix")
        val qtyStr = PriceParser.formatQuantity(item.cantidad)
        val unitStr = sanitizeMarkdown(item.unidad.ifBlank { "u" })
        val pricePart = if (incluirPrecios && item.precioUnitario != null) {
          val unitPrice = PriceParser.formatCurrency(item.precioUnitario, currencySymbol)
          val subtotal = PriceParser.formatCurrency(item.precioUnitario * item.cantidad, currencySymbol)
          " × $unitPrice = $subtotal"
        } else {
          ""
        }
        appendLine("   Cant.: $qtyStr $unitStr$pricePart")
      }

      appendLine()
      val totalUnits = PriceParser.formatQuantity(pedido.totalCantidad)
      appendLine("*Ítems:* ${pedido.items.size} (Total cant.: $totalUnits)")

      if (incluirPrecios && pedido.totalEstimado != null) {
        appendLine("*Total estimado:* ${PriceParser.formatCurrency(pedido.totalEstimado!!, currencySymbol)}")
      }

      if (pedido.notas.isNotBlank()) {
        appendLine()
        appendLine("*Notas:* ${sanitizeMarkdown(pedido.notas.trim())}")
      }
    }.trimEnd()
  }

  /**
   * Genera un mensaje formal de reclamo por WhatsApp únicamente con los ítems que
   * presentan diferencias de cantidad o variaciones de costo al momento de la entrega.
   */
  fun formatDeliveryDiscrepancyClaim(
    pedido: Pedido,
    currencySymbol: String = pedido.simboloMoneda,
    businessProfile: BusinessProfile? = null,
  ): String {
    val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("es-ES"))
    val fechaEntrega = dateFormat.format(Date(pedido.recibidoEn ?: System.currentTimeMillis()))
    val ocLabel = pedido.numeroOc.ifBlank { "Pedido #${pedido.id}" }
    val discrepantItems = pedido.items.filter { it.tieneDiscrepanciaEntrega }

    return buildString {
      appendLine("*REPORTE DE DIFERENCIAS EN ENTREGA*")
      if (businessProfile != null && businessProfile.isConfigured) {
        appendLine("*De:* ${sanitizeMarkdown(businessProfile.nombreNegocio)}")
      }
      appendLine("*Referencia:* ${sanitizeMarkdown(ocLabel)}")
      appendLine("*Proveedor:* ${sanitizeMarkdown(pedido.proveedorNombre)}")
      appendLine("*Fecha de recepción:* $fechaEntrega")
      appendLine()

      if (discrepantItems.isEmpty()) {
        appendLine("Hola, confirmamos que la entrega llegó completa y conforme a lo solicitado.")
      } else {
        appendLine("Hola, al verificar la mercancía recibida encontramos las siguientes diferencias:")
        appendLine()
        discrepantItems.forEachIndexed { idx, item ->
          val cleanName = sanitizeMarkdown(item.nombre)
          val codePart = if (item.codigo.isNotBlank()) " [${sanitizeMarkdown(item.codigo)}]" else ""
          appendLine("${idx + 1}. *$cleanName*$codePart")
          val pedQty = PriceParser.formatQuantity(item.cantidad)
          val recQty = PriceParser.formatQuantity(item.cantidadRecibida ?: item.cantidad)
          val unitStr = sanitizeMarkdown(item.unidad.ifBlank { "u" })
          val qDiff = item.diferenciaCantidad
          if (qDiff != null && abs(qDiff) > 0.0001) {
            val detail = when {
              (item.cantidadRecibida ?: 0.0) <= 0.0 -> "no llegó (pedido: $pedQty $unitStr)"
              qDiff < 0.0 -> "llegaron $recQty de $pedQty $unitStr (faltan ${PriceParser.formatQuantity(-qDiff)})"
              else -> "llegaron $recQty de $pedQty $unitStr (+${PriceParser.formatQuantity(qDiff)} extra)"
            }
            appendLine("   Cantidad: $detail")
          }
          val cDiff = item.diferenciaCostoUnitario
          if (cDiff != null && abs(cDiff) > 0.009 && item.precioUnitario != null && item.costoFacturado != null) {
            val orig = PriceParser.formatCurrency(item.precioUnitario, currencySymbol)
            val fact = PriceParser.formatCurrency(item.costoFacturado, currencySymbol)
            appendLine("   Costo: acordado $orig vs facturado $fact")
          }
        }
        val pedTotal = pedido.totalEstimado
        val recTotal = pedido.totalRecibido
        if (pedTotal != null && recTotal != null && abs(recTotal - pedTotal) > 0.009) {
          appendLine()
          appendLine("*Total acordado:* ${PriceParser.formatCurrency(pedTotal, currencySymbol)}")
          appendLine("*Total recibido:* ${PriceParser.formatCurrency(recTotal, currencySymbol)}")
          val sign = if (recTotal > pedTotal) "+" else ""
          appendLine("*Diferencia:* $sign${PriceParser.formatCurrency(recTotal - pedTotal, currencySymbol)}")
        }
      }

      if (pedido.notasRecepcion.isNotBlank()) {
        appendLine()
        appendLine("*Observaciones:* ${sanitizeMarkdown(pedido.notasRecepcion)}")
      }
      appendLine()
      append("Agradecemos su confirmación para nota de crédito o ajuste. ¡Gracias!")
    }.trimEnd()
  }

  private val veLocalWithZero = Regex("^0(412|414|416|424|426)\\d{7}$")
  private val veLocalWithoutZero = Regex("^(412|414|416|424|426)\\d{7}$")
  private val veIntlWithTrunkZero = Regex("^580(412|414|416|424|426)(\\d{7})$")

  /**
   * Limpia un número telefónico dejando solo dígitos para la URL wa.me / api.whatsapp.com.
   * Normaliza automáticamente móviles venezolanos locales (0412/0414/0416/0424/0426 -> 58...)
   * y corrige el formato erróneo común "+58 0414..." / "0058414...".
   */
  fun sanitizePhone(rawPhone: String): String {
    var digits = rawPhone.filter { it.isDigit() }
    if (digits.startsWith("00") && digits.length > 10) {
      digits = digits.drop(2)
    }
    return when {
      veIntlWithTrunkZero.matches(digits) -> {
        val m = veIntlWithTrunkZero.matchEntire(digits)!!
        "58${m.groupValues[1]}${m.groupValues[2]}"
      }
      veLocalWithZero.matches(digits) -> "58${digits.drop(1)}"
      veLocalWithoutZero.matches(digits) -> "58$digits"
      else -> digits
    }
  }
}
