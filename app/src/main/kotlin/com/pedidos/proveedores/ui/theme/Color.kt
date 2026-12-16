package com.pedidos.proveedores.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs

// ============================================================================
// Isaac Orders v2.0 — Editorial Warm Commerce × Carbón OLED & Índigo
// ============================================================================

// Modo Claro: Marfil Editorial Cálido (tipo Apple / Notion, cero fatiga visual)
val PrimaryLight = Color(0xFF4F46E5)           // Índigo editorial profundo
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFE8E7FE)  // Índigo suave translúcido
val OnPrimaryContainerLight = Color(0xFF312E81)

val SecondaryLight = Color(0xFF059669)         // Esmeralda comercial
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFD1FAE5)
val OnSecondaryContainerLight = Color(0xFF064E3B)

val TertiaryLight = Color(0xFFB45309)          // Terracota / Ámbar cálido
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFFEF3C7)
val OnTertiaryContainerLight = Color(0xFF78350F)

val ErrorLight = Color(0xFFDC2626)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFEE2E2)
val OnErrorContainerLight = Color(0xFF7F1D1D)

val BackgroundLight = Color(0xFFF6F4EF)        // Marfil cálido editorial
val SurfaceLight = Color(0xFFFFFFFF)           // Tarjeta blanco limpio
val SurfaceVariantLight = Color(0xFFEFECE5)    // Superficie secundaria cálida
val SurfaceContainerHighLight = Color(0xFFE6E1D6)
val OnSurfaceLight = Color(0xFF141418)         // Tinta carbón
val OnSurfaceVariantLight = Color(0xFF65635E)  // Gris piedra cálido
val OutlineLight = Color(0xFFD4CCC0)
val OutlineVariantLight = Color(0xFFE5DFD4)

// Modo Oscuro: Carbón Puro OLED (#000000) + Índigo/Violeta y Blanco Nítido
val PrimaryDark = Color(0xFF818CF8)            // Índigo luminoso
val OnPrimaryDark = Color(0xFF0B0B14)
val PrimaryContainerDark = Color(0xFF1D1D3B)   // Cápsula índigo profunda
val OnPrimaryContainerDark = Color(0xFFE0E7FF)

val SecondaryDark = Color(0xFF34D399)          // Esmeralda OLED
val OnSecondaryDark = Color(0xFF04261B)
val SecondaryContainerDark = Color(0xFF0B2B22)
val OnSecondaryContainerDark = Color(0xFFD1FAE5)

val TertiaryDark = Color(0xFFFBBF24)           // Ámbar OLED
val OnTertiaryDark = Color(0xFF3B1A02)
val TertiaryContainerDark = Color(0xFF352408)
val OnTertiaryContainerDark = Color(0xFFFEF3C7)

val ErrorDark = Color(0xFFFB7185)              // Coral carmesí nítido
val OnErrorDark = Color(0xFF3B0814)
val ErrorContainerDark = Color(0xFF3A111C)
val OnErrorContainerDark = Color(0xFFFFE4E6)

val BackgroundDark = Color(0xFF000000)         // OLED Negro Puro (#000000)
val SurfaceDark = Color(0xFF0E0E12)            // Carbón elevado
val SurfaceVariantDark = Color(0xFF16161E)     // Mosaico interior carbón
val SurfaceContainerHighDark = Color(0xFF1F1F2B)
val OnSurfaceDark = Color(0xFFFAFAFA)          // Blanco nítido
val OnSurfaceVariantDark = Color(0xFF9898A6)   // Gris frío legible
val OutlineDark = Color(0xFF2D2D3C)
val OutlineVariantDark = Color(0xFF1C1C26)

// Superficies del Dock Flotante y acentos Indigo sólidos
val IndigoCore = Color(0xFF6366F1)
val DockSurfaceDark = Color(0xE813131C)
val DockSurfaceLight = Color(0xF0FFFFFF)
val DockBorderDark = Color(0x26FFFFFF)
val DockBorderLight = Color(0x1C141418)

// Degradados Hero (armónicos con Índigo / OLED y Marfil)
val HeroGradientStartLight = Color(0xFF1E1B4B)
val HeroGradientEndLight = Color(0xFF4338CA)
val HeroGradientStartDark = Color(0xFF11111C)
val HeroGradientEndDark = Color(0xFF1E1B3A)

// Colores semánticos de dominio (proveedores y pedidos)
val WhatsAppGreen = Color(0xFF16A34A)
val WhatsAppGreenDark = Color(0xFF15803D)
val PdfBadgeColor = Color(0xFFE11D48)
val ExcelBadgeColor = Color(0xFF059669)
val CsvBadgeColor = Color(0xFF4F46E5)
val ImageBadgeColor = Color(0xFF7C3AED)
val StatusDraftColor = Color(0xFFD97706)
val StatusSentColor = Color(0xFF6366F1)
val StatusReceivedColor = Color(0xFF10B981)
val LowStockAmber = Color(0xFFF59E0B)
val ZeroStockRed = Color(0xFFEF4444)
val HealthyStockGreen = Color(0xFF10B981)

// Paleta de avatares por proveedor (6 tonos editoriales modernos)
private val ProviderAvatarColors = listOf(
  Color(0xFF6366F1), // Índigo
  Color(0xFF8B5CF6), // Violeta
  Color(0xFF0EA5E9), // Cian
  Color(0xFF059669), // Esmeralda
  Color(0xFFD97706), // Terracota Ámbar
  Color(0xFFE11D48), // Carmesí
)

fun providerAvatarColor(name: String): Color {
  val idx = abs(name.trim().lowercase().hashCode()) % ProviderAvatarColors.size
  return ProviderAvatarColors[idx]
}

fun providerInitials(name: String): String {
  val words = name.trim()
    .split(Regex("\\s+"))
    .filter { it.isNotBlank() && it.lowercase() !in setOf("de", "del", "la", "las", "los", "y", "c.a", "c.a.", "s.a", "s.a.") }
  return when {
    words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase()
    words.size == 1 -> words[0].take(2).uppercase()
    else -> "PR"
  }
}
