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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import com.pedidos.proveedores.ui.components.EditorialSectionHeader
import com.pedidos.proveedores.ui.components.IndustrialSurfaceGroup
import com.pedidos.proveedores.ui.components.ProveedorFormDialog
import com.pedidos.proveedores.ui.components.ProveedorLogoAvatar
import com.pedidos.proveedores.ui.components.StatusDotLabel
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.JetBrainsMonoFamily
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.ZeroStockRed
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pestaña 0 — Resumen operativo (Industrial Pro):
 * Sin menús saturados ni tarjetas arcoíris. Muestra solo KPIs planos, acciones
 * urgentes del día y la lista continua tipo registro (ledger) de proveedores.
 */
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

  val todayIsoDay = remember { LocalDate.now().dayOfWeek.value }
  val todayDateLabel = remember {
    val fmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.forLanguageTag("es-ES"))
    LocalDate.now().format(fmt).replaceFirstChar { it.uppercase() }
  }

  val totalAgotados = remember(proveedores) { proveedores.sumOf { it.productosAgotados } }
  val totalPorAgotarse = remember(proveedores) { proveedores.sumOf { it.productosPorAgotarse } }
  val totalPendingPay = remember(proveedores) { proveedores.sumOf { it.montoPendientePago } }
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

  val syncLabel = remember(isaacPosLastSyncMillis, isaacPosSyncedCount, isaacPosSyncError) {
    when {
      !isaacPosSyncError.isNullOrBlank() -> "POS · error"
      isaacPosLastSyncMillis != null -> "POS · ${formatSyncFreshnessShort(isaacPosLastSyncMillis)}"
      isaacPosSyncedCount > 0 -> "POS · $isaacPosSyncedCount"
      else -> "Conectar POS"
    }
  }
  val syncDot = when {
    !isaacPosSyncError.isNullOrBlank() -> ZeroStockRed
    isaacPosLastSyncMillis != null || isaacPosSyncedCount > 0 -> HealthyStockGreen
    else -> LowStockAmber
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Cabecera sobria con estado POS minimalista y 2 acciones directas (EAN + Nuevo proveedor)
    item(key = "header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Isaac Orders",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "$todayDateLabel · ${proveedores.size} proveedor(es)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            onClick = onOpenIsaacPos,
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            StatusDotLabel(
              text = syncLabel,
              dotColor = syncDot,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
          }
          Surface(
            onClick = { showCreateDialog = true },
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(34.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Nuevo proveedor",
                tint = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }

    // 2. Buscador único compacto con escáner EAN integrado
    item(key = "search_bar") {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Buscar proveedor, producto o EAN...", style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = {
          Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        },
        trailingIcon = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Limpiar", modifier = Modifier.size(16.dp))
              }
            }
            IconButton(onClick = onOpenBarcodeScanner, modifier = Modifier.size(34.dp)) {
              Icon(
                Icons.Rounded.QrCodeScanner,
                contentDescription = "Escanear EAN",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
          focusedBorderColor = MaterialTheme.colorScheme.primary,
          unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
      )
    }

    // 3. Resultados FTS rápidos si el usuario está buscando producto
    if (searchQuery.trim().length >= 2 && ftsMatches.isNotEmpty()) {
      item(key = "fts_results") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          EditorialSectionHeader("Productos encontrados (${ftsMatches.size})")
          IndustrialSurfaceGroup {
            ftsMatches.take(8).forEachIndexed { idx, prod ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onOpenProveedor(prod.proveedorId) }
                  .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(prod.nombre, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(
                    text = "${provNameById[prod.proveedorId] ?: "Proveedor"} · ${prod.unidad}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                  prod.precio?.let {
                    Text(PriceParser.formatCurrency(it), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                  }
                  prod.stockPos?.let { st ->
                    Text(
                      text = "Stock ${PriceParser.formatQuantity(st)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (st <= 0.0) ZeroStockRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    // 4. Barra KPI plana de 3 métricas sobre 1 sola superficie con divisores verticales 1dp
    item(key = "kpi_strip") {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(68.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          KpiStripCell(
            label = "Agotados",
            value = totalAgotados.toString(),
            valueColor = if (totalAgotados > 0) ZeroStockRed else MaterialTheme.colorScheme.onSurface,
            onClick = { onOpenStockAlerts(true) },
            modifier = Modifier.weight(1f),
          )
          VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
          KpiStripCell(
            label = "Bajo mín.",
            value = totalPorAgotarse.toString(),
            valueColor = if (totalPorAgotarse > 0) LowStockAmber else MaterialTheme.colorScheme.onSurface,
            onClick = { onOpenStockAlerts(false) },
            modifier = Modifier.weight(1f),
          )
          VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
          KpiStripCell(
            label = "Por pagar",
            value = if (totalPendingPay > 0.0) PriceParser.formatCurrency(totalPendingPay) else "$0",
            valueColor = if (hasAnyOverdue) ZeroStockRed else MaterialTheme.colorScheme.onSurface,
            onClick = onOpenPendingPayments,
            modifier = Modifier.weight(1.25f),
          )
        }
      }
    }

    // 5. Agenda de pedidos que tocan hoy (solo si existe alguno)
    if (todayAgendaProviders.isNotEmpty() && searchQuery.isBlank()) {
      item(key = "today_agenda") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          EditorialSectionHeader("Toca pedir hoy (${todayAgendaProviders.size})")
          IndustrialSurfaceGroup(borderColor = MaterialTheme.colorScheme.outline) {
            todayAgendaProviders.forEachIndexed { idx, res ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    if (res.productosAgotados + res.productosPorAgotarse > 0) {
                      onPrefillProviderAlerts(res.proveedor.id)
                    } else {
                      onStartOrder(res.proveedor.id)
                    }
                  }
                  .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Box(
                    modifier = Modifier
                      .size(6.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primary),
                  )
                  Column {
                    Text(res.proveedor.nombre, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val extra = if (res.productosAgotados > 0) "${res.productosAgotados} agotados"
                    else if (res.productosPorAgotarse > 0) "${res.productosPorAgotarse} por agotarse"
                    else "${res.cantidadProductos} productos"
                    Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
                Text(
                  text = "Armar",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }
    }

    // 6. Lista continua tipo registro (ledger) de proveedores
    item(key = "providers_list") {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EditorialSectionHeader(
          title = "Proveedores (${filteredProveedores.size})",
          trailingText = "Nuevo",
          onTrailingClick = { showCreateDialog = true },
        )

        if (filteredProveedores.isEmpty()) {
          IndustrialSurfaceGroup {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = if (proveedores.isEmpty()) "Aún no tienes proveedores" else "Sin coincidencias",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "Registra un proveedor o sincroniza desde Isaac POS en Ajustes para cargar tu catálogo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Button(
                onClick = { showCreateDialog = true },
                colors = ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.secondary,
                  contentColor = MaterialTheme.colorScheme.onSecondary,
                ),
                shape = RoundedCornerShape(8.dp),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Crear proveedor")
              }
            }
          }
        } else {
          IndustrialSurfaceGroup {
            filteredProveedores.forEachIndexed { idx, resumen ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              IndustrialProviderRow(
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
      }
    }

    // 7. Pie discreto con estado del servidor Isaac POS (toca para ir a sync)
    if (isaacPosSyncedCount > 0) {
      item(key = "pos_footer") {
        Surface(
          onClick = onOpenIsaacPos,
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            StatusDotLabel(
              text = "Isaac POS · $isaacPosSyncedCount prod. sincronizados",
              dotColor = syncDot,
              textColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = isaacPosLastSyncMillis?.let { formatSyncFreshnessShort(it) } ?: "—",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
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
}

@Composable
private fun KpiStripCell(
  label: String,
  value: String,
  valueColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.SemiBold,
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun IndustrialProviderRow(
  resumen: ProveedorResumen,
  onOpen: () -> Unit,
  onQuickOrder: () -> Unit,
) {
  val p = resumen.proveedor
  val signalDot = when {
    resumen.productosAgotados > 0 -> ZeroStockRed
    resumen.productosPorAgotarse > 0 -> LowStockAmber
    else -> HealthyStockGreen
  }
  val signalText = when {
    resumen.productosAgotados > 0 -> "${resumen.productosAgotados} agot."
    resumen.productosPorAgotarse > 0 -> "${resumen.productosPorAgotarse} bajo"
    resumen.cantidadProductos > 0 -> "Al día"
    else -> "Vacío"
  }
  val meta = buildList {
    add("${resumen.cantidadProductos} prod.")
    if (p.diasCredito > 0) add("Créd. ${p.diasCredito}d") else add("Contado")
  }.joinToString(" · ")

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpen)
      .padding(horizontal = 13.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(11.dp),
  ) {
    ProveedorLogoAvatar(
      nombre = p.nombre,
      logoRuta = p.logoRuta,
      size = 38.dp,
      cornerRadius = 8.dp,
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = p.nombre,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = meta,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Column(
      horizontalAlignment = Alignment.End,
      verticalArrangement = Arrangement.spacedBy(2.dp),
      modifier = Modifier.clickable(onClick = onQuickOrder),
    ) {
      StatusDotLabel(text = signalText, dotColor = signalDot)
      if (resumen.montoPendientePago > 0.0) {
        Text(
          text = PriceParser.formatCurrency(resumen.montoPendientePago),
          style = MaterialTheme.typography.labelSmall,
          color = if (resumen.tienePagosVencidos) ZeroStockRed else MaterialTheme.colorScheme.onSurfaceVariant,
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

private fun formatSyncFreshnessShort(lastSyncMillis: Long): String {
  val diffMin = ((System.currentTimeMillis() - lastSyncMillis) / 60_000L).coerceAtLeast(0L)
  return when {
    diffMin < 1L -> "<1m"
    diffMin < 60L -> "${diffMin}m"
    diffMin < 1440L -> "${diffMin / 60L}h"
    else -> "${diffMin / 1440L}d"
  }
}
