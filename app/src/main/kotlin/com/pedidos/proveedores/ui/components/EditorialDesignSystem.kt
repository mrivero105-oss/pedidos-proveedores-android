package com.pedidos.proveedores.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.data.local.AppThemeMode
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.ZeroStockRed

/**
 * Barra inferior fija y plana Industrial Pro (sin cápsula flotante ni glow):
 * 5 destinos claros: Resumen · Pedir · Pedidos · Compras · Ajustes.
 */
@Composable
fun IndustrialBottomNavBar(
  selectedTab: Int,
  orderBadgeCount: Int,
  criticalAlertsCount: Int,
  overduePaymentsCount: Int,
  settingsAttention: Boolean,
  onSelectTab: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surface)
      .navigationBarsPadding(),
  ) {
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(60.dp)
        .padding(horizontal = 4.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      NavTabItem(
        selected = selectedTab == 0,
        icon = Icons.Rounded.Dashboard,
        label = "Resumen",
        dotColor = if (criticalAlertsCount > 0) ZeroStockRed else null,
        onClick = { onSelectTab(0) },
        modifier = Modifier.weight(1f),
      )
      NavTabItem(
        selected = selectedTab == 1,
        icon = Icons.Rounded.ShoppingCartCheckout,
        label = "Pedir",
        badgeCount = orderBadgeCount,
        onClick = { onSelectTab(1) },
        modifier = Modifier.weight(1f),
      )
      NavTabItem(
        selected = selectedTab == 2,
        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
        label = "Pedidos",
        dotColor = if (overduePaymentsCount > 0) ZeroStockRed else null,
        onClick = { onSelectTab(2) },
        modifier = Modifier.weight(1f),
      )
      NavTabItem(
        selected = selectedTab == 3,
        icon = Icons.AutoMirrored.Rounded.CompareArrows,
        label = "Compras",
        onClick = { onSelectTab(3) },
        modifier = Modifier.weight(1f),
      )
      NavTabItem(
        selected = selectedTab == 4,
        icon = Icons.Rounded.Settings,
        label = "Ajustes",
        dotColor = if (settingsAttention) LowStockAmber else null,
        onClick = { onSelectTab(4) },
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun NavTabItem(
  selected: Boolean,
  icon: ImageVector,
  label: String,
  badgeCount: Int = 0,
  dotColor: Color? = null,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val fg = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
  val indicatorColor = MaterialTheme.colorScheme.primary

  Box(
    modifier = modifier
      .height(60.dp)
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    if (selected) {
      Box(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .width(28.dp)
          .height(2.dp)
          .background(indicatorColor),
      )
    }
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Box {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = fg,
          modifier = Modifier.size(20.dp),
        )
        if (badgeCount > 0) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.align(Alignment.TopEnd),
          ) {
            Text(
              text = if (badgeCount > 9) "9+" else badgeCount.toString(),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondary,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 4.dp),
            )
          }
        } else if (dotColor != null) {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .size(6.dp)
              .clip(CircleShape)
              .background(dotColor),
          )
        }
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = fg,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

/**
 * Superficie continua con borde fino de 1dp para listas tipo registro/ledger (cero sopa de tarjetas).
 */
@Composable
fun IndustrialSurfaceGroup(
  modifier: Modifier = Modifier,
  borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, borderColor),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(content = content)
  }
}

/**
 * Indicador de estado discreto: punto de 6dp + texto limpio (sin bloques saturados).
 */
