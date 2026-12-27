package com.pedidos.proveedores.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs

// ============================================================================
// Isaac Orders v3.0 — Industrial Pro (Neutrales arquitectónicos + Petróleo sobrio)
// Regla 90 / 8 / 2: 90% neutrales, 8% contraste grafito/blanco, 2% acento Petróleo.
// Cero degradados violeta, cero brillos ("glows") y cero avatares arcoíris.
// ============================================================================

// Modo Claro: Alabastro limpio y grafito (referencia Square POS / Stripe / Linear)
val PrimaryLight = Color(0xFF0F766E)           // Petróleo sobrio (único acento)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFE6F4F1)  // Tinte petróleo sutil
val OnPrimaryContainerLight = Color(0xFF115E59)

val SecondaryLight = Color(0xFF111318)         // Tinta grafito (botones CTA principales)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFECEEF2)
val OnSecondaryContainerLight = Color(0xFF111318)

val TertiaryLight = Color(0xFF475569)          // Pizarra neutra
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFEFF1F4)
val OnTertiaryContainerLight = Color(0xFF1E293B)

val ErrorLight = Color(0xFFB91C1C)             // Rojo ladrillo sobrio
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFEECEC)
val OnErrorContainerLight = Color(0xFF7F1D1D)

val BackgroundLight = Color(0xFFF6F7F8)        // Alabastro mate
val SurfaceLight = Color(0xFFFFFFFF)           // Tarjeta/registro blanco limpio
val SurfaceVariantLight = Color(0xFFEFF1F4)    // Superficie sutil secundaria
val SurfaceContainerHighLight = Color(0xFFE6E9EE)
val OnSurfaceLight = Color(0xFF111318)         // Tinta grafito principal
val OnSurfaceVariantLight = Color(0xFF5F6673)  // Gris pizarra legible
val OutlineLight = Color(0xFFCBD0D9)           // Borde enfatizado
val OutlineVariantLight = Color(0xFFE2E5EA)    // Borde fino (hairline) 1dp

// Modo Oscuro: Grafito Mate (sin negro puro agresivo ni cajas moradas)
val PrimaryDark = Color(0xFF2DD4BF)            // Petróleo luminoso sobrio
val OnPrimaryDark = Color(0xFF042622)
val PrimaryContainerDark = Color(0xFF112625)   // Tinte petróleo profundo
val OnPrimaryContainerDark = Color(0xFFCCFBF1)

val SecondaryDark = Color(0xFFF2F3F5)          // Blanco mate (botones CTA principales)
val OnSecondaryDark = Color(0xFF0C0D10)
val SecondaryContainerDark = Color(0xFF1E2129)
val OnSecondaryContainerDark = Color(0xFFF2F3F5)

val TertiaryDark = Color(0xFF94A3B8)
val OnTertiaryDark = Color(0xFF0F172A)
val TertiaryContainerDark = Color(0xFF1A1D24)
val OnTertiaryContainerDark = Color(0xFFE2E8F0)

val ErrorDark = Color(0xFFF87171)              // Coral sobrio
val OnErrorDark = Color(0xFF3A0A0A)
val ErrorContainerDark = Color(0xFF2D1416)
val OnErrorContainerDark = Color(0xFFFEE2E2)

val BackgroundDark = Color(0xFF0C0D10)         // Grafito mate base
val SurfaceDark = Color(0xFF13151A)            // Superficie elevada limpia
val SurfaceVariantDark = Color(0xFF1A1D24)     // Mosaico interior sutil
val SurfaceContainerHighDark = Color(0xFF232730)
val OnSurfaceDark = Color(0xFFF2F3F5)          // Blanco nítido suave
val OnSurfaceVariantDark = Color(0xFF939AA7)   // Gris frío equilibrado
val OutlineDark = Color(0xFF323846)
val OutlineVariantDark = Color(0xFF232730)

// Tokens explícitos de compatibilidad y diseño plano Industrial Pro
val IndigoCore = Color(0xFF0F766E)
val DockSurfaceDark = Color(0xFF101216)
val DockSurfaceLight = Color(0xFFFFFFFF)
val DockBorderDark = Color(0xFF232730)
val DockBorderLight = Color(0xFFE2E5EA)

// Cabeceras planas (sin degradado violeta)
val HeroGradientStartLight = Color(0xFF111318)
val HeroGradientEndLight = Color(0xFF111318)
val HeroGradientStartDark = Color(0xFF13151A)
val HeroGradientEndDark = Color(0xFF13151A)

// Colores semánticos apagados (solo texto y puntos de estado, nunca carnaval)
val WhatsAppGreen = Color(0xFF15803D)
val WhatsAppGreenDark = Color(0xFF166534)
val PdfBadgeColor = Color(0xFF991B1B)
val ExcelBadgeColor = Color(0xFF0F766E)
val CsvBadgeColor = Color(0xFF334155)
val ImageBadgeColor = Color(0xFF475569)
val StatusDraftColor = Color(0xFF64748B)
val StatusSentColor = Color(0xFF0F766E)
val StatusReceivedColor = Color(0xFF15803D)
val LowStockAmber = Color(0xFFB45309)
val ZeroStockRed = Color(0xFFB91C1C)
val HealthyStockGreen = Color(0xFF15803D)

// Avatares neutros monocromáticos (cero arcoíris en listas de proveedores)
private val ProviderAvatarColors = listOf(
  Color(0xFF1E293B),
  Color(0xFF334155),
  Color(0xFF374151),
  Color(0xFF115E59),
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
