package com.pedidos.proveedores.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.model.PedidoPago
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.JetBrainsMonoFamily
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.WhatsAppGreen
import com.pedidos.proveedores.ui.theme.ZeroStockRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PedidoDetalleScreen(
  pedido: Pedido?,
  businessProfileConfigured: Boolean = false,
  currentBcvRateBs: Double = 0.0,
  onBack: () -> Unit,
  onUpdateEstado: (PedidoEstado) -> Unit,
  onUpdatePago: (estadoPago: EstadoPagoPedido, montoPagado: Double, fechaVencimiento: Long?) -> Unit = { _, _, _ -> },
  onAddAbono: (monto: Double, moneda: MonedaCatalogo, tasaBcv: Double?, metodo: String, referencia: String, notas: String, receiptUri: Uri?) -> Unit = { _, _, _, _, _, _, _ -> },
  onDeleteAbono: (Long) -> Unit = {},
  onOpenBusinessProfile: () -> Unit = {},
  onSharePurchaseOrderPdf: (Pedido) -> Unit = {},
  onExportTabular: (pedido: Pedido, isXlsx: Boolean) -> Unit = { _, _ -> },
  onSendDiscrepancyClaim: (Pedido) -> Unit = {},
  onOpenRecepcion: () -> Unit = {},
  onOpenWhatsAppPreview: (Pedido) -> Unit,
  onCopyOrderText: (Pedido) -> Unit,
  onEditDraft: (Pedido) -> Unit,
  onDuplicateOrder: (Pedido) -> Unit,
  onDelete: () -> Unit,
) {
  if (pedido == null) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("Pedido no encontrado")
    }
    return
  }

  var showDeleteConfirm by remember { mutableStateOf(false) }
  var showPartialPaymentDialog by remember { mutableStateOf(false) }
  var showAddAbonoDialog by remember { mutableStateOf(false) }
  var showExportMenu by remember { mutableStateOf(false) }
  val dateStr = remember(pedido.creadoEn) {
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-ES")).format(Date(pedido.creadoEn))
  }
  val dueDateStr = remember(pedido.fechaVencimiento) {
    pedido.fechaVencimiento?.let {
      SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("es-ES")).format(Date(it))
    }
  }
  val ocTitle = pedido.numeroOc.ifBlank { "Pedido #${pedido.id}" }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
        title = {
          Text(
            ocTitle,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
            fontWeight = FontWeight.SemiBold,
          )
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        actions = {
          Box {
            IconButton(onClick = { showExportMenu = true }) {
              Icon(Icons.Rounded.FileDownload, contentDescription = "Exportar CSV o Excel")
            }
            DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
              DropdownMenuItem(
                text = { Text("Exportar Excel (.xlsx)") },
                onClick = { showExportMenu = false; onExportTabular(pedido, true) },
              )
              DropdownMenuItem(
                text = { Text("Exportar CSV") },
                onClick = { showExportMenu = false; onExportTabular(pedido, false) },
              )
            }
          }
          IconButton(onClick = onOpenBusinessProfile) {
            Icon(
              Icons.Rounded.Business,
              contentDescription = "Datos de tu negocio para PDF",
              tint = if (businessProfileConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(onClick = { showDeleteConfirm = true }) {
            Icon(Icons.Rounded.Delete, contentDescription = "Eliminar pedido")
          }
        },
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
    ) {
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = pedido.proveedorNombre,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
              )
              PedidoStatusBadge(estado = pedido.estado)
            }
            Text(
              text = "Creado: $dateStr",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (pedido.proveedorTelefono.isNotBlank()) {
              Text(
                text = "WhatsApp: ${pedido.proveedorTelefono}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Spacer(Modifier.height(4.dp))
            Text("Estado del pedido", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PedidoEstado.entries.forEach { estado ->
                FilterChip(
                  selected = pedido.estado == estado,
                  onClick = { onUpdateEstado(estado) },
                  label = { Text(estado.etiqueta) },
                )
              }
            }

            Spacer(Modifier.height(4.dp))
            Button(
              onClick = { onOpenWhatsAppPreview(pedido) },
              colors = ButtonDefaults.buttonColors(
                containerColor = WhatsAppGreen,
                contentColor = Color.White,
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(if (pedido.estado == PedidoEstado.ENVIADO) "Reenviar por WhatsApp" else "Enviar por WhatsApp")
            }

            FilledTonalButton(
              onClick = { onSharePurchaseOrderPdf(pedido) },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Compartir Orden de Compra (PDF)")
            }

            if (pedido.estado != PedidoEstado.BORRADOR) {
              FilledTonalButton(
                onClick = onOpenRecepcion,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(Icons.AutoMirrored.Rounded.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                  if (pedido.tieneRecepcionRegistrada) "Editar comparación de entrega"
                  else "Verificar entrega (Comparar)"
                )
              }
              if (pedido.cantidadDiscrepanciasEntrega > 0) {
                OutlinedButton(
                  onClick = { onSendDiscrepancyClaim(pedido) },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Icon(Icons.Rounded.ReportProblem, contentDescription = null, tint = LowStockAmber, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Enviar reclamo por WhatsApp (${pedido.cantidadDiscrepanciasEntrega} dif.)")
                }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onCopyOrderText(pedido) },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copiar")
              }
              OutlinedButton(
                onClick = { onDuplicateOrder(pedido) },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.FileCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Repetir")
              }
            }

            if (pedido.estado == PedidoEstado.BORRADOR) {
              OutlinedButton(
                onClick = { onEditDraft(pedido) },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Seguir editando borrador")
              }
            }
          }
        }
      }

      // Tarjeta de Comparativa Pedido vs Entrega (si ya se registró recepción)
      if (pedido.tieneRecepcionRegistrada) {
        item(key = "delivery_comparison_card") {
          val recDateStr = pedido.recibidoEn?.let {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-ES")).format(Date(it))
          }
          val diffTotal = pedido.diferenciaTotalEntrega
          val hasIssues = pedido.cantidadDiscrepanciasEntrega > 0
          val accent = when {
            pedido.itemsConAlzaCostoCount > 0 || (diffTotal != null && diffTotal > 0.009) -> ZeroStockRed
            hasIssues -> LowStockAmber
            else -> HealthyStockGreen
          }
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    Icons.AutoMirrored.Rounded.FactCheck,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(
                    text = "Comparativa de entrega",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                  )
                }
                TextButton(
                  onClick = onOpenRecepcion,
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                  Text("Ajustar", style = MaterialTheme.typography.labelMedium)
                }
              }
              if (recDateStr != null) {
                Text(
                  text = "Verificado: $recDateStr",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column {
                  Text("Pedido", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  Text(
                    text = pedido.totalEstimado?.let { PriceParser.formatCurrency(it, pedido.simboloMoneda) } ?: "${PriceParser.formatQuantity(pedido.totalCantidad)} ítems",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Text("Recibido real", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  Text(
                    text = pedido.totalRecibido?.let { PriceParser.formatCurrency(it, pedido.simboloMoneda) }
                      ?: "${PriceParser.formatQuantity(pedido.totalCantidadRecibida ?: 0.0)} ítems",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                diffTotal?.let { d ->
                  Column(horizontalAlignment = Alignment.End) {
                    Text("Diferencia", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val sign = if (d > 0.009) "+" else ""
                    Text(
                      text = if (kotlin.math.abs(d) <= 0.009) PriceParser.formatCurrency(0.0, pedido.simboloMoneda) else "$sign${PriceParser.formatCurrency(d, pedido.simboloMoneda)}",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = accent,
                    )
                  }
                }
              }
              val issuesLine = if (!hasIssues) {
                "Entrega completa y costos exactos respecto al pedido ✓"
              } else {
                buildList {
                  if (pedido.itemsFaltantesCount > 0) add("${pedido.itemsFaltantesCount} ítem(s) con faltante")
                  if (pedido.itemsConAlzaCostoCount > 0) add("${pedido.itemsConAlzaCostoCount} ítem(s) subieron de costo")
                  val other = pedido.cantidadDiscrepanciasEntrega - pedido.itemsFaltantesCount - pedido.itemsConAlzaCostoCount
                  if (other > 0) add("$other otro(s) ajuste(s)")
                }.joinToString(" · ")
              }
              Text(
                text = issuesLine,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent,
              )
              if (pedido.notasRecepcion.isNotBlank()) {
                Text(
                  text = "Obs.: ${pedido.notasRecepcion}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      // Tarjeta de Control de pago al proveedor
      item(key = "payment_control_card") {
        val isOverdue = pedido.estaVencido()
        val total = pedido.totalEfectivo ?: 0.0
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(
            1.dp,
            if (isOverdue) ZeroStockRed.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
          ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  Icons.Rounded.AccountBalanceWallet,
                  contentDescription = null,
                  tint = if (isOverdue) ZeroStockRed else MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = "Pago al proveedor",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
              }
              PedidoPaymentBadge(pedido = pedido)
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(
                selected = pedido.estadoPago == EstadoPagoPedido.PENDIENTE,
                onClick = {
                  onUpdatePago(EstadoPagoPedido.PENDIENTE, 0.0, pedido.fechaVencimiento)
                },
                label = { Text("Pendiente") },
              )
              FilterChip(
                selected = pedido.estadoPago == EstadoPagoPedido.ABONADO,
                onClick = { showPartialPaymentDialog = true },
                label = { Text("Abonado") },
              )
              FilterChip(
                selected = pedido.estadoPago == EstadoPagoPedido.PAGADO,
                onClick = {
                  onUpdatePago(
                    EstadoPagoPedido.PAGADO,
                    if (total > 0.0) total else pedido.montoPagado,
                    pedido.fechaVencimiento,
                  )
                },
                label = { Text("Pagado") },
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                if (total > 0.0) {
                  Text(
                    text = "Abonado: ${PriceParser.formatCurrency(pedido.montoPagado, pedido.simboloMoneda)} · Resta: ${PriceParser.formatCurrency(pedido.saldoPendiente, pedido.simboloMoneda)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                      pedido.estadoPago == EstadoPagoPedido.PAGADO -> HealthyStockGreen
                      isOverdue -> ZeroStockRed
                      else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.Medium,
                  )
                }
                if (dueDateStr != null) {
                  Text(
                    text = if (isOverdue) "Venció el $dueDateStr" else "Vencimiento: $dueDateStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverdue) ZeroStockRed else LowStockAmber,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
              Row {
                TextButton(
                  onClick = { showAddAbonoDialog = true },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                  Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(2.dp))
                  Text("Abono", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                  onClick = { showPartialPaymentDialog = true },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                  Text("Venc.", style = MaterialTheme.typography.labelMedium)
                }
              }
            }

            if (pedido.pagos.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = "Historial de abonos (${pedido.pagos.size})",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                pedido.pagos.forEach { pago ->
                  val pDate = SimpleDateFormat("dd/MM/yy", Locale.forLanguageTag("es-ES")).format(Date(pago.registradoEn))
                  val pSym = if (pago.moneda == MonedaCatalogo.VES) "Bs. " else "$"
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      val refPart = if (pago.referencia.isNotBlank()) " · Ref. ${pago.referencia}" else ""
                      val compPart = if (!pago.comprobanteRuta.isNullOrBlank()) " · Con foto" else ""
                      Text(
                        text = "${PriceParser.formatCurrency(pago.monto, pSym)} · ${pago.metodo}$refPart$compPart",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                      )
                      val ratePart = if (pago.moneda != pedido.moneda && pago.tasaBcv != null && pago.tasaBcv > 0.0) {
                        " · Tasa ${PriceParser.formatRate(pago.tasaBcv)}"
                      } else ""
                      Text(
                        text = "$pDate$ratePart",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    IconButton(
                      onClick = { onDeleteAbono(pago.id) },
                      modifier = Modifier.size(30.dp),
                    ) {
                      Icon(Icons.Rounded.Delete, contentDescription = "Borrar abono", modifier = Modifier.size(16.dp))
                    }
                  }
                }
              }
            }
          }
        }
      }

      item {
        Text(
          text = "Productos (${pedido.items.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }

      items(pedido.items, key = { it.id }) { item ->
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = item.nombre,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
              )
              val details = buildList {
                if (item.codigo.isNotBlank()) add("Cód: ${item.codigo}")
                add("${PriceParser.formatQuantity(item.cantidad)} ${item.unidad}")
                item.precioUnitario?.let { add("× ${PriceParser.formatCurrency(it, pedido.simboloMoneda)}") }
              }.joinToString(" · ")
              Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (item.cantidadRecibida != null) {
                val recCost = item.costoRealEfectivo
                val recLine = buildString {
                  append("Recibido: ${PriceParser.formatQuantity(item.cantidadRecibida)} ${item.unidad}")
                  recCost?.let { append(" × ${PriceParser.formatCurrency(it, pedido.simboloMoneda)}") }
                  val qDiff = item.diferenciaCantidad
                  if (qDiff != null && kotlin.math.abs(qDiff) > 0.0001) {
                    val sign = if (qDiff > 0) "+" else ""
                    append(" ($sign${PriceParser.formatQuantity(qDiff)})")
                  }
                  val cDiff = item.diferenciaCostoUnitario
                  if (cDiff != null && kotlin.math.abs(cDiff) > 0.009) {
                    val sign = if (cDiff > 0) "+" else ""
                    append(" · Costo $sign${PriceParser.formatCurrency(cDiff, pedido.simboloMoneda)}")
                  }
                }
                val recColor = when {
                  (item.diferenciaCostoUnitario ?: 0.0) > 0.009 || item.cantidadRecibida <= 0.0 -> ZeroStockRed
                  item.tieneDiscrepanciaEntrega -> LowStockAmber
                  else -> HealthyStockGreen
                }
                Text(
                  text = recLine,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = recColor,
                )
              }
            }
            Column(horizontalAlignment = Alignment.End) {
              item.subtotal?.let { sub ->
                Text(
                  text = PriceParser.formatCurrency(sub, pedido.simboloMoneda),
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              item.subtotalRecibido?.let { recSub ->
                if (item.subtotal == null || kotlin.math.abs(recSub - item.subtotal!!) > 0.009) {
                  Text(
                    text = "Real: ${PriceParser.formatCurrency(recSub, pedido.simboloMoneda)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if ((item.diferenciaSubtotal ?: 0.0) > 0.009) ZeroStockRed else LowStockAmber,
                  )
                }
              }
            }
          }
        }
      }

      pedido.totalEfectivo?.let { total ->
        item {
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (pedido.totalRecibido != null) "Total recibido real" else "Total estimado",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text = PriceParser.formatCurrency(total, pedido.simboloMoneda),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }
      }

      if (pedido.notas.isNotBlank()) {
        item {
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Text("Notas", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
              Spacer(Modifier.height(4.dp))
              Text(pedido.notas, style = MaterialTheme.typography.bodyMedium)
            }
          }
        }
      }
    }
  }

  if (showPartialPaymentDialog) {
    PartialPaymentDialog(
      pedido = pedido,
      onDismiss = { showPartialPaymentDialog = false },
      onSave = { estado, monto, venc ->
        showPartialPaymentDialog = false
        onUpdatePago(estado, monto, venc)
      },
    )
  }

  if (showAddAbonoDialog) {
    AddAbonoDialog(
      pedido = pedido,
      defaultBcvRate = currentBcvRateBs,
      onDismiss = { showAddAbonoDialog = false },
      onSave = { monto, moneda, tasa, metodo, ref, notas, uri ->
        showAddAbonoDialog = false
        onAddAbono(monto, moneda, tasa, metodo, ref, notas, uri)
      },
    )
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text("Eliminar pedido") },
      text = { Text("¿Seguro que quieres eliminar $ocTitle?") },
      confirmButton = {
        Button(
          onClick = {
            showDeleteConfirm = false
            onDelete()
          }
        ) {
          Text("Eliminar")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartialPaymentDialog(
  pedido: Pedido,
  onDismiss: () -> Unit,
  onSave: (EstadoPagoPedido, Double, Long?) -> Unit,
) {
  val total = pedido.totalEfectivo ?: 0.0
  val sym = pedido.simboloMoneda
  var montoText by remember {
    mutableStateOf(
      if (pedido.montoPagado > 0.0) PriceParser.formatQuantity(pedido.montoPagado) else ""
    )
  }
  var selectedDueDate by remember { mutableStateOf(pedido.fechaVencimiento) }
  val dayMs = 86_400_000L
  val baseMs = pedido.enviadoEn ?: pedido.creadoEn
  val duePresets = listOf(0 to "Sin fecha", 7 to "+7d", 15 to "+15d", 30 to "+30d")

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Registrar pago / vencimiento") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (total > 0.0) {
          Text(
            text = "${if (pedido.totalRecibido != null) "Total recibido real" else "Total estimado del pedido"}: ${PriceParser.formatCurrency(total, sym)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OutlinedTextField(
          value = montoText,
          onValueChange = { montoText = it },
          label = { Text("Monto abonado / pagado") },
          placeholder = { Text(if (total > 0.0) PriceParser.formatQuantity(total / 2.0) else "0.00") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )
        Text("Fecha de vencimiento", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          duePresets.forEach { (days, label) ->
            val targetMs = if (days == 0) null else baseMs + days * dayMs
            val isSelected = if (days == 0) selectedDueDate == null else selectedDueDate == targetMs
            FilterChip(
              selected = isSelected,
              onClick = { selectedDueDate = targetMs },
              label = { Text(label) },
            )
          }
        }
        selectedDueDate?.let { due ->
          val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("es-ES")).format(Date(due))
          Text(
            text = "Vence el $fmt",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val monto = (PriceParser.parseDecimalInput(montoText) ?: 0.0).coerceAtLeast(0.0)
          val estado = when {
            total > 0.0 && monto >= total - 0.005 -> EstadoPagoPedido.PAGADO
            monto > 0.0 -> EstadoPagoPedido.ABONADO
            else -> EstadoPagoPedido.PENDIENTE
          }
          onSave(estado, monto, selectedDueDate)
        }
      ) {
        Text("Guardar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAbonoDialog(
  pedido: Pedido,
  defaultBcvRate: Double,
  onDismiss: () -> Unit,
  onSave: (Double, MonedaCatalogo, Double?, String, String, String, Uri?) -> Unit,
) {
  var montoText by remember { mutableStateOf("") }
  var moneda by remember { mutableStateOf(pedido.moneda) }
  var tasaText by remember { mutableStateOf(if (defaultBcvRate > 0.0) PriceParser.formatQuantity(defaultBcvRate) else "") }
  var metodo by remember { mutableStateOf("Pago móvil") }
  var referencia by remember { mutableStateOf("") }
  var notas by remember { mutableStateOf("") }
  var receiptUri by remember { mutableStateOf<Uri?>(null) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
    if (uri != null) receiptUri = uri
  }

  val metodos = listOf("Pago móvil", "Transferencia", "Zelle", "Efectivo")

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Registrar abono") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Saldo pendiente: ${PriceParser.formatCurrency(pedido.saldoPendiente, pedido.simboloMoneda)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          MonedaCatalogo.entries.forEach { m ->
            FilterChip(
              selected = moneda == m,
              onClick = { moneda = m },
              label = { Text(m.etiqueta) },
            )
          }
        }
        OutlinedTextField(
          value = montoText,
          onValueChange = { montoText = it },
          label = { Text("Monto (${moneda.simbolo})") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )
        if (moneda != pedido.moneda) {
          OutlinedTextField(
            value = tasaText,
            onValueChange = { tasaText = it },
            label = { Text("Tasa BCV (Bs./USD)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
          )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          metodos.forEach { m ->
            FilterChip(
              selected = metodo == m,
              onClick = { metodo = m },
              label = { Text(m) },
            )
          }
        }
        OutlinedTextField(
          value = referencia,
          onValueChange = { referencia = it },
          label = { Text("N.° referencia (opcional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
          onClick = { picker.launch("image/*") },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (receiptUri != null) "Comprobante adjunto ✓" else "Adjuntar foto de comprobante")
        }
      }
    },
    confirmButton = {
      val parsedMonto = PriceParser.parseDecimalInput(montoText) ?: 0.0
      Button(
        onClick = {
          val parsedRate = PriceParser.parseDecimalInput(tasaText)?.takeIf { it > 0.0 }
          onSave(parsedMonto, moneda, parsedRate, metodo, referencia, notas, receiptUri)
        },
        enabled = parsedMonto > 0.0,
      ) { Text("Guardar abono") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}