@Composable
fun StatusDotLabel(
  text: String,
  dotColor: Color,
  textColor: Color = MaterialTheme.colorScheme.onSurface,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Box(
      modifier = Modifier
        .size(6.dp)
        .clip(CircleShape)
        .background(dotColor),
    )
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Medium,
      color = textColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * Encabezado de sección sobrio Industrial Pro.
 */
@Composable
fun EditorialSectionHeader(
  title: String,
  trailingText: String? = null,
  onTrailingClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title.uppercase(),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontWeight = FontWeight.SemiBold,
    )
    if (!trailingText.isNullOrBlank()) {
      if (onTrailingClick != null) {
        Text(
          text = trailingText,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Medium,
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onTrailingClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        )
      } else {
        Text(
          text = trailingText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/**
 * Etiqueta compacta neutra/tenue (compatibilidad con llamadas existentes).
 */
@Composable
fun EditorialPill(
  text: String,
  tint: Color,
  modifier: Modifier = Modifier,
  leadingDot: Boolean = true,
) {
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      if (leadingDot) {
        Box(
          modifier = Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(tint),
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * Tarjeta plana Industrial Pro (12dp, borde 1dp, sin sombra ni brillo).
 */
@Composable
fun EditorialCard(
  modifier: Modifier = Modifier,
  borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = RoundedCornerShape(12.dp)
  if (onClick != null) {
    Surface(
      onClick = onClick,
      shape = shape,
      color = containerColor,
      border = BorderStroke(1.dp, borderColor),
      modifier = modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
      )
    }
  } else {
    Surface(
      shape = shape,
      color = containerColor,
      border = BorderStroke(1.dp, borderColor),
      modifier = modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsBottomSheet(
  isaacPosStatusText: String,
  isaacPosHasError: Boolean,
  aiConfigured: Boolean,
  otaAvailableTag: String?,
  themeMode: AppThemeMode,
  remindersEnabled: Boolean = false,
  onToggleReminders: (Boolean) -> Unit = {},
  onSendTestReminder: () -> Unit = {},
  onOpenIsaacPos: () -> Unit,
  onOpenAiSettings: () -> Unit,
  onOpenBusinessProfile: () -> Unit,
  onOpenBackup: () -> Unit,
  onOpenOta: () -> Unit,
  onCycleTheme: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Herramientas",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
      IndustrialSurfaceGroup {
        ToolSheetRow(
          icon = Icons.Rounded.CloudSync,
          title = "Conexión Isaac POS",
          subtitle = isaacPosStatusText,
          dotColor = if (isaacPosHasError) ZeroStockRed else HealthyStockGreen,
          onClick = { onDismiss(); onOpenIsaacPos() },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ToolSheetRow(
          icon = Icons.Rounded.AutoAwesome,
          title = "IA Gemini Vision",
          subtitle = if (aiConfigured) "Configurada" else "Sin configurar",
          dotColor = if (aiConfigured) HealthyStockGreen else LowStockAmber,
          onClick = { onDismiss(); onOpenAiSettings() },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ToolSheetRow(
          icon = Icons.Rounded.Store,
          title = "Datos del negocio",
          subtitle = "Encabezado de OC PDF y WhatsApp",
          onClick = { onDismiss(); onOpenBusinessProfile() },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ToolSheetRow(
          icon = Icons.Rounded.Backup,
          title = "Respaldo y restauración",
          subtitle = "Exportar o restaurar archivo .zip",
          onClick = { onDismiss(); onOpenBackup() },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ToolSheetRow(
          icon = Icons.Rounded.SystemUpdate,
          title = "Actualizaciones OTA",
          subtitle = otaAvailableTag?.let { "Disponible $it" } ?: "Comprobar versión",
          dotColor = if (otaAvailableTag != null) HealthyStockGreen else null,
          onClick = { onDismiss(); onOpenOta() },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val themeIcon = when (themeMode) {
          AppThemeMode.DARK -> Icons.Rounded.DarkMode
          AppThemeMode.LIGHT -> Icons.Rounded.LightMode
          AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
        }
        ToolSheetRow(
          icon = themeIcon,
          title = "Apariencia",
          subtitle = themeMode.etiqueta,
          onClick = onCycleTheme,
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
            Text("8:00 AM · días de pedido y pagos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          if (remindersEnabled) {
            TextButton(onClick = onSendTestReminder) { Text("Probar") }
          }
          Switch(checked = remindersEnabled, onCheckedChange = onToggleReminders)
        }
      }
      Spacer(Modifier.height(4.dp))
    }
  }
}

@Composable
private fun ToolSheetRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  dotColor: Color? = null,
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
      Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (dotColor != null) {
      Box(
        modifier = Modifier
          .size(6.dp)
          .clip(CircleShape)
          .background(dotColor),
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
