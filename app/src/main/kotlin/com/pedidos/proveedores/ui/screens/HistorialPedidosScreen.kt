package com.pedidos.proveedores.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.components.IndustrialSurfaceGroup
import com.pedidos.proveedores.ui.components.StatusDotLabel
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.JetBrainsMonoFamily
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.StatusDraftColor
import com.pedidos.proveedores.ui.theme.StatusReceivedColor
import com.pedidos.proveedores.ui.theme.StatusSentColor
import com.pedidos.proveedores.ui.theme.ZeroStockRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistorialFilter(val label: String) {
  TODOS("Todos"),
  ACTIVOS("Activos"),
  POR_PAGAR("Por pagar"),
  VENCIDOS("Vencidos"),
  RECIBIDOS("Recibidos"),
}

@Composable
fun HistorialPedidosScreen(
  pedidos: List<Pedido>,
  openPendingPaymentsTrigger: Int = 0,
  onOpenBusinessProfile: () -> Unit = {},
  onExportPayables: (isXlsx: Boolean) -> Unit = {},
  onOpenPedido: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedFilter by remember { mutableStateOf(HistorialFilter.TODOS) }
  var showExportMenu by remember { mutableStateOf(false) }

  LaunchedEffect(openPendingPaymentsTrigger) {
    if (openPendingPaymentsTrigger > 0) {
      selectedFilter = HistorialFilter.POR_PAGAR
    }
  }

  val nowMs = remember(pedidos) { System.currentTimeMillis() }
  val activosList = remember(pedidos) { pedidos.filter { it.estado != PedidoEstado.RECIBIDO } }
  val porPagarList = remember(pedidos) {
    pedidos.filter { it.estado != PedidoEstado.BORRADOR && it.estadoPago != EstadoPagoPedido.PAGADO }
  }
  val vencidosList = remember(pedidos, nowMs) { pedidos.filter { it.estaVencido(nowMs) } }
  val recibidosList = remember(pedidos) { pedidos.filter { it.estado == PedidoEstado.RECIBIDO } }
  val totalPorPagar = remember(porPagarList) { porPagarList.sumOf { it.saldoPendiente } }

  val filtered = remember(pedidos, selectedFilter, nowMs) {
    when (selectedFilter) {
      HistorialFilter.TODOS -> pedidos
      HistorialFilter.ACTIVOS -> activosList
      HistorialFilter.POR_PAGAR -> porPagarList
      HistorialFilter.VENCIDOS -> vencidosList
      HistorialFilter.RECIBIDOS -> recibidosList
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .padding(horizontal = 16.dp),
  ) {
    // Cabecera limpia
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 12.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Pedidos",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.SemiBold,
        )
        val sub = if (totalPorPagar > 0.0) {
          "${pedidos.size} órdenes · Saldo ${PriceParser.formatCurrency(totalPorPagar)}"
        } else {
          "${pedidos.size} órdenes registradas"
        }
        Text(
          text = sub,
          style = MaterialTheme.typography.bodySmall,
          color = if (vencidosList.isNotEmpty()) ZeroStockRed else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (pedidos.isNotEmpty()) {
          Box {
            Surface(
              onClick = { showExportMenu = true },
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                Text("Exportar", style = MaterialTheme.typography.labelMedium)
              }
            }
            DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
              DropdownMenuItem(
                text = { Text("Cuentas por Pagar (Excel .xlsx)") },
                onClick = { showExportMenu = false; onExportPayables(true) },
              )
              DropdownMenuItem(
                text = { Text("Cuentas por Pagar (CSV)") },
                onClick = { showExportMenu = false; onExportPayables(false) },
              )
            }
          }
        }
        IconButton(onClick = onOpenBusinessProfile, modifier = Modifier.size(34.dp)) {
          Icon(
            Icons.Rounded.Business,
            contentDescription = "Datos de negocio",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    // Pestañas de filtro compactas subrayadas (sin chips gordos)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      items(HistorialFilter.entries) { filter ->
        val count = when (filter) {
          HistorialFilter.TODOS -> pedidos.size
          HistorialFilter.ACTIVOS -> activosList.size
          HistorialFilter.POR_PAGAR -> porPagarList.size
          HistorialFilter.VENCIDOS -> vencidosList.size
          HistorialFilter.RECIBIDOS -> recibidosList.size
        }
        if (filter == HistorialFilter.VENCIDOS && count == 0 && selectedFilter != HistorialFilter.VENCIDOS) {
          return@items
        }
        val active = selectedFilter == filter
        Column(
          modifier = Modifier
            .clickable { selectedFilter = filter }
            .padding(vertical = 4.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "${filter.label} ($count)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Box(
            modifier = Modifier
              .padding(top = 6.dp)
              .height(2.dp)
              .fillMaxWidth()
              .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent),
          )
        }
      }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(bottom = 12.dp))

    if (filtered.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            Icons.AutoMirrored.Rounded.ReceiptLong,
            contentDescription = null,
            modifier = Modifier.size(36.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = if (pedidos.isEmpty()) "Todavía no realizaste pedidos"
            else "No hay órdenes en ${selectedFilter.label}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
          IndustrialSurfaceGroup {
            filtered.forEachIndexed { idx, pedido ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              PedidoLedgerRow(
                pedido = pedido,
                nowMs = nowMs,
                onClick = { onOpenPedido(pedido.id) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PedidoLedgerRow(
  pedido: Pedido,
  nowMs: Long,
  onClick: () -> Unit,
) {
  val dateStr = remember(pedido.creadoEn) {
    SimpleDateFormat("dd MMM", Locale.forLanguageTag("es-ES")).format(Date(pedido.creadoEn))
  }
  val isOverdue = pedido.estaVencido(nowMs)
  val dotColor = when {
    isOverdue -> ZeroStockRed
    pedido.estadoPago == EstadoPagoPedido.PAGADO -> HealthyStockGreen
    pedido.estado == PedidoEstado.ENVIADO -> MaterialTheme.colorScheme.primary
    pedido.estadoPago == EstadoPagoPedido.ABONADO -> LowStockAmber
    else -> StatusDraftColor
  }
  val statusText = buildList {
    add(pedido.estado.etiqueta)
    if (pedido.estado != PedidoEstado.BORRADOR) {
      add(
        when {
          isOverdue -> "Vencido"
          else -> pedido.estadoPago.etiqueta
        }
      )
    }
    if (pedido.tieneRecepcionRegistrada && pedido.cantidadDiscrepanciasEntrega > 0) {
      add("${pedido.cantidadDiscrepanciasEntrega} dif.")
    }
  }.joinToString(" · ")

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 13.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = pedido.numeroOc.ifBlank { "OC-${pedido.id}" },
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "· $dateStr",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = pedido.proveedorNombre,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      StatusDotLabel(
        text = statusText,
        dotColor = dotColor,
        textColor = if (isOverdue) ZeroStockRed else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
      val sym = pedido.simboloMoneda
      pedido.totalEfectivo?.let { total ->
        Text(
          text = PriceParser.formatCurrency(total, sym),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
      }
      if (pedido.estado != PedidoEstado.BORRADOR && pedido.estadoPago == EstadoPagoPedido.ABONADO && pedido.saldoPendiente > 0.0) {
        Text(
          text = "Resta ${PriceParser.formatCurrency(pedido.saldoPendiente, sym)}",
          style = MaterialTheme.typography.labelSmall,
          color = if (isOverdue) ZeroStockRed else LowStockAmber,
        )
      } else {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(15.dp),
        )
      }
    }
  }
}

@Composable
fun PedidoPaymentBadge(
  pedido: Pedido,
  nowMs: Long = System.currentTimeMillis(),
) {
  val overdue = pedido.estaVencido(nowMs)
  val (label, color) = when {
    pedido.estadoPago == EstadoPagoPedido.PAGADO -> "Pagado" to HealthyStockGreen
    overdue -> "Vencido" to ZeroStockRed
    pedido.estadoPago == EstadoPagoPedido.ABONADO -> "Abonado" to LowStockAmber
    else -> "Por pagar" to LowStockAmber
  }
  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(6.dp),
  ) {
    StatusDotLabel(
      text = label,
      dotColor = color,
      textColor = if (overdue) ZeroStockRed else MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
    )
  }
}

@Composable
fun PedidoStatusBadge(estado: PedidoEstado) {
  val color = when (estado) {
    PedidoEstado.BORRADOR -> StatusDraftColor
    PedidoEstado.ENVIADO -> StatusSentColor
    PedidoEstado.RECIBIDO -> StatusReceivedColor
  }
  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = RoundedCornerShape(6.dp),
  ) {
    StatusDotLabel(
      text = estado.etiqueta,
      dotColor = color,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
    )
  }
}
