package com.pedidos.proveedores.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.domain.barcode.BarcodeCatalogLookup
import com.pedidos.proveedores.domain.model.InvoiceAuditResult
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.model.RecepcionItemInput
import com.pedidos.proveedores.domain.parser.InvoiceAuditParser
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.components.BarcodeScannerDialog
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.ZeroStockRed
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private data class RecepcionItemDraft(
  val qtyText: String,
  val costText: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecepcionPedidoScreen(
  pedido: Pedido?,
  currencySymbol: String = "$",
  onAuditInvoiceUri: suspend (Uri) -> Result<InvoiceAuditResult> = { Result.failure(IllegalStateException("No disponible")) },
  onSendDiscrepancyClaim: (Pedido) -> Unit = {},
  onBack: () -> Unit,
  onSaveRecepcion: (
    items: List<RecepcionItemInput>,
    notasRecepcion: String,
    actualizarCatalogoCostos: Boolean,
  ) -> Unit,
) {
  if (pedido == null) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("Pedido no encontrado")
    }
    return
  }

  val drafts = remember(pedido.id) {
    mutableStateMapOf<Long, RecepcionItemDraft>().apply {
      pedido.items.forEach { item ->
        val initQty = item.cantidadRecibida ?: item.cantidad
        val initCost = item.costoFacturado ?: item.precioUnitario
        put(
          item.id,
          RecepcionItemDraft(
            qtyText = PriceParser.formatQuantity(initQty),
            costText = initCost?.let { PriceParser.formatQuantity(it) }.orEmpty(),
          ),
        )
      }
    }
  }
  var notasRecepcion by remember(pedido.id) { mutableStateOf(pedido.notasRecepcion) }
  var updateCatalogCosts by remember(pedido.id) { mutableStateOf(true) }
  var showBarcodeScanner by remember { mutableStateOf(false) }
  var auditingInvoice by remember { mutableStateOf(false) }
  var auditMessage by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()

  val invoicePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      auditingInvoice = true
      auditMessage = "Leyendo factura/nota de entrega..."
      scope.launch {
        val res = onAuditInvoiceUri(uri)
        auditingInvoice = false
        res.onSuccess { audit ->
          val matched = InvoiceAuditParser.matchToOrderItems(pedido.items, audit)
          matched.forEach { (itemId, rec) ->
            drafts[itemId] = RecepcionItemDraft(
              qtyText = PriceParser.formatQuantity(rec.cantidadRecibida),
              costText = rec.costoFacturado?.let { PriceParser.formatQuantity(it) }.orEmpty(),
            )
          }
          auditMessage = buildString {
            append("${audit.fuente}: ${matched.size} de ${pedido.items.size} ítems conciliados")
            if (audit.numeroFactura.isNotBlank()) append(" · Fact. ${audit.numeroFactura}")
            audit.advertencia?.let { append(" ($it)") }
          }
          if (audit.numeroFactura.isNotBlank() && !notasRecepcion.contains(audit.numeroFactura)) {
            notasRecepcion = listOf(notasRecepcion.trim(), "Factura ${audit.numeroFactura}")
              .filter { it.isNotBlank() }.joinToString(" · ")
          }
        }.onFailure { err ->
          auditMessage = "No se pudo leer la factura: ${err.localizedMessage ?: "error"}"
        }
      }
    }
  }

  fun parsedQty(item: PedidoItem): Double {
    val raw = drafts[item.id]?.qtyText.orEmpty().trim()
    if (raw.isEmpty()) return 0.0
    return (PriceParser.parseDecimalInput(raw) ?: 0.0).coerceAtLeast(0.0)
  }

  fun parsedCost(item: PedidoItem): Double? {
    val raw = drafts[item.id]?.costText.orEmpty().trim()
    if (raw.isEmpty()) return null
    return PriceParser.parseDecimalInput(raw)?.takeIf { it >= 0.0 }
  }

  // Totales y comparativa en vivo
  val totalPedidoUsd = pedido.items.sumOf { (it.precioUnitario ?: 0.0) * it.cantidad }
  val hasAnyOrderedPrice = pedido.items.any { it.precioUnitario != null }

  var totalEntregado = 0.0
  var hasAnyDeliveredPrice = false
  var totalUnidadesPedidas = 0.0
  var totalUnidadesRecibidas = 0.0
  var faltantesCount = 0
  var sobrantesCount = 0
  var costChangedCount = 0
  var costIncreasedCount = 0

  for (item in pedido.items) {
    val recQty = parsedQty(item)
    val recCost = parsedCost(item)
    val effCost = recCost ?: item.precioUnitario
    totalUnidadesPedidas += item.cantidad
    totalUnidadesRecibidas += recQty
    if (effCost != null) {
      hasAnyDeliveredPrice = true
      totalEntregado += effCost * recQty
    }
    val qDiff = recQty - item.cantidad
    if (qDiff < -0.0001) faltantesCount++
    else if (qDiff > 0.0001) sobrantesCount++

    if (recCost != null && item.precioUnitario != null) {
      val cDiff = recCost - item.precioUnitario
      if (abs(cDiff) > 0.009) {
        costChangedCount++
        if (cDiff > 0.009) costIncreasedCount++
      }
    } else if (recCost != null && item.precioUnitario == null && recCost > 0.0) {
      costChangedCount++
    }
  }

  val totalDiff = if (hasAnyOrderedPrice && hasAnyDeliveredPrice) totalEntregado - totalPedidoUsd else null
  val ocTitle = pedido.numeroOc.ifBlank { "Pedido #${pedido.id}" }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
        title = {
          Column {
            Text(
              text = "Verificar entrega",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "$ocTitle · ${pedido.proveedorNombre}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        actions = {
          IconButton(onClick = { showBarcodeScanner = true }) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Puntear código de barras EAN")
          }
          TextButton(
            onClick = {
              pedido.items.forEach { item ->
                drafts[item.id] = RecepcionItemDraft(
                  qtyText = PriceParser.formatQuantity(item.cantidad),
                  costText = item.precioUnitario?.let { PriceParser.formatQuantity(it) }.orEmpty(),
                )
              }
            },
          ) {
            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Todo igual", style = MaterialTheme.typography.labelMedium)
          }
        },
      )
    },
    bottomBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text = "Pedido: ${if (hasAnyOrderedPrice) PriceParser.formatCurrency(totalPedidoUsd, currencySymbol) else "—"} (${PriceParser.formatQuantity(totalUnidadesPedidas)})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "Entregado: ${if (hasAnyDeliveredPrice) PriceParser.formatCurrency(totalEntregado, currencySymbol) else "—"} (${PriceParser.formatQuantity(totalUnidadesRecibidas)})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
              )
            }
            totalDiff?.let { diff ->
              val diffColor = when {
                diff > 0.009 -> ZeroStockRed
                diff < -0.009 -> LowStockAmber
                else -> HealthyStockGreen
              }
              val sign = if (diff > 0.009) "+" else ""
              Surface(
                color = diffColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(8.dp),
              ) {
                Text(
                  text = if (abs(diff) <= 0.009) "Cuadra exacto" else "Dif: $sign${PriceParser.formatCurrency(diff, currencySymbol)}",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = diffColor,
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                )
              }
            }
          }

          Button(
            onClick = {
              val payload = pedido.items.map { item ->
                RecepcionItemInput(
                  pedidoItemId = item.id,
                  productoId = item.productoId,
                  cantidadRecibida = parsedQty(item),
                  costoFacturado = parsedCost(item),
                )
              }
              onSaveRecepcion(payload, notasRecepcion.trim(), updateCatalogCosts)
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Guardar recepción y marcar Recibido")
          }
        }
      }
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
    ) {
      // Barra rápida de Auditoría de factura (IA/OCR) + Reclamo WA
      item(key = "recepcion_smart_actions") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilledTonalButton(
              onClick = { invoicePicker.launch(arrayOf("image/*", "application/pdf")) },
              enabled = !auditingInvoice,
              modifier = Modifier.weight(1f),
            ) {
              if (auditingInvoice) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(17.dp))
              }
              Spacer(Modifier.width(6.dp))
              Text(if (auditingInvoice) "Leyendo..." else "Escanear factura")
            }
            if (faltantesCount > 0 || sobrantesCount > 0 || costIncreasedCount > 0) {
              FilledTonalButton(
                onClick = {
                  val draftPedido = pedido.copy(
                    recibidoEn = System.currentTimeMillis(),
                    notasRecepcion = notasRecepcion.trim(),
                    items = pedido.items.map { item ->
                      item.copy(
                        cantidadRecibida = parsedQty(item),
                        costoFacturado = parsedCost(item),
                      )
                    },
                  )
                  onSendDiscrepancyClaim(draftPedido)
                },
              ) {
                Icon(Icons.Rounded.ReportProblem, contentDescription = null, tint = LowStockAmber, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reclamo WA")
              }
            }
          }
          if (!auditMessage.isNullOrBlank()) {
            Text(
              text = auditMessage.orEmpty(),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      // Tarjeta de resumen de discrepancias en vivo
      item(key = "recepcion_summary") {
        val hasIssues = faltantesCount > 0 || sobrantesCount > 0 || costIncreasedCount > 0
        val accent = if (hasIssues) LowStockAmber else HealthyStockGreen
        Surface(
          color = accent.copy(alpha = 0.10f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = if (hasIssues) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = accent,
              modifier = Modifier.size(18.dp),
            )
            val summaryText = if (!hasIssues && costChangedCount == 0) {
              "Todos los productos coinciden con lo pedido (${pedido.items.size} ítems)."
            } else {
              buildList {
                if (faltantesCount > 0) add("$faltantesCount con faltante")
                if (sobrantesCount > 0) add("$sobrantesCount con sobrante")
                if (costIncreasedCount > 0) add("$costIncreasedCount subió de costo")
                val lowered = (costChangedCount - costIncreasedCount).coerceAtLeast(0)
                if (lowered > 0) add("$lowered con ajuste de costo")
              }.joinToString(" · ")
            }
            Text(
              text = summaryText,
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
              color = accent,
            )
          }
        }
      }

      items(pedido.items, key = { it.id }) { item ->
        val draft = drafts[item.id] ?: RecepcionItemDraft(
          qtyText = PriceParser.formatQuantity(item.cantidad),
          costText = item.precioUnitario?.let { PriceParser.formatQuantity(it) }.orEmpty(),
        )
        val recQty = parsedQty(item)
        val recCost = parsedCost(item)
        RecepcionItemCard(
          item = item,
          draft = draft,
          recQty = recQty,
          recCost = recCost,
          currencySymbol = currencySymbol,
          onDraftChange = { drafts[item.id] = it },
        )
      }

      item(key = "recepcion_footer_options") {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = notasRecepcion,
              onValueChange = { notasRecepcion = it },
              label = { Text("Observaciones de entrega / reclamo (opcional)") },
              placeholder = { Text("Ej. Faltaron 2 bultos, nota de crédito pendiente...") },
              maxLines = 3,
              keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
              modifier = Modifier.fillMaxWidth(),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = updateCatalogCosts,
                onCheckedChange = { updateCatalogCosts = it },
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (costChangedCount > 0) {
                    "Actualizar $costChangedCount costo(s) modificados en el catálogo"
                  } else {
                    "Actualizar catálogo si algún costo cambió en factura"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "Registra el costo real en tu proveedor y en el historial de precios.",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showBarcodeScanner) {
    BarcodeScannerDialog(
      title = "Puntear mercancía (EAN)",
      subtitle = "Escanea cada producto recibido para sumar +1",
      onBarcodeDetected = { code ->
        showBarcodeScanner = false
        val item = BarcodeCatalogLookup.matchOrderItem(code, pedido.items)
        if (item != null) {
          val next = parsedQty(item) + 1.0
          val curDraft = drafts[item.id] ?: RecepcionItemDraft(
            qtyText = PriceParser.formatQuantity(item.cantidad),
            costText = item.precioUnitario?.let { PriceParser.formatQuantity(it) }.orEmpty(),
          )
          drafts[item.id] = curDraft.copy(qtyText = PriceParser.formatQuantity(next))
          auditMessage = "Punteado +1: ${item.nombre} (total: ${PriceParser.formatQuantity(next)})"
        } else {
          auditMessage = "Código $code no pertenece a este pedido."
        }
      },
      onDismiss = { showBarcodeScanner = false },
    )
  }
}

@Composable
private fun RecepcionItemCard(
  item: PedidoItem,
  draft: RecepcionItemDraft,
  recQty: Double,
  recCost: Double?,
  currencySymbol: String,
  onDraftChange: (RecepcionItemDraft) -> Unit,
) {
  val qtyDiff = recQty - item.cantidad
  val costDiff = if (recCost != null && item.precioUnitario != null) recCost - item.precioUnitario else null
  val hasQtyIssue = abs(qtyDiff) > 0.0001
  val hasCostIncrease = costDiff != null && costDiff > 0.009
  val hasCostDecrease = costDiff != null && costDiff < -0.009

  val borderColor = when {
    recQty <= 0.0 || hasCostIncrease -> ZeroStockRed.copy(alpha = 0.45f)
    hasQtyIssue -> LowStockAmber.copy(alpha = 0.50f)
    else -> MaterialTheme.colorScheme.outlineVariant
  }

  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, borderColor),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.nombre,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          val orderedLine = buildString {
            append("Pedido: ${PriceParser.formatQuantity(item.cantidad)} ${item.unidad}")
            item.precioUnitario?.let {
              append(" × ${PriceParser.formatCurrency(it, currencySymbol)}")
            } ?: append(" · Sin costo en pedido")
          }
          Text(
            text = orderedLine,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.width(6.dp))
        val (statusText, statusColor) = when {
          recQty <= 0.0 -> "No llegó" to ZeroStockRed
          qtyDiff < -0.0001 -> "Faltan ${PriceParser.formatQuantity(-qtyDiff)}" to LowStockAmber
          qtyDiff > 0.0001 -> "+${PriceParser.formatQuantity(qtyDiff)} extra" to LowStockAmber
          hasCostIncrease -> "Subió costo" to ZeroStockRed
          hasCostDecrease -> "Bajó costo" to HealthyStockGreen
          else -> "Exacto ✓" to HealthyStockGreen
        }
        Surface(
          color = statusColor.copy(alpha = 0.14f),
          shape = RoundedCornerShape(6.dp),
        ) {
          Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = statusColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
          )
        }
      }

      // Controles de cantidad recibida y costo facturado
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Cantidad recibida con - / input / +
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.weight(1.05f),
        ) {
          FilledTonalIconButton(
            onClick = {
              val next = (recQty - 1.0).coerceAtLeast(0.0)
              onDraftChange(draft.copy(qtyText = PriceParser.formatQuantity(next)))
            },
            modifier = Modifier.size(34.dp),
          ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Restar", modifier = Modifier.size(16.dp))
          }
          OutlinedTextField(
            value = draft.qtyText,
            onValueChange = { onDraftChange(draft.copy(qtyText = it)) },
            label = { Text("Recibido") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
          FilledTonalIconButton(
            onClick = {
              val next = recQty + 1.0
              onDraftChange(draft.copy(qtyText = PriceParser.formatQuantity(next)))
            },
            modifier = Modifier.size(34.dp),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = "Sumar", modifier = Modifier.size(16.dp))
          }
        }

        // Costo real facturado
        OutlinedTextField(
          value = draft.costText,
          onValueChange = { onDraftChange(draft.copy(costText = it)) },
          label = { Text("Costo real ($currencySymbol)") },
          placeholder = { Text(item.precioUnitario?.let { PriceParser.formatQuantity(it) } ?: "0.00") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.weight(0.95f),
        )
      }

      // Comparativa de variación de costo y subtotales si aplica
      val effectiveCost = recCost ?: item.precioUnitario
      val recSub = effectiveCost?.let { it * recQty }
      val origSub = item.subtotal
      if (costDiff != null && abs(costDiff) > 0.009 || (recSub != null && origSub != null && abs(recSub - origSub) > 0.009)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (costDiff != null && abs(costDiff) > 0.009 && item.precioUnitario != null && item.precioUnitario > 0.0) {
            val pct = (costDiff / item.precioUnitario) * 100.0
            val sign = if (costDiff > 0.0) "+" else ""
            val cColor: Color = if (costDiff > 0.0) ZeroStockRed else HealthyStockGreen
            Text(
              text = "Costo: $sign${PriceParser.formatCurrency(costDiff, currencySymbol)} (${String.format(Locale.US, "%+.1f%%", pct)})",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = cColor,
            )
          } else {
            Spacer(Modifier.width(1.dp))
          }
          if (recSub != null && origSub != null) {
            Text(
              text = "Subt.: ${PriceParser.formatCurrency(origSub, currencySymbol)} → ${PriceParser.formatCurrency(recSub, currencySymbol)}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
