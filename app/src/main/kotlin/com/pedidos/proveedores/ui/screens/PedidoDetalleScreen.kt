package com.pedidos.proveedores.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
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
  onBack: () -> Unit,
  onUpdateEstado: (PedidoEstado) -> Unit,
  onUpdatePago: (estadoPago: EstadoPagoPedido, montoPagado: Double, fechaVencimiento: Long?) -> Unit = { _, _, _ -> },
  onOpenBusinessProfile: () -> Unit = {},
  onSharePurchaseOrderPdf: (Pedido) -> Unit = {},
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
        title = { Text(ocTitle) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        actions = {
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
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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

      // Tarjeta de Control de pago al proveedor
      item(key = "payment_control_card") {
        val isOverdue = pedido.estaVencido()
        val total = pedido.totalEstimado ?: 0.0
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
                    text = "Abonado: ${PriceParser.formatCurrency(pedido.montoPagado)} · Resta: ${PriceParser.formatCurrency(pedido.saldoPendiente)}",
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
              TextButton(
                onClick = { showPartialPaymentDialog = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
              ) {
                Text("Editar pago", style = MaterialTheme.typography.labelMedium)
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
                item.precioUnitario?.let { add("× ${PriceParser.formatCurrency(it)}") }
              }.joinToString(" · ")
              Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            item.subtotal?.let { sub ->
              Text(
                text = PriceParser.formatCurrency(sub),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      pedido.totalEstimado?.let { total ->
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
                text = "Total estimado",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text = PriceParser.formatCurrency(total),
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
  val total = pedido.totalEstimado ?: 0.0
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
            text = "Total estimado del pedido: ${PriceParser.formatCurrency(total)}",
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
          val monto = (PriceParser.parse(montoText) ?: 0.0).coerceAtLeast(0.0)
          val estado = when {
            total > 0.0 && monto >= total -> EstadoPagoPedido.PAGADO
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
