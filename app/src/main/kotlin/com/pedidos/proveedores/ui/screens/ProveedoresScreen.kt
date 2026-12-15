package com.pedidos.proveedores.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.data.local.AppThemeMode
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.Proveedor
import com.pedidos.proveedores.domain.model.ProveedorResumen
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.components.ProveedorFormDialog
import com.pedidos.proveedores.ui.components.ProveedorLogoAvatar
import com.pedidos.proveedores.ui.theme.HeroGradientEndDark
import com.pedidos.proveedores.ui.theme.HeroGradientEndLight
import com.pedidos.proveedores.ui.theme.HeroGradientStartDark
import com.pedidos.proveedores.ui.theme.HeroGradientStartLight
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.ZeroStockRed
import kotlinx.coroutines.delay
import java.util.Calendar

@Composable
fun ProveedoresScreen(
  proveedores: List<ProveedorResumen>,
  aiConfigured: Boolean,
  isaacPosSyncedCount: Int,
  isaacPosWithStockCount: Int = 0,
  isaacPosLastSyncMillis: Long? = null,
  isaacPosSyncError: String? = null,
  otaAvailableTag: String?,
  themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  onCycleTheme: () -> Unit = {},
  onOpenAiSettings: () -> Unit,
  onOpenOtaDialog: () -> Unit,
  onOpenBackupDialog: () -> Unit = {},
  onOpenIsaacPos: () -> Unit,
  onOpenStockAlerts: (onlyOutOfStock: Boolean) -> Unit = {},
  onOpenPendingPayments: () -> Unit = {},
  onSearchProductsFts: suspend (String) -> List<Producto> = { emptyList() },
  onSaveProveedor: (Proveedor) -> Unit,
  onOpenProveedor: (Long) -> Unit,
  onStartOrder: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var searchQuery by remember { mutableStateOf("") }
  var showAddDialog by remember { mutableStateOf(false) }
  var ftsProductMatches by remember { mutableStateOf<List<Producto>>(emptyList()) }

  LaunchedEffect(searchQuery) {
    val clean = searchQuery.trim()
    if (clean.length < 2) {
      ftsProductMatches = emptyList()
    } else {
      delay(120L)
      ftsProductMatches = onSearchProductsFts(clean)
    }
  }

  val todayIsoDay = remember {
    when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
      Calendar.MONDAY -> 1
      Calendar.TUESDAY -> 2
      Calendar.WEDNESDAY -> 3
      Calendar.THURSDAY -> 4
      Calendar.FRIDAY -> 5
      Calendar.SATURDAY -> 6
      else -> 7
    }
  }
  val todayLabel = Proveedor.DAY_SHORT_LABELS.firstOrNull { it.first == todayIsoDay }?.second.orEmpty()
  val proveedoresHoy = remember(proveedores, todayIsoDay) {
    proveedores.filter { it.proveedor.tocaPedirEnDia(todayIsoDay) }
  }
  val totalPedidosPendientesPago = remember(proveedores) { proveedores.sumOf { it.pedidosPendientesPago } }
  val totalMontoPendientePago = remember(proveedores) { proveedores.sumOf { it.montoPendientePago } }
  val hayPagosVencidos = remember(proveedores) { proveedores.any { it.tienePagosVencidos } }
  val proveedorNombreById = remember(proveedores) {
    proveedores.associate { it.proveedor.id to it.proveedor.nombre }
  }

  val totalProductosCatalogos = remember(proveedores) { proveedores.sumOf { it.cantidadProductos } }
  val totalAgotados = remember(proveedores) { proveedores.sumOf { it.productosAgotados } }
  val totalPorAgotarse = remember(proveedores) { proveedores.sumOf { it.productosPorAgotarse } }
  val totalBajoStock = totalAgotados + totalPorAgotarse

  val filtered = remember(proveedores, searchQuery) {
    if (searchQuery.isBlank()) proveedores
    else {
      val q = searchQuery.trim().lowercase()
      proveedores.filter {
        it.proveedor.nombre.lowercase().contains(q) ||
          it.proveedor.telefonoWhatsApp.lowercase().contains(q) ||
          it.proveedor.notas.lowercase().contains(q)
      }
    }
  }

  val isDark = when (themeMode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
  }

  val heroBrush = remember(isDark) {
    Brush.horizontalGradient(
      colors = if (isDark) {
        listOf(HeroGradientStartDark, HeroGradientEndDark)
      } else {
        listOf(HeroGradientStartLight, HeroGradientEndLight)
      }
    )
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    // Barra superior ultracompacta (siempre visible, sin FAB gigante tapando tarjetas)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Isaac Orders",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (proveedores.isEmpty()) "Proveedores y pedidos"
          else "${proveedores.size} prov. · $totalProductosCatalogos prod.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
      ) {
        IconButton(onClick = onCycleTheme, modifier = Modifier.size(38.dp)) {
          val themeIcon = when (themeMode) {
            AppThemeMode.DARK -> Icons.Rounded.DarkMode
            AppThemeMode.LIGHT -> Icons.Rounded.LightMode
            AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
          }
          Icon(
            imageVector = themeIcon,
            contentDescription = "Cambiar tema (${themeMode.etiqueta})",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
        IconButton(onClick = onOpenAiSettings, modifier = Modifier.size(38.dp)) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = if (aiConfigured) "IA Gemini activa" else "Configurar IA Gemini",
            tint = if (aiConfigured) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
        IconButton(onClick = onOpenBackupDialog, modifier = Modifier.size(36.dp)) {
          Icon(
            imageVector = Icons.Rounded.Backup,
            contentDescription = "Respaldo y restauración",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
          )
        }
        IconButton(onClick = onOpenOtaDialog, modifier = Modifier.size(36.dp)) {
          Icon(
            imageVector = Icons.Rounded.SystemUpdate,
            contentDescription = "Actualizaciones OTA",
            tint = if (otaAvailableTag != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
        Spacer(Modifier.width(4.dp))
        FilledTonalIconButton(
          onClick = { showAddDialog = true },
          modifier = Modifier.size(36.dp),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = "Nuevo proveedor", modifier = Modifier.size(20.dp))
        }
      }
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
    ) {
      if (otaAvailableTag != null) {
        item(key = "ota_banner") {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier
              .fillMaxWidth()
              .clickable(onClick = onOpenOtaDialog),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                  Icons.Rounded.SystemUpdate,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = "Actualización $otaAvailableTag disponible",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
              TextButton(
                onClick = onOpenOtaDialog,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
              ) {
                Text("Instalar", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }
      }

      // Panel Hero compacto dentro del scroll (libera ~45% de pantalla al deslizar)
      item(key = "hero_isaac_pos") {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(heroBrush)
            .clickable(onClick = onOpenIsaacPos)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                  color = Color.White.copy(alpha = 0.16f),
                  shape = CircleShape,
                  modifier = Modifier.size(26.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      Icons.Rounded.CloudSync,
                      contentDescription = null,
                      tint = Color.White,
                      modifier = Modifier.size(15.dp),
                    )
                  }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                  text = when {
                    !isaacPosSyncError.isNullOrBlank() -> "Isaac POS · Error de conexión (revisar)"
                    isaacPosSyncedCount > 0 -> "Isaac POS · ${formatSyncFreshness(isaacPosLastSyncMillis)} · $isaacPosSyncedCount prod."
                    else -> "Conectar con Isaac POS (stock en vivo)"
                  },
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = if (!isaacPosSyncError.isNullOrBlank()) Color(0xFFFCA5A5) else Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Surface(
                color = Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(16.dp),
              ) {
                Text(
                  text = "Sync",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              HeroKpiBox(
                value = proveedores.size.toString(),
                label = "Proveedores",
                accent = Color.White,
                modifier = Modifier.weight(1f),
              )
              HeroKpiBox(
                value = totalAgotados.toString(),
                label = "Agotados",
                accent = if (totalAgotados > 0) Color(0xFFFCA5A5) else Color(0xFF6EE7B7),
                modifier = Modifier
                  .weight(1f)
                  .clickable { onOpenStockAlerts(true) },
              )
              HeroKpiBox(
                value = totalPorAgotarse.toString(),
                label = "Por agotarse",
                accent = if (totalPorAgotarse > 0) Color(0xFFFDE047) else Color(0xFF6EE7B7),
                modifier = Modifier
                  .weight(1f)
                  .clickable { onOpenStockAlerts(false) },
              )
            }
          }
        }
      }

      if (totalBajoStock > 0 && searchQuery.isBlank()) {
        item(key = "stock_alerts_banner") {
          val alertColor = if (totalAgotados > 0) ZeroStockRed else LowStockAmber
          Surface(
            color = alertColor.copy(alpha = 0.11f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, alertColor.copy(alpha = 0.35f)),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onOpenStockAlerts(false) },
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                  imageVector = if (totalAgotados > 0) Icons.Rounded.ErrorOutline else Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = alertColor,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(7.dp))
                Column {
                  val headline = buildList {
                    if (totalAgotados > 0) add("$totalAgotados agotado(s)")
                    if (totalPorAgotarse > 0) add("$totalPorAgotarse por agotarse")
                  }.joinToString(" · ")
                  Text(
                    text = headline,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = alertColor,
                  )
                  Text(
                    text = "Detectado en Isaac POS · toca para reponer",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Text(
                text = "Ver",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = alertColor,
              )
            }
          }
        }
      }

      if (proveedores.isNotEmpty() && (proveedoresHoy.isNotEmpty() || totalPedidosPendientesPago > 0) && searchQuery.isBlank()) {
        item(key = "agenda_hoy") {
          AgendaHoyCard(
            todayLabel = todayLabel,
            proveedoresHoy = proveedoresHoy,
            pedidosPendientesPago = totalPedidosPendientesPago,
            montoPendientePago = totalMontoPendientePago,
            hayPagosVencidos = hayPagosVencidos,
            onStartOrder = onStartOrder,
            onOpenPendingPayments = onOpenPendingPayments,
          )
        }
      }

      if (proveedores.isNotEmpty()) {
        item(key = "search_bar") {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Buscar proveedor, WhatsApp o producto...") },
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
        }
      }

      if (ftsProductMatches.isNotEmpty() && searchQuery.trim().length >= 2) {
        item(key = "fts_header") {
          Text(
            text = "Productos encontrados (${ftsProductMatches.size})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp),
          )
        }
        items(ftsProductMatches.take(12), key = { "fts_${it.id}" }) { prod ->
          val provName = proveedorNombreById[prod.proveedorId] ?: "Proveedor"
          FtsProductHitCard(
            producto = prod,
            proveedorNombre = provName,
            onOpenProveedor = { onOpenProveedor(prod.proveedorId) },
            onStartOrder = { onStartOrder(prod.proveedorId) },
          )
        }
      }

      if (proveedores.isEmpty()) {
        item(key = "empty_state") {
          EmptyProveedoresState(onAddClick = { showAddDialog = true })
        }
      } else if (filtered.isEmpty() && ftsProductMatches.isEmpty()) {
        item(key = "empty_filter") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 32.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              "Sin proveedores ni productos para \"$searchQuery\"",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else if (filtered.isNotEmpty()) {
        if (ftsProductMatches.isNotEmpty() && searchQuery.trim().length >= 2) {
          item(key = "prov_matches_header") {
            Text(
              text = "Proveedores (${filtered.size})",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 4.dp),
            )
          }
        }
        items(filtered, key = { it.proveedor.id }) { resumen ->
          ProveedorCard(
            resumen = resumen,
            isOrderDayToday = resumen.proveedor.tocaPedirEnDia(todayIsoDay),
            onOpenCatalog = { onOpenProveedor(resumen.proveedor.id) },
            onStartOrder = { onStartOrder(resumen.proveedor.id) },
          )
        }
      }
    }
  }

  if (showAddDialog) {
    ProveedorFormDialog(
      onDismiss = { showAddDialog = false },
      onSave = { prov ->
        showAddDialog = false
        onSaveProveedor(prov)
      },
    )
  }
}

