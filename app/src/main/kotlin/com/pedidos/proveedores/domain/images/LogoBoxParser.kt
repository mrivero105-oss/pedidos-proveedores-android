package com.pedidos.proveedores.domain.images

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

data class NormalizedLogoBox(
  val ymin: Int,
  val xmin: Int,
  val ymax: Int,
  val xmax: Int,
) {
  data class PixelRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
  ) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
  }

  fun toPixelRect(imageWidth: Int, imageHeight: Int, paddingFraction: Float = 0.04f): PixelRect {
    val rawLeft = (xmin / 1000f * imageWidth).roundToInt()
    val rawTop = (ymin / 1000f * imageHeight).roundToInt()
    val rawRight = (xmax / 1000f * imageWidth).roundToInt()
    val rawBottom = (ymax / 1000f * imageHeight).roundToInt()

    val boxW = (rawRight - rawLeft).coerceAtLeast(1)
    val boxH = (rawBottom - rawTop).coerceAtLeast(1)
    val padX = (boxW * paddingFraction).roundToInt()
    val padY = (boxH * paddingFraction).roundToInt()

    val left = (rawLeft - padX).coerceIn(0, (imageWidth - 1).coerceAtLeast(0))
    val top = (rawTop - padY).coerceIn(0, (imageHeight - 1).coerceAtLeast(0))
    val right = (rawRight + padX).coerceIn((left + 1).coerceAtMost(imageWidth), imageWidth)
    val bottom = (rawBottom + padY).coerceIn((top + 1).coerceAtMost(imageHeight), imageHeight)
    return PixelRect(left = left, top = top, right = right, bottom = bottom)
  }
}

@Serializable
private data class GeminiLogoDetectionDto(
  val found: Boolean = false,
  val box_2d: List<Int> = emptyList(),
)

/**
 * Lógica pura (testeable en JVM) para parsear cajas de logotipo devueltas por Gemini Vision
 * y puntuar imágenes incrustadas candidatas en documentos PDF.
 */
object LogoBoxParser {

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
  }

  fun parseGeminiLogoResponse(rawModelText: String): NormalizedLogoBox? {
    val cleaned = stripCodeFences(rawModelText).trim()
    if (cleaned.isEmpty()) return null
    val dto = runCatching { json.decodeFromString<GeminiLogoDetectionDto>(cleaned) }.getOrNull() ?: return null
    if (!dto.found || dto.box_2d.size != 4) return null

    val ymin = dto.box_2d[0].coerceIn(0, 1000)
    val xmin = dto.box_2d[1].coerceIn(0, 1000)
    val ymax = dto.box_2d[2].coerceIn(0, 1000)
    val xmax = dto.box_2d[3].coerceIn(0, 1000)

    val h = ymax - ymin
    val w = xmax - xmin
    if (w < 30 || h < 30) return null
    // Descartar si el modelo devolvió prácticamente la página entera como si fuera el logo
    val areaFraction = (w.toDouble() * h.toDouble()) / 1_000_000.0
    if (areaFraction > 0.80) return null

    return NormalizedLogoBox(ymin = ymin, xmin = xmin, ymax = ymax, xmax = xmax)
  }

  /**
   * Puntúa una imagen incrustada (PDImageXObject) como candidata a logotipo de proveedor.
   * Devuelve <= 0.0 si debe descartarse (muy pequeña, línea decorativa o fondo de página completa).
   */
  fun scoreEmbeddedImageCandidate(
    width: Int,
    height: Int,
    pageIndex0Based: Int,
  ): Double {
    if (width < 48 || height < 48) return -1.0
    val aspect = width.toDouble() / height.toDouble()
    if (aspect < 0.28 || aspect > 4.8) return -1.0
    // Descartar fondos de página completa de muy alta resolución (portada escaneada entera)
    if (width >= 1700 && height >= 2000) return -1.0
    if (width >= 2000 && height >= 1700) return -1.0

    var score = 40.0
    if (pageIndex0Based == 0) score += 30.0 else if (pageIndex0Based == 1) score += 10.0

    // Tamaño ideal típico de un logotipo vectorial/raster incrustado en catálogo
    val maxDim = maxOf(width, height)
    score += when {
      maxDim in 120..900 -> 25.0
      maxDim in 64..1400 -> 15.0
      else -> 5.0
    }

    // Relación de aspecto balanceada (cuadrada o logotipo horizontal clásico)
    score += when {
      aspect in 0.7..2.6 -> 20.0
      aspect in 0.45..3.5 -> 10.0
      else -> 2.0
    }

    return score
  }

  private fun stripCodeFences(raw: String): String {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("```")) return trimmed
    return trimmed
      .removePrefix("```json")
      .removePrefix("```JSON")
      .removePrefix("```")
      .trimStart()
      .removeSuffix("```")
      .trim()
  }
}
