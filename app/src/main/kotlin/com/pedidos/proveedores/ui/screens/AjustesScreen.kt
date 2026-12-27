package com.pedidos.proveedores.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.BuildConfig
import com.pedidos.proveedores.data.local.AppThemeMode
import com.pedidos.proveedores.domain.model.SyncHeartbeat
import com.pedidos.proveedores.ui.components.EditorialSectionHeader
import com.pedidos.proveedores.ui.components.IndustrialSurfaceGroup
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.JetBrainsMonoFamily
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.ZeroStockRed

/**
 * 5.ª pestaña dedicada Industrial Pro: centraliza configuración, sincronización,
 * alertas, IA, negocio, respaldos y actualizaciones sin esconderlas en un menú hamburguesa.
 */
@Composable
fun AjustesScreen(
  isaacPosSyncedCount: Int,
  isaacPosLastSyncMillis: Long?,
  isaacPosSyncError: String?,
  syncHeartbeat: SyncHeartbeat?,
  criticalAlertsCount: Int,
  outOfStockCount: Int,
  aiConfigured: Boolean,
  businessProfileConfigured: Boolean,
  businessName: String,
  remindersEnabled: Boolean,
  themeMode: AppThemeMode,
  otaAvailableTag: String?,
  onOpenIsaacPos: () -> Unit,
  onOpenStockAlerts: (onlyOutOfStock: Boolean) -> Unit,
  onOpenAiSettings: () -> Unit,
  onOpenBusinessProfile: () -> Unit,
  onToggleReminders: (Boolean) -> Unit,
  onSendTestReminder: () -> Unit,
  onOpenBackup: () -> Unit,
  onCycleTheme: () -> Unit,
  onOpenOta: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val posStatusSubtitle = when {
    !isaacPosSyncError.isNullOrBlank() -> "Error: ${isaacPosSyncError.take(60)}"
    syncHeartbeat != null && syncHeartbeat.status.equals("error", ignoreCase = true) ->
      "PC reportó error · ${syncHeartbeat.message.take(40)}"
    syncHeartbeat != null && syncHeartbeat.lastRunAtMillis > 0L -> {
      val ageMin = ((System.currentTimeMillis() - syncHeartbeat.lastRunAtMillis) / 60_000L).coerceAtLeast(0L)
      "PC activo hace ${if (ageMin <= 1L) "<1m" else "${ageMin}m"} · ${syncHeartbeat.productsSynced} prod."
    }
    isaacPosLastSyncMillis != null -> "Sincronizado · $isaacPosSyncedCount prod."
    else -> "Sin configurar"
  }
  val posDot = when {
    !isaacPosSyncError.isNullOrBlank() -> ZeroStockRed
    syncHeartbeat != null && syncHeartbeat.status.equals("error", ignoreCase = true) -> ZeroStockRed
    syncHeartbeat != null && ((System.currentTimeMillis() - syncHeartbeat.lastRunAtMillis) / 60_000L) > 30L -> LowStockAmber
    isaacPosLastSyncMillis != null || isaacPosSyncedCount > 0 -> HealthyStockGreen
    else -> LowStockAmber
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Ajustes",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Centro de control de Isaac Orders",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EditorialSectionHeader("Sincronización e inventario")
        IndustrialSurfaceGroup {
          SettingsRow(
            icon = Icons.Rounded.CloudSync,
            title = "Conexión Isaac POS (Supabase)",
            subtitle = posStatusSubtitle,
            statusDot = posDot,
            onClick = onOpenIsaacPos,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          SettingsRow(
            icon = Icons.Rounded.ErrorOutline,
            title = "Alertas de reposición",
            subtitle = if (criticalAlertsCount > 0) "$outOfStockCount agotados · $criticalAlertsCount total bajo mínimo" else "Sin alertas de stock",
            statusDot = when {
              outOfStockCount > 0 -> ZeroStockRed
              criticalAlertsCount > 0 -> LowStockAmber
              else -> HealthyStockGreen
            },
            onClick = { onOpenStockAlerts(false) },
          )
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EditorialSectionHeader("Inteligencia y documentos")
        IndustrialSurfaceGroup {
          SettingsRow(
            icon = Icons.Rounded.AutoAwesome,
            title = "IA Gemini Vision",
            subtitle = if (aiConfigured) "Activa para catálogos, logos y facturas" else "Pendiente de clave API gratuita",
            statusDot = if (aiConfigured) HealthyStockGreen else LowStockAmber,
            onClick = onOpenAiSettings,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          SettingsRow(
            icon = Icons.Rounded.Store,
            title = "Datos de mi negocio",
            subtitle = if (businessProfileConfigured) businessName else "Razón social, RIF y dirección para OC PDF",
            onClick = onOpenBusinessProfile,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.NotificationsActive,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(19.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text("Recordatorios diarios", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "8:00 AM · días de pedido, vencidos y agotados",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (remindersEnabled) {
              TextButton(
                onClick = onSendTestReminder,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
              ) { Text("Probar") }
            }
            Switch(
              checked = remindersEnabled,
              onCheckedChange = onToggleReminders,
            )
          }
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EditorialSectionHeader("Sistema y respaldo")
        IndustrialSurfaceGroup {
          SettingsRow(
            icon = Icons.Rounded.Backup,
            title = "Respaldo y restauración (.zip)",
            subtitle = "SQLite, catálogos, fotos y ajustes",
            onClick = onOpenBackup,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          val themeIcon = when (themeMode) {
            AppThemeMode.DARK -> Icons.Rounded.DarkMode
            AppThemeMode.LIGHT -> Icons.Rounded.LightMode
            AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
          }
          SettingsRow(
            icon = themeIcon,
            title = "Apariencia",
            subtitle = when (themeMode) {
              AppThemeMode.LIGHT -> "Claro Alabastro (toca para cambiar)"
              AppThemeMode.DARK -> "Oscuro Grafito (toca para cambiar)"
              AppThemeMode.SYSTEM -> "Automático según Android"
            },
            trailingText = themeMode.etiqueta,
            onClick = onCycleTheme,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          SettingsRow(
            icon = Icons.Rounded.SystemUpdate,
            title = "Actualizaciones OTA",
            subtitle = otaAvailableTag?.let { "Nueva versión $it lista para descargar" } ?: "Instalada v${BuildConfig.VERSION_NAME}",
            statusDot = if (otaAvailableTag != null) HealthyStockGreen else null,
            trailingText = otaAvailableTag ?: "v${BuildConfig.VERSION_NAME}",
            useMonoTrailing = true,
            onClick = onOpenOta,
          )
        }
      }
    }

    item {
      Text(
        text = "Isaac Orders · v${BuildConfig.VERSION_NAME}",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
    }
  }
}

@Composable
private fun SettingsRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  statusDot: Color? = null,
  trailingText: String? = null,
  useMonoTrailing: Boolean = false,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(19.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (statusDot != null) {
      Box(
        modifier = Modifier
          .size(6.dp)
          .clip(CircleShape)
          .background(statusDot),
      )
    }
    if (!trailingText.isNullOrBlank()) {
      Text(
        text = trailingText,
        style = if (useMonoTrailing) {
          MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
        } else {
          MaterialTheme.typography.labelSmall
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
  }
}