@Composable
private fun HeroKpiBox(
  value: String,
  label: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = Color.White.copy(alpha = 0.12f),
    shape = RoundedCornerShape(10.dp),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalAlignment = Alignment.Start,
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = accent,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.82f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun AgendaHoyCard(
  todayLabel: String,
  proveedoresHoy: List<ProveedorResumen>,
  pedidosPendientesPago: Int,
  montoPendientePago: Double,
  hayPagosVencidos: Boolean,
  onStartOrder: (Long) -> Unit,
  onOpenPendingPayments: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      1.dp,
      if (hayPagosVencidos) ZeroStockRed.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (proveedoresHoy.isNotEmpty()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            Icons.Rounded.EventAvailable,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = "Agenda de hoy ($todayLabel) · Toca pedir:",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(proveedoresHoy, key = { "hoy_${it.proveedor.id}" }) { item ->
            AssistChip(
              onClick = { onStartOrder(item.proveedor.id) },
              label = { Text(item.proveedor.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              leadingIcon = {
                Icon(
                  Icons.Rounded.ShoppingCartCheckout,
                  contentDescription = null,
                  modifier = Modifier.size(15.dp),
                )
              },
            )
          }
        }
      }

      if (pedidosPendientesPago > 0) {
        val accent = if (hayPagosVencidos) ZeroStockRed else LowStockAmber
        Surface(
          color = accent.copy(alpha = 0.11f),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPendingPayments),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                Icons.Rounded.AccountBalanceWallet,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = buildString {
                  append("$pedidosPendientesPago por pagar")
                  if (hayPagosVencidos) append(" (con vencidos)")
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (montoPendientePago > 0.0) {
              Text(
                text = PriceParser.formatCurrency(montoPendientePago),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FtsProductHitCard(
  producto: Producto,
  proveedorNombre: String,
  onOpenProveedor: () -> Unit,
  onStartOrder: () -> Unit,
) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpenProveedor),
    shape = RoundedCornerShape(10.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = producto.nombre,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val meta = buildList {
          add(proveedorNombre)
          if (producto.codigo.isNotBlank()) add("Cód: ${producto.codigo}")
          add(producto.unidad)
        }.joinToString(" · ")
        Text(
          text = meta,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      producto.precio?.let { price ->
        Text(
          text = PriceParser.formatCurrency(price),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(horizontal = 8.dp),
        )
      }
      TextButton(
        onClick = onStartOrder,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
      ) {
        Text("Pedir", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
private fun ProveedorCard(
  resumen: ProveedorResumen,
  isOrderDayToday: Boolean = false,
  onOpenCatalog: () -> Unit,
  onStartOrder: () -> Unit,
) {
  val prov = resumen.proveedor

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpenCatalog),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ProveedorLogoAvatar(
        nombre = prov.nombre,
        logoRuta = prov.logoRuta,
        size = 42.dp,
        cornerRadius = 10.dp,
      )

      Spacer(Modifier.width(9.dp))

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = prov.nombre,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (prov.telefonoWhatsApp.isNotBlank()) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              Icons.Rounded.Phone,
              contentDescription = null,
              modifier = Modifier.size(11.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(3.dp))
            Text(
              text = prov.telefonoWhatsApp,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        }
        val termsSummary = remember(prov) {
          buildList {
            prov.pedidoMinimoUsd?.let { add("Mín. ${PriceParser.formatCurrency(it)}") }
            prov.pedidoMinimoBultos?.let { add("Mín. $it bultos") }
            if (prov.diasCredito > 0) add("Créd. ${prov.diasCredito}d")
            val pedDays = Proveedor.formatDaysReadable(prov.diasPedido)
            if (pedDays.isNotBlank()) add("Ped: $pedDays")
          }.joinToString(" · ")
        }
        if (termsSummary.isNotBlank()) {
          Text(
            text = termsSummary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          StatPill(
            icon = Icons.Rounded.Inventory2,
            text = "${resumen.cantidadProductos}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            bg = MaterialTheme.colorScheme.surfaceVariant,
          )
          if (isOrderDayToday) {
            StatPill(
              icon = Icons.Rounded.EventAvailable,
              text = "Hoy",
              tint = MaterialTheme.colorScheme.secondary,
              bg = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            )
          }
          if (resumen.cantidadCatalogos > 0) {
            StatPill(
              icon = Icons.Rounded.Description,
              text = "${resumen.cantidadCatalogos} listas",
              tint = MaterialTheme.colorScheme.primary,
              bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            )
          }
          if (resumen.productosAgotados > 0) {
            StatPill(
              icon = Icons.Rounded.ErrorOutline,
              text = "${resumen.productosAgotados} agot.",
              tint = ZeroStockRed,
              bg = ZeroStockRed.copy(alpha = 0.14f),
            )
          }
          if (resumen.productosPorAgotarse > 0) {
            StatPill(
              icon = Icons.Rounded.WarningAmber,
              text = "${resumen.productosPorAgotarse} bajo",
              tint = LowStockAmber,
              bg = LowStockAmber.copy(alpha = 0.14f),
            )
          }
          if (resumen.pedidosPendientesPago > 0) {
            val payColor = if (resumen.tienePagosVencidos) ZeroStockRed else LowStockAmber
            StatPill(
              icon = Icons.Rounded.AccountBalanceWallet,
              text = if (resumen.montoPendientePago > 0.0) {
                PriceParser.formatCurrency(resumen.montoPendientePago)
              } else {
                "${resumen.pedidosPendientesPago} pag."
              },
              tint = payColor,
              bg = payColor.copy(alpha = 0.14f),
            )
          }
        }
      }

      Spacer(Modifier.width(6.dp))

      FilledTonalButton(
        onClick = onStartOrder,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text("Pedir", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
private fun StatPill(
  icon: ImageVector,
  text: String,
  tint: Color,
  bg: Color,
) {
  Surface(
    color = bg,
    shape = RoundedCornerShape(6.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(12.dp),
        tint = tint,
      )
      Spacer(Modifier.width(3.dp))
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = tint,
      )
    }
  }
}

@Composable
private fun EmptyProveedoresState(onAddClick: () -> Unit) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(bottom = 72.dp),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.size(56.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Rounded.Storefront,
              contentDescription = null,
              modifier = Modifier.size(30.dp),
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
        Text(
          "Empieza agregando tu primer proveedor",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          "1. Crea el proveedor o sincroniza tu inventario de Isaac POS arriba.\n" +
            "2. Sube catálogos en PDF, Excel, CSV o fotos.\n" +
            "3. Arma tu pedido en segundos y envíalo por WhatsApp.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Button(onClick = onAddClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
          Icon(Icons.Rounded.Add, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("Agregar proveedor")
        }
      }
    }
  }
}
