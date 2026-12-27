package com.pedidos.proveedores.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material.icons.rounded.Storefront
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.data.local.AppThemeMode
import com.pedidos.proveedores.ui.theme.DockBorderDark
import com.pedidos.proveedores.ui.theme.DockBorderLight
import com.pedidos.proveedores.ui.theme.DockSurfaceDark
import com.pedidos.proveedores.ui.theme.DockSurfaceLight
import com.pedidos.proveedores.ui.theme.HealthyStockGreen
import com.pedidos.proveedores.ui.theme.IndigoCore
import com.pedidos.proveedores.ui.theme.LowStockAmber
import com.pedidos.proveedores.ui.theme.ZeroStockRed

/**
 * Dock flotante en cápsula de Isaac Orders v2.0:
 * 4 pestañas principales (Inicio, Compras, Pedir, Pedidos) + botón circular índigo
 * de acción rápida (acceso directo a Alertas de Reposición cuando hay faltantes o a Nuevo Pedido).
 */
@Composable
fun FloatingCapsuleDock(
  selectedTab: Int,
  orderBadgeCount: Int,
  criticalAlertsCount: Int,
  overduePaymentsCount: Int,
  onSelectTab: (Int) -> Unit,
  onQuickAction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val dockBg = if (isDark) DockSurfaceDark else DockSurfaceLight
  val dockBorder = if (isDark) DockBorderDark else DockBorderLight

  Row(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      shape = CircleShape,
      color = dockBg,
      border = BorderStroke(1.dp, dockBorder),
      shadowElevation = if (isDark) 12.dp else 10.dp,
      modifier = Modifier.weight(1f),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        DockPillItem(
          selected = selectedTab == 0,
          icon = Icons.Rounded.Storefront,
          label = "Inicio",
          onClick = { onSelectTab(0) },
        )
        DockPillItem(
          selected = selectedTab == 1,
          icon = Icons.AutoMirrored.Rounded.CompareArrows,
          label = "Compras",
          onClick = { onSelectTab(1) },
        )
        DockPillItem(
          selected = selectedTab == 2,
          icon = Icons.Rounded.ShoppingCartCheckout,
          label = "Pedir",
          badgeCount = orderBadgeCount,
          onClick = { onSelectTab(2) },
        )
        DockPillItem(
          selected = selectedTab == 3,
          icon = Icons.AutoMirrored.Rounded.ReceiptLong,
          label = "Pedidos",
          showAlertDot = overduePaymentsCount > 0,
          onClick = { onSelectTab(3) },
        )
      }
    }

    // Botón circular flotante de acción rápida acoplado al dock
    val showAlertsQuickAction = criticalAlertsCount > 0 && selectedTab == 0
    Box {
      Surface(
        onClick = onQuickAction,
        shape = CircleShape,
        color = IndigoCore,
        contentColor = Color.White,
        shadowElevation = 10.dp,
        modifier = Modifier
          .size(54.dp)
          .shadow(
            elevation = if (isDark) 12.dp else 8.dp,
            shape = CircleShape,
            ambientColor = IndigoCore,
            spotColor = IndigoCore,
          ),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (showAlertsQuickAction) {
              Icons.Rounded.NotificationsActive
            } else {
              Icons.Rounded.ShoppingCartCheckout
            },
            contentDescription = if (showAlertsQuickAction) "Ver alertas de stock" else "Armar pedido",
            modifier = Modifier.size(22.dp),
          )
        }
      }
      if (showAlertsQuickAction) {
        Surface(
          shape = CircleShape,
          color = ZeroStockRed,
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.background),
          modifier = Modifier
            .align(Alignment.TopEnd),
        ) {
          Text(
            text = if (criticalAlertsCount > 99) "99+" else criticalAlertsCount.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun DockPillItem(
  selected: Boolean,
  icon: ImageVector,
  label: String,
  badgeCount: Int = 0,
  showAlertDot: Boolean = false,
  onClick: () -> Unit,
) {
  val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
  val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

  Box(
    modifier = Modifier
      .clip(CircleShape)
      .background(bg)
      .clickable(onClick = onClick)
      .padding(horizontal = if (selected) 13.dp else 11.dp, vertical = 9.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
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
            color = IndigoCore,
            modifier = Modifier.align(Alignment.TopEnd),
          ) {
            Text(
              text = if (badgeCount > 9) "9+" else badgeCount.toString(),
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 4.dp),
            )
          }
        } else if (showAlertDot) {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .size(7.dp)
              .clip(CircleShape)
              .background(ZeroStockRed),
          )
        }
      }
      AnimatedVisibility(
        visible = selected,
        enter = fadeIn() + expandHorizontally(),
        exit = fadeOut() + shrinkHorizontally(),
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = fg,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}

/**
 * Encabezado de sección editorial limpio en versalitas/mayúsculas suaves + acción opcional.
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
      fontWeight = FontWeight.Bold,
    )
    if (!trailingText.isNullOrBlank()) {
      if (onTrailingClick != null) {
        Text(
          text = trailingText,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onTrailingClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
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
 * Píldora de estado editorial translúcida.
 */
