package com.pedidos.proveedores.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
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
  POR_PAGAR("Por pagar"),
  VENCIDOS("Vencidos"),
  BORRADOR("Borrador"),
  ENVIADO("Enviado"),
  RECIBIDO("Recibido"),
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
  val porPagarList = remember(pedidos) {
    pedidos.filter { it.estado != PedidoEstado.BORRADOR && it.estadoPago != EstadoPagoPedido.PAGADO }
  }
  val vencidosList = remember(pedidos, nowMs) {
    pedidos.filter { it.estaVencido(nowMs) }
  }
  val totalPorPagar = remember(porPagarList) {
    porPagarList.sumOf { it.saldoPendiente }
  }

  val filtered = remember(pedidos, selectedFilter, nowMs) {
    when (selectedFilter) {
      HistorialFilter.TODOS -> pedidos
      HistorialFilter.POR_PAGAR -> pedidos.filter {
        it.estado != PedidoEstado.BORRADOR && it.estadoPago != EstadoPagoPedido.PAGADO
      }
      HistorialFilter.VENCIDOS -> pedidos.filter { it.estaVencido(nowMs) }
      HistorialFilter.BORRADOR -> pedidos.filter { it.estado == PedidoEstado.BORRADOR }
      HistorialFilter.ENVIADO -> pedidos.filter { it.estado == PedidoEstado.ENVIADO }
      HistorialFilter.RECIBIDO -> pedidos.filter { it.estado == PedidoEstado.RECIBIDO }
    }
  }

  val totalAcumulado = remember(filtered) {
    val conCosto = filtered.mapNotNull { it.totalEstimado }
    if (conCosto.isEmpty()) null else conCosto.sum()
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .statusBarsPadding()
      .padding(horizontal = 16.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 10.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Pedidos",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
        )
        val totalBultos = filtered.sumOf { it.totalCantidad }
        Text(
          text = if (filtered.isEmpty()) "Sin pedidos en este filtro"
          else "${filtered.size} pedido(s) · ${PriceParser.formatQuantity(totalBultos)} ítems",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (pedidos.isNotEmpty()) {
          Box {
            IconButton(onClick = { showExportMenu = true }, modifier = Modifier.size(36.dp)) {
              Icon(
                Icons.Rounded.FileDownload,
                contentDescription = "Exportar cuentas por pagar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
            DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
              DropdownMenuItem(
                text = { Text("Exportar Cuentas por Pagar (Excel .xlsx)") },
                onClick = { showExportMenu = false; onExportPayables(true) },
              )
              DropdownMenuItem(
                text = { Text("Exportar Cuentas por Pagar (CSV)") },
                onClick = { showExportMenu = false; onExportPayables(false) },
              )
            }
          }
        }
        IconButton(onClick = onOpenBusinessProfile, modifier = Modifier.size(36.dp)) {
          Icon(
            Icons.Rounded.Business,
            contentDescription = "Datos de tu negocio para OC PDF",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
        val showPayableAmount = (selectedFilter == HistorialFilter.POR_PAGAR || selectedFilter == HistorialFilter.VENCIDOS) && totalPorPagar > 0.0
        val badgeValue = if (showPayableAmount) {
          filtered.sumOf { it.saldoPendiente }
        } else {
          totalAcumulado
        }
        if (badgeValue != null) {
          val isAlert = selectedFilter == HistorialFilter.VENCIDOS || (selectedFilter == HistorialFilter.POR_PAGAR && vencidosList.isNotEmpty())
          Surface(
            color = if (isAlert) ZeroStockRed.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(10.dp),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              horizontalAlignment = Alignment.End,
            ) {
              Text(
                text = if (showPayableAmount) "Saldo por pagar" else "Total est.",
                style = MaterialTheme.typography.labelSmall,
                color = if (isAlert) ZeroStockRed else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
              )
              Text(
                text = PriceParser.formatCurrency(badgeValue),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (isAlert) ZeroStockRed else MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }
      }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(HistorialFilter.entries) { filter ->
        val count = when (filter) {
          HistorialFilter.TODOS -> pedidos.size
          HistorialFilter.POR_PAGAR -> porPagarList.size
          HistorialFilter.VENCIDOS -> vencidosList.size
          HistorialFilter.BORRADOR -> pedidos.count { it.estado == PedidoEstado.BORRADOR }
          HistorialFilter.ENVIADO -> pedidos.count { it.estado == PedidoEstado.ENVIADO }
          HistorialFilter.RECIBIDO -> pedidos.count { it.estado == PedidoEstado.RECIBIDO }
        }
        if (filter == HistorialFilter.VENCIDOS && count == 0 && selectedFilter != HistorialFilter.VENCIDOS) {
          return@items
        }
        FilterChip(
          selected = selectedFilter == filter,
          onClick = { selectedFilter = if (selectedFilter == filter && filter != HistorialFilter.TODOS) HistorialFilter.TODOS else filter },
          shape = CircleShape,
          label = { Text("${filter.label} ($count)") },
        )
      }
    }

    Spacer(Modifier.height(6.dp))

    if (filtered.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            Icons.AutoMirrored.Rounded.ReceiptLong,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = if (pedidos.isEmpty()) "Todavía no realizaste pedidos"
            else "No hay pedidos en filtro ${selectedFilter.label}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 112.dp),
      ) {
        items(filtered, key = { it.id }) { pedido ->
          PedidoHistoryCard(
            pedido = pedido,
            nowMs = nowMs,
            onClick = { onOpenPedido(pedido.id) },
          )
        }
      }
    }
  }
}

@Composable
private fun PedidoHistoryCard(
  pedido: Pedido,
  nowMs: Long,
  onClick: () -> Unit,
) {
  val dateStr = remember(pedido.creadoEn) {
    SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.forLanguageTag("es-ES")).format(Date(pedido.creadoEn))
  }
  val dueDateStr = remember(pedido.fechaVencimiento) {
    pedido.fechaVencimiento?.let {
      SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("es-ES")).format(Date(it))
    }
  }
  val isOverdue = pedido.estaVencido(nowMs)

  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      1.dp,
      if (isOverdue) ZeroStockRed.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick),
  ) {
    Column(
      modifier = Modifier.padding(15.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = pedido.proveedorNombre,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
          if (pedido.estado != PedidoEstado.BORRADOR) {
            PedidoPaymentBadge(pedido = pedido, nowMs = nowMs)
          }
          PedidoStatusBadge(estado = pedido.estado)
        }
      }
      val metaLine = buildList {
        if (pedido.numeroOc.isNotBlank()) add(pedido.numeroOc)
        add(dateStr)
        if (dueDateStr != null && pedido.estadoPago != EstadoPagoPedido.PAGADO) {
          add(if (isOverdue) "Venció $dueDateStr" else "Vence $dueDateStr")
        }
      }.joinToString(" · ")
      Text(
        text = metaLine,
        style = MaterialTheme.typography.bodySmall,
        color = if (isOverdue) ZeroStockRed else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${pedido.items.size} producto(s) · Cant.: ${PriceParser.formatQuantity(pedido.totalCantidad)}",
          style = MaterialTheme.typography.bodyMedium,
        )
        Column(horizontalAlignment = Alignment.End) {
          val sym = pedido.simboloMoneda
          pedido.totalEfectivo?.let { total ->
            Text(
              text = PriceParser.formatCurrency(total, sym),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          if (pedido.tieneRecepcionRegistrada && pedido.cantidadDiscrepanciasEntrega > 0) {
            val realStr = pedido.totalRecibido?.let { " · Real ${PriceParser.formatCurrency(it, sym)}" }.orEmpty()
            Text(
              text = "${pedido.cantidadDiscrepanciasEntrega} dif. entrega$realStr",
              style = MaterialTheme.typography.labelSmall,
              color = if (pedido.itemsConAlzaCostoCount > 0) ZeroStockRed else LowStockAmber,
              fontWeight = FontWeight.SemiBold,
            )
          }
          if (pedido.estado != PedidoEstado.BORRADOR && pedido.estadoPago == EstadoPagoPedido.ABONADO && pedido.saldoPendiente > 0.0) {
            Text(
              text = "Resta ${PriceParser.formatCurrency(pedido.saldoPendiente, sym)}",
              style = MaterialTheme.typography.labelSmall,
              color = if (isOverdue) ZeroStockRed else LowStockAmber,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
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
    color = color.copy(alpha = 0.14f),
    shape = RoundedCornerShape(8.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = color,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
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
    color = color.copy(alpha = 0.14f),
    shape = RoundedCornerShape(8.dp),
  ) {
    Text(
      text = estado.etiqueta,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = color,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}
