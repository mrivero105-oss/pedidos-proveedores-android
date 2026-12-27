package com.pedidos.proveedores.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.data.local.AppThemeMode
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.Proveedor
import com.pedidos.proveedores.domain.model.ProveedorResumen
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.components.EditorialCard
import com.pedidos.proveedores.ui.components.EditorialPill
import com.pedidos.proveedores.ui.components.EditorialSectionHeader
import com.pedidos.proveedores.ui.components.ProveedorFormDialog
import com.pedidos.proveedores.ui.components.ProveedorLogoAvatar
import com.pedidos.proveedores.ui.components.ToolsBottomSheet
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.ZeroStockRed
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ProveedoresScreen(
  proveedores: List<ProveedorResumen>,
  aiConfigured: Boolean,
  isaacPosSyncedCount: Int,
  isaacPosLastSyncMillis: Long?,
  isaacPosSyncError: String?,
  otaAvailableTag: String?,
  themeMode: AppThemeMode,
  remindersEnabled: Boolean = false,
  onToggleReminders: (Boolean) -> Unit = {},
  onSendTestReminder: () -> Unit = {},
  onOpenBarcodeScanner: () -> Unit = {},
  onCycleTheme: () -> Unit,
  onOpenAiSettings: () -> Unit,
  onOpenBusinessProfile: () -> Unit,
  onOpenOtaDialog: () -> Unit,
  onOpenBackupDialog: () -> Unit,
  onOpenIsaacPos: () -> Unit,
  onOpenStockAlerts: (onlyOutOfStock: Boolean) -> Unit,
  onOpenPendingPayments: () -> Unit,
  onSearchProductsFts: suspend (String) -> List<Producto>,
  onSaveProveedor: (Proveedor) -> Unit,
  onOpenProveedor: (Long) -> Unit,
  onStartOrder: (Long) -> Unit,
  onPrefillProviderAlerts: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var searchQuery by remember { mutableStateOf("") }
  var ftsMatches by remember { mutableStateOf<List<Producto>>(emptyList()) }
  var showCreateDialog by remember { mutableStateOf(false) }
  var showToolsSheet by remember { mutableStateOf(false) }

  val todayIsoDay = remember { LocalDate.now().dayOfWeek.value }
  val todayDateLabel = remember {
    val fmt = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.forLanguageTag("es-ES"))
    LocalDate.now().format(fmt).replaceFirstChar { it.uppercase() }
  }

  val totalAgotados = remember(proveedores) { proveedores.sumOf { it.productosAgotados } }
  val totalPorAgotarse = remember(proveedores) { proveedores.sumOf { it.productosPorAgotarse } }
  val totalCriticos = totalAgotados + totalPorAgotarse
  val totalPendingPay = remember(proveedores) { proveedores.sumOf { it.montoPendientePago } }
  val totalPendingOrders = remember(proveedores) { proveedores.sumOf { it.pedidosPendientesPago } }
  val hasAnyOverdue = remember(proveedores) { proveedores.any { it.tienePagosVencidos } }
  val todayAgendaProviders = remember(proveedores, todayIsoDay) {
    proveedores.filter { it.proveedor.tocaPedirEnDia(todayIsoDay) }
  }
  val provNameById = remember(proveedores) {
    proveedores.associate { it.proveedor.id to it.proveedor.nombre }
  }

  val filteredProveedores = remember(proveedores, searchQuery) {
    val q = searchQuery.trim()
    if (q.isEmpty()) proveedores
    else proveedores.filter {
      it.proveedor.nombre.contains(q, ignoreCase = true) ||
        it.proveedor.telefonoWhatsApp.contains(q, ignoreCase = true) ||
        it.proveedor.notas.contains(q, ignoreCase = true)
    }
  }

  LaunchedEffect(searchQuery) {
    val q = searchQuery.trim()
    if (q.length < 2) {
      ftsMatches = emptyList()
      return@LaunchedEffect
    }
    delay(160L)
    ftsMatches = onSearchProductsFts(q)
  }

  val syncFreshnessLabel = remember(isaacPosLastSyncMillis, isaacPosSyncedCount, isaacPosSyncError) {
    when {
      !isaacPosSyncError.isNullOrBlank() -> "POS · Revisar"
      isaacPosLastSyncMillis != null -> "POS · ${formatSyncFreshness(isaacPosLastSyncMillis)}"
      isaacPosSyncedCount > 0 -> "POS · $isaacPosSyncedCount prod."
      else -> "Conectar POS"
    }
  }
  val syncPillTint = when {
    !isaacPosSyncError.isNullOrBlank() -> ZeroStockRed
    isaacPosLastSyncMillis != null || isaacPosSyncedCount > 0 -> HealthyStockGreen
    else -> MaterialTheme.colorScheme.primary
  }

  val toolsSheetPosSubtitle = when {
    !isaacPosSyncError.isNullOrBlank() -> "Error: ${isaacPosSyncError.take(65)}"
    isaacPosLastSyncMillis != null -> "Sincronizado ${formatSyncFreshness(isaacPosLastSyncMillis)} · $isaacPosSyncedCount prod."
    else -> "Sin sincronizar — configura tu conexión Supabase"
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Encabezado Editorial limpio (solo marca + pulso POS + 2 botones circulares)
    item(key = "editorial_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Isaac Orders",
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
            )
            EditorialPill(
              text = syncFreshnessLabel,
              tint = syncPillTint,
              leadingDot = true,
              modifier = Modifier.clickable(onClick = onOpenIsaacPos),
            )
          }
          Spacer(Modifier.height(2.dp))
          Text(
            text = "$todayDateLabel · Compras y proveedores",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Surface(
            onClick = onOpenBarcodeScanner,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(40.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.QrCodeScanner,
                contentDescription = "Escanear código de barras EAN",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp),
              )
            }
          }
          val themeIcon = when (themeMode) {
            AppThemeMode.DARK -> Icons.Rounded.LightMode
            AppThemeMode.LIGHT -> Icons.Rounded.DarkMode
            AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
          }
          Surface(
            onClick = onCycleTheme,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(40.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = themeIcon,
                contentDescription = "Cambiar tema",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
              )
            }
          }

          Box {
            Surface(
              onClick = { showToolsSheet = true },
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Menu,
                  contentDescription = "Herramientas y ajustes",
                  tint = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            if (otaAvailableTag != null || !isaacPosSyncError.isNullOrBlank()) {
              Box(
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(2.dp)
                  .size(9.dp)
                  .clip(CircleShape)
                  .background(if (!isaacPosSyncError.isNullOrBlank()) ZeroStockRed else HealthyStockGreen),
              )
            }
          }
        }
      }
    }

    // 2. Tarjeta Editorial: Pulso de Reposición y Cuentas por Pagar
    item(key = "pulse_card") {
      EditorialCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "PULSO DE REPOSICIÓN",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Ver centro →",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable { onOpenStockAlerts(false) }
              .padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PulseMetricTile(
            label = "Agotados",
            value = totalAgotados.toString(),
            caption = "Stock 0",
            valueColor = if (totalAgotados > 0) ZeroStockRed else MaterialTheme.colorScheme.onSurface,
            onClick = { onOpenStockAlerts(true) },
            modifier = Modifier.weight(1f),
          )
          PulseMetricTile(
            label = "Por agotarse",
            value = totalPorAgotarse.toString(),
            caption = "Bajo mín.",
            valueColor = if (totalPorAgotarse > 0) LowStockAmber else MaterialTheme.colorScheme.onSurface,
            onClick = { onOpenStockAlerts(false) },
            modifier = Modifier.weight(1f),
          )
          PulseMetricTile(
            label = "Por pagar",
            value = if (totalPendingPay > 0.0) PriceParser.formatCurrency(totalPendingPay) else "$0",
            caption = if (totalPendingOrders == 1) "1 orden" else "$totalPendingOrders órdenes",
            valueColor = if (hasAnyOverdue) ZeroStockRed else MaterialTheme.colorScheme.onSurface,
            onClick = onOpenPendingPayments,
            modifier = Modifier.weight(1f),
          )
        }

        val ctaText = when {
          !isaacPosSyncError.isNullOrBlank() -> "Revisar error de conexión con Isaac POS"
          totalCriticos > 0 -> "Atender $totalCriticos producto(s) críticos de Isaac POS"
          isaacPosSyncedCount > 0 -> "Inventario sincronizado · Todo saludable"
          else -> "Conectar con Isaac POS para ver agotados en vivo"
        }
        val ctaBg = when {
          !isaacPosSyncError.isNullOrBlank() -> ZeroStockRed.copy(alpha = 0.14f)
          totalCriticos > 0 -> MaterialTheme.colorScheme.primaryContainer
          else -> MaterialTheme.colorScheme.surfaceVariant
        }
        val ctaFg = when {
          !isaacPosSyncError.isNullOrBlank() -> ZeroStockRed
          totalCriticos > 0 -> MaterialTheme.colorScheme.onPrimaryContainer
          else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

        Surface(
          onClick = {
            if (!isaacPosSyncError.isNullOrBlank() || isaacPosSyncedCount == 0) {
              onOpenIsaacPos()
            } else {
              onOpenStockAlerts(false)
            }
          },
          shape = RoundedCornerShape(16.dp),
          color = ctaBg,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = ctaText,
              style = MaterialTheme.typography.labelLarge,
              color = ctaFg,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
              contentDescription = null,
              tint = ctaFg,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }

    // 3. Cinta compacta: Agenda de hoy
    if (todayAgendaProviders.isNotEmpty()) {
      item(key = "today_agenda") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          EditorialSectionHeader(
            title = "Agenda de hoy",
            trailingText = "${todayAgendaProviders.size} proveedor(es)",
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(todayAgendaProviders, key = { it.proveedor.id }) { item ->
              val p = item.proveedor
              Surface(
                onClick = { onOpenProveedor(p.id) },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  ProveedorLogoAvatar(
                    nombre = p.nombre,
                    logoRuta = p.logoRuta,
                    size = 32.dp,
                    cornerRadius = 10.dp,
                  )
                  Column {
                    Text(
                      text = p.nombre,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val daysSummary = p.diasPedidoSet()
                      .mapNotNull { d -> Proveedor.DAY_SHORT_LABELS.firstOrNull { it.first == d }?.second }
                      .joinToString(" · ")
                    Text(
                      text = if (daysSummary.isNotBlank()) "Pide $daysSummary" else "Pedido hoy",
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
    }

    // 4. Buscador editorial redondeado (Proveedores + FTS4 instantáneo de productos)
    item(key = "search_bar") {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = {
          Text(
            "Buscar proveedor, producto o código EAN...",
            style = MaterialTheme.typography.bodyMedium,
          )
        },
        leadingIcon = {
          Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(onClick = { searchQuery = "" }) {
              Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda", modifier = Modifier.size(18.dp))
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
          focusedBorderColor = MaterialTheme.colorScheme.primary,
          unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
      )
    }

    // Resultados FTS4 de productos cuando se busca
    if (searchQuery.trim().length >= 2 && ftsMatches.isNotEmpty()) {
      item(key = "fts_header") {
        EditorialSectionHeader(
          title = "Productos encontrados",
          trailingText = "${ftsMatches.size} coincidencia(s)",
        )
      }
      items(ftsMatches.take(8), key = { "fts_${it.id}" }) { prod ->
        Surface(
          onClick = { onOpenProveedor(prod.proveedorId) },
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = prod.nombre,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val sub = buildList {
                provNameById[prod.proveedorId]?.let { add(it) }
                if (prod.unidad.isNotBlank()) add(prod.unidad)
                prod.precio?.let { add(PriceParser.formatCurrency(it)) }
              }.joinToString(" · ")
              Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            prod.stockPos?.let { st ->
              val pillTint = when {
                st <= 0.0 -> ZeroStockRed
                st <= 5.0 -> LowStockAmber
                else -> HealthyStockGreen
              }
              EditorialPill(
                text = if (st <= 0.0) "AGOTADO" else "Stock ${PriceParser.formatQuantity(st)}",
                tint = pillTint,
              )
            }
          }
        }
      }
    }

    // 5. Encabezado y Lista de Proveedores
    item(key = "providers_header") {
      EditorialSectionHeader(
        title = "Proveedores (${filteredProveedores.size})",
        trailingText = "+ Nuevo",
        onTrailingClick = { showCreateDialog = true },
      )
    }

    if (proveedores.isEmpty()) {
      item(key = "empty_providers") {
        EditorialCard {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primaryContainer,
              modifier = Modifier.size(56.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  Icons.Rounded.Storefront,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(28.dp),
                )
              }
            }
            Text(
              text = "Aún no tienes proveedores",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Registra tus proveedores o sincroniza desde Isaac POS para importar catálogos y armar pedidos.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(onClick = { showCreateDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Crear proveedor")
              }
            }
          }
        }
      }
    } else {
      items(filteredProveedores, key = { it.proveedor.id }) { resumen ->
        EditorialProviderCard(
          resumen = resumen,
          onOpen = { onOpenProveedor(resumen.proveedor.id) },
          onQuickOrder = {
            if (resumen.productosAgotados + resumen.productosPorAgotarse > 0) {
              onPrefillProviderAlerts(resumen.proveedor.id)
            } else {
              onStartOrder(resumen.proveedor.id)
            }
          },
        )
      }
    }
  }

  if (showCreateDialog) {
    ProveedorFormDialog(
      initial = null,
      onDismiss = { showCreateDialog = false },
      onSave = { prov ->
        showCreateDialog = false
        onSaveProveedor(prov)
      },
    )
  }

  if (showToolsSheet) {
    ToolsBottomSheet(
      isaacPosStatusText = toolsSheetPosSubtitle,
      isaacPosHasError = !isaacPosSyncError.isNullOrBlank(),
      aiConfigured = aiConfigured,
      otaAvailableTag = otaAvailableTag,
      themeMode = themeMode,
      remindersEnabled = remindersEnabled,
      onToggleReminders = onToggleReminders,
      onSendTestReminder = onSendTestReminder,
      onOpenIsaacPos = onOpenIsaacPos,
      onOpenAiSettings = onOpenAiSettings,
      onOpenBusinessProfile = onOpenBusinessProfile,
      onOpenBackup = onOpenBackupDialog,
      onOpenOta = onOpenOtaDialog,
      onCycleTheme = onCycleTheme,
      onDismiss = { showToolsSheet = false },
    )
  }
}

@Composable
private fun PulseMetricTile(
  label: String,
  value: String,
  caption: String,
  valueColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = valueColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = caption,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun EditorialProviderCard(
  resumen: ProveedorResumen,
  onOpen: () -> Unit,
  onQuickOrder: () -> Unit,
) {
  val p = resumen.proveedor
  val hasAlerts = resumen.productosAgotados > 0 || resumen.productosPorAgotarse > 0
  val subtitle = buildList {
    add("${resumen.cantidadProductos} prod.")
    p.pedidoMinimoUsd?.takeIf { it > 0.0 }?.let { add("Mín. ${PriceParser.formatCurrency(it)}") }
    p.pedidoMinimoBultos?.takeIf { it > 0 }?.let { add("Mín. $it bto") }
    if (p.diasCredito > 0) add("Créd. ${p.diasCredito}d") else add("Contado")
  }.joinToString(" · ")

  EditorialCard(
    borderColor = if (resumen.tienePagosVencidos) {
      ZeroStockRed.copy(alpha = 0.45f)
    } else {
      MaterialTheme.colorScheme.outlineVariant
    },
    onClick = onOpen,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ProveedorLogoAvatar(
        nombre = p.nombre,
        logoRuta = p.logoRuta,
        size = 44.dp,
        cornerRadius = 14.dp,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = p.nombre,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        if (resumen.productosAgotados > 0) {
          EditorialPill(text = "${resumen.productosAgotados} agot.", tint = ZeroStockRed)
        }
        if (resumen.productosPorAgotarse > 0) {
          EditorialPill(text = "${resumen.productosPorAgotarse} bajo", tint = LowStockAmber)
        }
        if (resumen.montoPendientePago > 0.0) {
          EditorialPill(
            text = "Debe ${PriceParser.formatCurrency(resumen.montoPendientePago)}",
            tint = if (resumen.tienePagosVencidos) ZeroStockRed else MaterialTheme.colorScheme.primary,
          )
        }
        if (!hasAlerts && resumen.montoPendientePago <= 0.0) {
          Text(
            text = if (resumen.cantidadCatalogos > 0) "${resumen.cantidadCatalogos} catálogo(s)" else "Sin catálogos",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Text(
        text = if (hasAlerts) "Pedir faltantes" else "Armar pedido",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable(onClick = onQuickOrder)
          .padding(horizontal = 6.dp, vertical = 3.dp),
      )
    }
  }
}