@Composable
fun EditorialPill(
  text: String,
  tint: Color,
  modifier: Modifier = Modifier,
  leadingDot: Boolean = false,
) {
  Surface(
    shape = CircleShape,
    color = tint.copy(alpha = 0.14f),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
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
        color = tint,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * Superficie editorial redondeada con borde capilar limpio.
 */
@Composable
fun EditorialCard(
  modifier: Modifier = Modifier,
  borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = RoundedCornerShape(22.dp)
  if (onClick != null) {
    Surface(
      onClick = onClick,
      shape = shape,
      color = containerColor,
      border = BorderStroke(1.dp, borderColor),
      modifier = modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
        modifier = Modifier.padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
      )
    }
  }
}

/**
 * Sheet unificado de Herramientas & Ajustes (reemplaza la barra superior saturada de iconos).
 */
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
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 18.dp)
        .padding(bottom = 22.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Herramientas y Ajustes",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "Configura Isaac POS, IA Gemini, perfil de negocio, respaldos y actualizaciones",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(6.dp))

      ToolSheetRow(
        icon = Icons.Rounded.CloudSync,
        iconTint = if (isaacPosHasError) ZeroStockRed else MaterialTheme.colorScheme.primary,
        title = "Conexión Isaac POS (Supabase)",
        subtitle = isaacPosStatusText,
        badgeText = if (isaacPosHasError) "Revisar" else null,
        badgeColor = ZeroStockRed,
        onClick = { onDismiss(); onOpenIsaacPos() },
      )
      ToolSheetRow(
        icon = Icons.Rounded.AutoAwesome,
        iconTint = if (aiConfigured) HealthyStockGreen else LowStockAmber,
        title = "IA Gemini Vision (Catálogos y Logos)",
        subtitle = if (aiConfigured) "API Key configurada y lista" else "Sin configurar — añade tu clave gratuita",
        badgeText = if (aiConfigured) "Activa" else "Pendiente",
        badgeColor = if (aiConfigured) HealthyStockGreen else LowStockAmber,
        onClick = { onDismiss(); onOpenAiSettings() },
      )
      ToolSheetRow(
        icon = Icons.Rounded.Store,
        iconTint = MaterialTheme.colorScheme.primary,
        title = "Datos de mi negocio (Orden de Compra PDF)",
        subtitle = "Razón social, RIF, dirección y teléfono de entrega",
        onClick = { onDismiss(); onOpenBusinessProfile() },
      )
      ToolSheetRow(
        icon = Icons.Rounded.Backup,
        iconTint = MaterialTheme.colorScheme.secondary,
        title = "Respaldo y Restauración (.zip)",
        subtitle = "Exporta o restaura SQLite, catálogos, fotos y ajustes",
        onClick = { onDismiss(); onOpenBackup() },
      )
      ToolSheetRow(
        icon = Icons.Rounded.SystemUpdate,
        iconTint = if (otaAvailableTag != null) HealthyStockGreen else MaterialTheme.colorScheme.onSurfaceVariant,
        title = "Actualizaciones OTA (GitHub)",
        subtitle = if (otaAvailableTag != null) "Nueva versión $otaAvailableTag disponible" else "Comprobar actualizaciones de Isaac Orders",
        badgeText = otaAvailableTag,
        badgeColor = HealthyStockGreen,
        onClick = { onDismiss(); onOpenOta() },
      )

      HorizontalDivider(
        modifier = Modifier.padding(vertical = 4.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
      )

      val themeIcon = when (themeMode) {
        AppThemeMode.DARK -> Icons.Rounded.DarkMode
        AppThemeMode.LIGHT -> Icons.Rounded.LightMode
        AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
      }
      val themeSubtitle = when (themeMode) {
        AppThemeMode.DARK -> "Oscuro OLED (#000000) activo · Toca para cambiar"
        AppThemeMode.LIGHT -> "Claro Marfil Editorial activo · Toca para cambiar"
        AppThemeMode.SYSTEM -> "Automático según Android · Toca para cambiar"
      }
      ToolSheetRow(
        icon = themeIcon,
        iconTint = MaterialTheme.colorScheme.primary,
        title = "Apariencia (${themeMode.etiqueta})",
        subtitle = themeSubtitle,
        onClick = onCycleTheme,
      )

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 13.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            modifier = Modifier.size(38.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Recordatorios diarios (8:00 AM)",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Días de pedido, vencimientos y agotados",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (remindersEnabled) {
            TextButton(onClick = onSendTestReminder) { Text("Probar") }
          }
          Switch(
            checked = remindersEnabled,
            onCheckedChange = onToggleReminders,
          )
        }
      }
    }
  }
}

@Composable
private fun ToolSheetRow(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subtitle: String,
  badgeText: String? = null,
  badgeColor: Color = IndigoCore,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 13.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = iconTint.copy(alpha = 0.14f),
        modifier = Modifier.size(38.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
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
      if (!badgeText.isNullOrBlank()) {
        EditorialPill(text = badgeText, tint = badgeColor)
      } else {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}
