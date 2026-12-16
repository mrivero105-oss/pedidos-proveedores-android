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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.data.local.IsaacPosSettings
import com.pedidos.proveedores.domain.model.IsaacPosProducto
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.Proveedor
import com.pedidos.proveedores.domain.model.ProveedorResumen
import com.pedidos.proveedores.domain.model.StockAlertLevel
import com.pedidos.proveedores.domain.model.classifyStockAlert
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.IsaacPosSyncUiState
import com.pedidos.proveedores.ui.components.ProductThumbnail
import com.pedidos.proveedores.ui.components.ProveedorLogoAvatar
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.ZeroStockRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class StockAlertFilter(val label: String) {
  TODOS("Todos"),
  AGOTADOS("Agotados (0)"),
  POR_AGOTARSE("Por agotarse"),
}

private data class AlertProductItem(
  val producto: Producto,
  val stockActual: Double,
  val stockMinimo: Double,
  val level: StockAlertLevel,
)

private data class ProviderAlertGroup(
  val proveedor: Proveedor,
  val items: List<AlertProductItem>,
  val agotadosCount: Int,
  val porAgotarseCount: Int,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertasStockScreen(
  proveedores: List<ProveedorResumen>,
  productos: List<Producto>,
  posProducts: List<IsaacPosProducto>,
  settings: IsaacPosSettings,
  syncState: IsaacPosSyncUiState,
  initialOnlyOutOfStock: Boolean = false,
  onBack: () -> Unit,
  onSyncNow: () -> Unit,
  onOpenIsaacPosConfig: () -> Unit,
  onOrderProviderAlerts: (proveedorId: Long, onlyOutOfStock: Boolean) -> Unit,
  onAddSingleProductToOrder: (Producto) -> Unit,
) {
  var selectedFilter by remember(initialOnlyOutOfStock) {
    mutableStateOf(if (initialOnlyOutOfStock) StockAlertFilter.AGOTADOS else StockAlertFilter.TODOS)
  }
  var searchQuery by remember { mutableStateOf("") }

  val posById = remember(posProducts) { posProducts.associateBy { it.productoId } }
  val provById = remember(proveedores) { proveedores.associate { it.proveedor.id to it.proveedor } }
  val linkedPosIds = remember(productos) {
    productos.mapNotNull { it.isaacPosId?.takeIf { id -> id.isNotBlank() } }.toSet()
  }

  val allAlertItems = remember(productos, posById, settings.lowStockThreshold) {
    productos.mapNotNull { prod ->
      val stock = prod.stockPos ?: return@mapNotNull null
      val minPos = prod.isaacPosId?.let { posById[it]?.stockMinimo } ?: settings.lowStockThreshold
      val effectiveMin = maxOf(settings.lowStockThreshold, minPos)
      val level = classifyStockAlert(stock = stock, minStock = minPos, globalThreshold = settings.lowStockThreshold)
      if (level == StockAlertLevel.AGOTADO || level == StockAlertLevel.POR_AGOTARSE) {
        AlertProductItem(
          producto = prod,
          stockActual = stock,
          stockMinimo = effectiveMin,
          level = level,
        )
      } else {
        null
      }
    }
  }

  val totalAgotados = remember(allAlertItems) { allAlertItems.count { it.level == StockAlertLevel.AGOTADO } }
  val totalPorAgotarse = remember(allAlertItems) { allAlertItems.count { it.level == StockAlertLevel.POR_AGOTARSE } }

  val filteredItems = remember(allAlertItems, selectedFilter, searchQuery, provById) {
    val q = searchQuery.trim().lowercase()
    allAlertItems.filter { entry ->
      val matchesLevel = when (selectedFilter) {
        StockAlertFilter.TODOS -> true
        StockAlertFilter.AGOTADOS -> entry.level == StockAlertLevel.AGOTADO
        StockAlertFilter.POR_AGOTARSE -> entry.level == StockAlertLevel.POR_AGOTARSE
      }
      val matchesQuery = q.isEmpty() || run {
        val provName = provById[entry.producto.proveedorId]?.nombre.orEmpty().lowercase()
        entry.producto.nombre.lowercase().contains(q) ||
          entry.producto.codigo.lowercase().contains(q) ||
          provName.contains(q)
      }
      matchesLevel && matchesQuery
    }
  }

  val groupedByProvider = remember(filteredItems, provById) {
    filteredItems
      .groupBy { it.producto.proveedorId }
      .mapNotNull { (provId, items) ->
        val prov = provById[provId] ?: return@mapNotNull null
        val sorted = items.sortedWith(
          compareBy<AlertProductItem> { if (it.level == StockAlertLevel.AGOTADO) 0 else 1 }
            .thenBy { it.stockActual }
            .thenBy { it.producto.nombre.lowercase() }
        )
        ProviderAlertGroup(
          proveedor = prov,
          items = sorted,
          agotadosCount = sorted.count { it.level == StockAlertLevel.AGOTADO },
          porAgotarseCount = sorted.count { it.level == StockAlertLevel.POR_AGOTARSE },
        )
      }
      .sortedWith(
        compareByDescending<ProviderAlertGroup> { it.agotadosCount }
          .thenByDescending { it.items.size }
          .thenBy { it.proveedor.nombre.lowercase() }
      )
  }

  // Faltantes en Isaac POS que todavía no tienen proveedor asignado
  val orphanPosAlerts = remember(posProducts, linkedPosIds, settings.lowStockThreshold, selectedFilter, searchQuery) {
    val q = searchQuery.trim().lowercase()
    posProducts.filter { pos ->
      if (pos.productoId in linkedPosIds || pos.proveedorNombreRemoto.isNotBlank()) return@filter false
      val level = classifyStockAlert(
        stock = pos.stockActual,
        minStock = pos.stockMinimo,
        globalThreshold = settings.lowStockThreshold,
      )
      val matchesLevel = when (selectedFilter) {
        StockAlertFilter.TODOS -> level == StockAlertLevel.AGOTADO || level == StockAlertLevel.POR_AGOTARSE
        StockAlertFilter.AGOTADOS -> level == StockAlertLevel.AGOTADO
        StockAlertFilter.POR_AGOTARSE -> level == StockAlertLevel.POR_AGOTARSE
      }
      val matchesQ = q.isEmpty() || pos.nombre.lowercase().contains(q) || pos.codigoBarra.lowercase().contains(q)
      matchesLevel && matchesQ
    }.sortedWith(compareBy<IsaacPosProducto> { it.stockActual }.thenBy { it.nombre.lowercase() })
  }

  val lastSyncLabel = remember(settings.lastSyncMillis) {
    formatSyncFreshness(settings.lastSyncMillis)
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
        title = {
          Column {
            Text(
              text = "Reposición Isaac POS",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Sincronizado · $lastSyncLabel",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
        },
        actions = {
          FilledTonalButton(
            onClick = { if (settings.isConfigured) onSyncNow() else onOpenIsaacPosConfig() },
            enabled = syncState !is IsaacPosSyncUiState.Syncing,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(14.dp),
          ) {
            if (syncState is IsaacPosSyncUiState.Syncing) {
              CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(5.dp))
            Text(if (settings.isConfigured) "Sync" else "Conectar", style = MaterialTheme.typography.labelMedium)
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (syncState is IsaacPosSyncUiState.Error) {
        Surface(
          color = ZeroStockRed.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, ZeroStockRed.copy(alpha = 0.4f)),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenIsaacPosConfig),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ZeroStockRed, modifier = Modifier.size(18.dp))
            Text(
              text = syncState.message,
              style = MaterialTheme.typography.labelSmall,
              color = ZeroStockRed,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = onOpenIsaacPosConfig,
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            ) {
              Text("Revisar", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }

      if (!settings.isConfigured) {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Conecta tu sistema principal Isaac POS", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
              "Al conectar Supabase verás en tiempo real qué productos de cada proveedor están agotados (stock 0) o por agotarse para pedirlos al instante.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onOpenIsaacPosConfig) {
              Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Configurar Isaac POS")
            }
          }
        }
        return@Column
      }

      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Buscar producto agotado o proveedor...") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon = if (searchQuery.isNotEmpty()) {
          {
            IconButton(onClick = { searchQuery = "" }) {
              Icon(Icons.Rounded.Close, contentDescription = "Limpiar", modifier = Modifier.size(18.dp))
            }
          }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(StockAlertFilter.entries) { filter ->
          val count = when (filter) {
            StockAlertFilter.TODOS -> allAlertItems.size
            StockAlertFilter.AGOTADOS -> totalAgotados
            StockAlertFilter.POR_AGOTARSE -> totalPorAgotarse
          }
          FilterChip(
            selected = selectedFilter == filter,
            onClick = { selectedFilter = filter },
            leadingIcon = when (filter) {
              StockAlertFilter.AGOTADOS -> {
                { Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ZeroStockRed, modifier = Modifier.size(15.dp)) }
              }
              StockAlertFilter.POR_AGOTARSE -> {
                { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = LowStockAmber, modifier = Modifier.size(15.dp)) }
              }
              StockAlertFilter.TODOS -> null
            },
            label = { Text("${filter.label} ($count)") },
          )
        }
      }

      if (groupedByProvider.isEmpty() && orphanPosAlerts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(24.dp),
          ) {
            Icon(
              Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = HealthyStockGreen,
              modifier = Modifier.size(48.dp),
            )
            Text(
              text = if (allAlertItems.isEmpty()) "Todo tu inventario de proveedores está al día"
              else "Sin productos en este filtro",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Umbral actual: ≤ ${PriceParser.formatQuantity(settings.lowStockThreshold)} u. (o el stock mínimo de cada producto en Isaac POS).",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 24.dp),
        ) {
          groupedByProvider.forEach { group ->
            item(key = "alert_group_${group.proveedor.id}") {
              Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(
                  1.dp,
                  if (group.agotadosCount > 0) ZeroStockRed.copy(alpha = 0.35f) else LowStockAmber.copy(alpha = 0.35f),
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 6.dp),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    ProveedorLogoAvatar(
                      nombre = group.proveedor.nombre,
                      logoRuta = group.proveedor.logoRuta,
                      size = 38.dp,
                      cornerRadius = 12.dp,
                    )
                    Column {
                      Text(
                        text = group.proveedor.nombre,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      val countsText = buildList {
                        if (group.agotadosCount > 0) add("${group.agotadosCount} agotado(s)")
                        if (group.porAgotarseCount > 0) add("${group.porAgotarseCount} por agotarse")
                      }.joinToString(" · ")
                      Text(
                        text = countsText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (group.agotadosCount > 0) ZeroStockRed else LowStockAmber,
                        fontWeight = FontWeight.SemiBold,
                      )
                    }
                  }
                  androidx.compose.material3.Button(
                    onClick = {
                      onOrderProviderAlerts(
                        group.proveedor.id,
                        selectedFilter == StockAlertFilter.AGOTADOS,
                      )
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                  ) {
                    Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Pedir (${group.items.size})", style = MaterialTheme.typography.labelMedium)
                  }
                }
              }
            }

            items(group.items, key = { "alert_prod_${it.producto.id}" }) { entry ->
              val isOut = entry.level == StockAlertLevel.AGOTADO
              val accent = if (isOut) ZeroStockRed else LowStockAmber
              Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (!entry.producto.imagenRuta.isNullOrBlank()) {
                    ProductThumbnail(
                      imagePath = entry.producto.imagenRuta,
                      contentDescription = entry.producto.nombre,
                      size = 40.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                  }
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = entry.producto.nombre,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildList {
                      add(entry.producto.unidad)
                      entry.producto.precio?.let { add(PriceParser.formatCurrency(it)) }
                      if (entry.producto.codigo.isNotBlank()) add("Cód: ${entry.producto.codigo}")
                    }.joinToString(" · ")
                    Text(
                      text = meta,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                      color = accent.copy(alpha = 0.14f),
                      shape = RoundedCornerShape(6.dp),
                    ) {
                      Text(
                        text = if (isOut) {
                          "AGOTADO · Stock 0 (mín. ${PriceParser.formatQuantity(entry.stockMinimo)})"
                        } else {
                          "POR AGOTARSE · Stock ${PriceParser.formatQuantity(entry.stockActual)} / mín. ${PriceParser.formatQuantity(entry.stockMinimo)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                  }
                  Spacer(Modifier.width(6.dp))
                  FilledTonalIconButton(
                    onClick = { onAddSingleProductToOrder(entry.producto) },
                    modifier = Modifier.size(36.dp),
                  ) {
                    Icon(Icons.Rounded.AddShoppingCart, contentDescription = "Agregar al pedido", modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }

          if (orphanPosAlerts.isNotEmpty()) {
            item(key = "orphan_alerts_header") {
              Spacer(Modifier.height(6.dp))
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, LowStockAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    text = "${orphanPosAlerts.size} faltante(s) sin proveedor en Isaac POS",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = LowStockAmber,
                  )
                  Text(
                    text = orphanPosAlerts.take(5).joinToString(" · ") {
                      "${it.nombre} (${PriceParser.formatQuantity(it.stockActual)})"
                    } + if (orphanPosAlerts.size > 5) "…" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  OutlinedButton(
                    onClick = onOpenIsaacPosConfig,
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text("Asignar proveedor en Isaac POS")
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

fun formatSyncFreshness(lastSyncMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String {
  if (lastSyncMillis == null || lastSyncMillis <= 0L) return "Sin sincronizar"
  val diffMin = ((nowMillis - lastSyncMillis) / 60_000L).coerceAtLeast(0L)
  return when {
    diffMin < 1L -> "Actualizado ahora"
    diffMin < 60L -> "Hace $diffMin min"
    diffMin < 24L * 60L -> "Hace ${diffMin / 60L} h"
    else -> SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("es-ES")).format(Date(lastSyncMillis))
  }
}
