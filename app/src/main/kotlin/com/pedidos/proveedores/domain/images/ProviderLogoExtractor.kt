package com.pedidos.proveedores.domain.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Base64
import com.pedidos.proveedores.data.local.AiSettings
import com.pedidos.proveedores.domain.parser.GeminiCatalogExtractor
import com.pedidos.proveedores.domain.parser.MlKitImageOcrExtractor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * Extrae automáticamente el logotipo del proveedor directamente desde el catálogo PDF o imágenes
 * que envía el promotor de ventas:
 *  1. Con Gemini Vision (si está configurada): detecta el bounding box exacto `box_2d` del logo.
 *  2. 100% Offline para PDF: extrae el objeto de imagen `PDImageXObject` mejor puntuado de las
 *     primeras páginas del PDF con PDFBox-Android (descartando fondos sólidos y líneas decorativas).
 *  3. Fallback visual offline: analiza la franja superior de la portada buscando el bloque gráfico
 *     del encabezado y recorta márgenes uniformes automáticamente.
 */
object ProviderLogoExtractor {

  private const val TARGET_MAX_DIM = 384

  suspend fun extractFromPdf(
    context: Context,
    proveedorId: Long,
    pdfFile: File,
    aiSettings: AiSettings,
    geminiExtractor: GeminiCatalogExtractor,
  ): String? = withContext(Dispatchers.IO) {
    if (!pdfFile.exists() || pdfFile.length() <= 0L) return@withContext null

    // 1. Vía Gemini Vision (máxima precisión sobre la portada / página 1)
    if (aiSettings.isConfigured) {
      val aiBitmap = runCatching {
        extractLogoViaGeminiFromPdf(pdfFile, aiSettings, geminiExtractor)
      }.getOrNull()
      if (aiBitmap != null) {
        return@withContext saveLogoBitmap(context, proveedorId, aiBitmap, isCandidate = true)
      }
    }

    // 2. Vía Offline PDFBox: imágenes embebidas reales en las primeras 2 páginas
    val embeddedBitmap = runCatching {
      extractBestEmbeddedLogoFromPdf(pdfFile)
    }.getOrNull()
    if (embeddedBitmap != null) {
      return@withContext saveLogoBitmap(context, proveedorId, embeddedBitmap, isCandidate = true)
    }

    // 3. Fallback visual offline: detectar bloque de encabezado en la franja superior de página 1
    val headerBitmap = runCatching {
      val page1 = renderPdfPage(pdfFile, pageIndex = 0, maxWidth = 960, maxHeight = 1400) ?: return@runCatching null
      try {
        extractHeaderRegionOffline(page1)
      } finally {
        page1.recycle()
      }
    }.getOrNull()

    headerBitmap?.let { saveLogoBitmap(context, proveedorId, it, isCandidate = true) }
  }

  suspend fun extractFromImageFile(
    context: Context,
    proveedorId: Long,
    imageFile: File,
    aiSettings: AiSettings,
    geminiExtractor: GeminiCatalogExtractor,
  ): String? = withContext(Dispatchers.IO) {
    if (!imageFile.exists() || imageFile.length() <= 0L) return@withContext null
    val bmp = MlKitImageOcrExtractor.decodeScaledBitmap(imageFile, maxDimension = 1200) ?: return@withContext null
    try {
      if (aiSettings.isConfigured) {
        val b64 = bitmapToJpegBase64(bmp, quality = 80)
        val box = runCatching {
          geminiExtractor.detectLogoBox(b64, aiSettings.geminiApiKey, aiSettings.geminiModel)
        }.getOrNull()
        if (box != null) {
          val cropped = cropAndTrim(bmp, box)
          if (cropped != null) {
            return@withContext saveLogoBitmap(context, proveedorId, cropped, isCandidate = true)
          }
        }
      }
      val offlineCrop = extractHeaderRegionOffline(bmp)
      offlineCrop?.let { saveLogoBitmap(context, proveedorId, it, isCandidate = true) }
    } finally {
      bmp.recycle()
    }
  }

  suspend fun saveManualLogoFromUri(
    context: Context,
    proveedorId: Long,
    uri: Uri,
  ): String? = withContext(Dispatchers.IO) {
    val dir = File(context.filesDir, "catalogos/prov_$proveedorId").apply { mkdirs() }
    val tempFile = File(context.cacheDir, "manual_logo_${System.currentTimeMillis()}.img")
    try {
      context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(tempFile).use { output -> input.copyTo(output) }
      } ?: return@withContext null
      val decoded = MlKitImageOcrExtractor.decodeScaledBitmap(tempFile, maxDimension = 800) ?: return@withContext null
      try {
        val trimmed = trimUniformMargins(decoded) ?: decoded
        val outFile = File(dir, "logo_${System.currentTimeMillis()}.png")
        writeNormalizedLogo(trimmed, outFile)
        if (trimmed !== decoded) trimmed.recycle()
        outFile.absolutePath
      } finally {
        decoded.recycle()
      }
    } finally {
      runCatching { tempFile.delete() }
    }
  }

  fun promoteCandidateToPermanentLogo(
    context: Context,
    proveedorId: Long,
    candidatePath: String,
  ): String? {
    val src = File(candidatePath)
    if (!src.exists() || src.length() <= 0L) return null
    val dir = File(context.filesDir, "catalogos/prov_$proveedorId").apply { mkdirs() }
    val dst = File(dir, "logo_${System.currentTimeMillis()}.png")
    return if (src.renameTo(dst)) {
      dst.absolutePath
    } else {
      runCatching {
        src.copyTo(dst, overwrite = true)
        src.delete()
        dst.absolutePath
      }.getOrNull()
    }
  }

  private suspend fun extractLogoViaGeminiFromPdf(
    pdfFile: File,
    aiSettings: AiSettings,
    geminiExtractor: GeminiCatalogExtractor,
  ): Bitmap? {
    val page1 = renderPdfPage(pdfFile, pageIndex = 0, maxWidth = 1000, maxHeight = 1500) ?: return null
    try {
      val b64 = bitmapToJpegBase64(page1, quality = 80)
      val box = geminiExtractor.detectLogoBox(
        jpegBase64 = b64,
        apiKey = aiSettings.geminiApiKey,
        model = aiSettings.geminiModel,
      ) ?: return null
      return cropAndTrim(page1, box)
    } finally {
      page1.recycle()
    }
  }

  private fun extractBestEmbeddedLogoFromPdf(pdfFile: File): Bitmap? {
    var bestScore = 0.0
    var bestBitmap: Bitmap? = null

    PDDocument.load(pdfFile).use { doc ->
      val pagesToInspect = minOf(doc.numberOfPages, 2)
      for (pageIdx in 0 until pagesToInspect) {
        val resources = doc.getPage(pageIdx).resources ?: continue
        val images = mutableListOf<PDImageXObject>()
        collectImagesFromResources(resources, images, depth = 0)

        for (imgObj in images) {
          val score = LogoBoxParser.scoreEmbeddedImageCandidate(
            width = imgObj.width,
            height = imgObj.height,
            pageIndex0Based = pageIdx,
          )
          if (score <= bestScore) continue
          val bmp = runCatching { imgObj.image }.getOrNull() ?: continue
          if (isVisuallyInterestingLogo(bmp)) {
            bestBitmap?.recycle()
            bestBitmap = bmp
            bestScore = score
          } else {
            bmp.recycle()
          }
        }
      }
    }

    val winner = bestBitmap ?: return null
    val trimmed = trimUniformMargins(winner)
    return if (trimmed != null && trimmed !== winner) {
      winner.recycle()
      trimmed
    } else {
      winner
    }
  }

  private fun collectImagesFromResources(
    resources: PDResources,
    out: MutableList<PDImageXObject>,
    depth: Int,
  ) {
    if (depth > 2 || out.size >= 24) return
    for (name in resources.xObjectNames) {
      val xObj = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
      when (xObj) {
        is PDImageXObject -> out.add(xObj)
        is PDFormXObject -> xObj.resources?.let { collectImagesFromResources(it, out, depth + 1) }
      }
      if (out.size >= 24) break
    }
  }

  private fun extractHeaderRegionOffline(pageBitmap: Bitmap): Bitmap? {
    val w = pageBitmap.width
    val h = pageBitmap.height
    if (w < 120 || h < 120) return null

    // Analizar franja superior (top 26%) buscando el bloque con mayor contenido visual (izquierda, centro o derecha)
    val bandH = (h * 0.26f).toInt().coerceIn(80, h)
    val bgColor = sampleBorderColor(pageBitmap, w, bandH)

    val candidates = listOf(
      intArrayOf(0, 0, (w * 0.48f).toInt(), bandH),
      intArrayOf((w * 0.24f).toInt(), 0, (w * 0.76f).toInt(), bandH),
      intArrayOf((w * 0.52f).toInt(), 0, w, bandH),
    )

    var bestRegion: Bitmap? = null
    var bestScore = 0.0

    for (rect in candidates) {
      val l = rect[0].coerceIn(0, w - 1)
      val t = rect[1].coerceIn(0, h - 1)
      val r = rect[2].coerceIn(l + 1, w)
      val b = rect[3].coerceIn(t + 1, h)
      val rw = r - l
      val rh = b - t
      if (rw < 40 || rh < 40) continue

      val sub = Bitmap.createBitmap(pageBitmap, l, t, rw, rh)
      val tight = trimAgainstColor(sub, bgColor)
      sub.recycle()
      if (tight == null) continue

      val ratio = tight.width.toDouble() / tight.height.toDouble()
      val nonBgScore = measureColorRichness(tight, bgColor)
      if (tight.width >= 48 && tight.height >= 36 && ratio in 0.45..4.2 && nonBgScore > bestScore) {
        bestRegion?.recycle()
        bestRegion = tight
        bestScore = nonBgScore
      } else {
        tight.recycle()
      }
    }

    return if (bestScore >= 12.0) bestRegion else {
      bestRegion?.recycle()
      null
    }
  }

  private fun cropAndTrim(source: Bitmap, box: NormalizedLogoBox): Bitmap? {
    val rect = box.toPixelRect(source.width, source.height, paddingFraction = 0.04f)
    if (rect.width < 24 || rect.height < 24) return null
    val rawCrop = Bitmap.createBitmap(source, rect.left, rect.top, rect.width, rect.height)
    val trimmed = trimUniformMargins(rawCrop)
    return if (trimmed != null && trimmed !== rawCrop) {
      rawCrop.recycle()
      trimmed
    } else {
      rawCrop
    }
  }

  private fun renderPdfPage(file: File, pageIndex: Int, maxWidth: Int, maxHeight: Int): Bitmap? {
    return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
      PdfRenderer(pfd).use { renderer ->
        if (pageIndex !in 0 until renderer.pageCount) return@use null
        renderer.openPage(pageIndex).use { page ->
          val safeW = page.width.coerceAtLeast(1)
          val safeH = page.height.coerceAtLeast(1)
          val scale = minOf(maxWidth.toFloat() / safeW, maxHeight.toFloat() / safeH)
          val targetW = (safeW * scale).toInt().coerceAtLeast(1)
          val targetH = (safeH * scale).toInt().coerceAtLeast(1)
          val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
          try {
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
          } catch (t: Throwable) {
            bmp.recycle()
            throw t
          }
        }
      }
    }
  }

  private fun saveLogoBitmap(
    context: Context,
    proveedorId: Long,
    bitmap: Bitmap,
    isCandidate: Boolean,
  ): String {
    val dir = File(context.filesDir, "catalogos/prov_$proveedorId").apply { mkdirs() }
    val prefix = if (isCandidate) "logo_cand_" else "logo_"
    val outFile = File(dir, "$prefix${System.currentTimeMillis()}.png")
    try {
      writeNormalizedLogo(bitmap, outFile)
      return outFile.absolutePath
    } finally {
      bitmap.recycle()
    }
  }

  private fun writeNormalizedLogo(bitmap: Bitmap, outFile: File) {
    val w = bitmap.width.coerceAtLeast(1)
    val h = bitmap.height.coerceAtLeast(1)
    val scale = minOf(1f, TARGET_MAX_DIM.toFloat() / maxOf(w, h))
    val targetW = (w * scale).toInt().coerceAtLeast(1)
    val targetH = (h * scale).toInt().coerceAtLeast(1)

    val scaled = if (targetW != w || targetH != h) {
      Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    } else {
      bitmap
    }
    try {
      // Garantizar configuración ARGB_8888 limpia al exportar a PNG
      val finalBmp = if (scaled.config != Bitmap.Config.ARGB_8888) {
        val copy = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        Canvas(copy).drawBitmap(scaled, 0f, 0f, null)
        copy
      } else {
        scaled
      }
      try {
        FileOutputStream(outFile).use { fos ->
          finalBmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
      } finally {
        if (finalBmp !== scaled) finalBmp.recycle()
      }
    } finally {
      if (scaled !== bitmap) scaled.recycle()
    }
  }

  private fun bitmapToJpegBase64(bitmap: Bitmap, quality: Int): String {
    val baos = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
    return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
  }

  private fun isVisuallyInterestingLogo(bmp: Bitmap): Boolean {
    val w = bmp.width
    val h = bmp.height
    if (w < 32 || h < 32) return false
    val bg = sampleBorderColor(bmp, w, h)
    val richness = measureColorRichness(bmp, bg)
    return richness >= 8.0
  }

  private fun sampleBorderColor(bmp: Bitmap, w: Int, h: Int): Int {
    val samples = listOf(
      bmp.getPixel(0, 0),
      bmp.getPixel(w - 1, 0),
      bmp.getPixel(0, h - 1),
      bmp.getPixel(w - 1, h - 1),
    )
    val avgA = samples.map { Color.alpha(it) }.average().toInt()
    if (avgA < 40) return Color.TRANSPARENT
    val avgR = samples.map { Color.red(it) }.average().toInt()
    val avgG = samples.map { Color.green(it) }.average().toInt()
    val avgB = samples.map { Color.blue(it) }.average().toInt()
    return Color.argb(255, avgR, avgG, avgB)
  }

  private fun measureColorRichness(bmp: Bitmap, bg: Int): Double {
    val w = bmp.width
    val h = bmp.height
    val stepX = (w / 32).coerceAtLeast(1)
    val stepY = (h / 32).coerceAtLeast(1)
    var total = 0
    var diffCount = 0
    var vividCount = 0
    var y = 0
    while (y < h) {
      var x = 0
      while (x < w) {
        val p = bmp.getPixel(x, y)
        total++
        if (!isCloseToBackground(p, bg)) {
          diffCount++
          val r = Color.red(p)
          val g = Color.green(p)
          val b = Color.blue(p)
          val chroma = maxOf(r, g, b) - minOf(r, g, b)
          if (chroma > 35) vividCount++
        }
        x += stepX
      }
      y += stepY
    }
    if (total == 0) return 0.0
    val nonBgPct = (diffCount.toDouble() / total) * 100.0
    if (nonBgPct < 3.0 || nonBgPct > 96.0) return 0.0
    val vividPct = (vividCount.toDouble() / total) * 100.0
    return nonBgPct * 0.5 + vividPct * 1.2
  }

  private fun trimUniformMargins(bmp: Bitmap): Bitmap? {
    val bg = sampleBorderColor(bmp, bmp.width, bmp.height)
    return trimAgainstColor(bmp, bg)
  }

  private fun trimAgainstColor(bmp: Bitmap, bg: Int): Bitmap? {
    val w = bmp.width
    val h = bmp.height
    val step = (maxOf(w, h) / 240).coerceAtLeast(1)
    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1

    var y = 0
    while (y < h) {
      var x = 0
      while (x < w) {
        if (!isCloseToBackground(bmp.getPixel(x, y), bg)) {
          if (x < minX) minX = x
          if (x > maxX) maxX = x
          if (y < minY) minY = y
          if (y > maxY) maxY = y
        }
        x += step
      }
      y += step
    }

    if (maxX <= minX || maxY <= minY) return null
    val pad = (maxOf(maxX - minX, maxY - minY) * 0.05f).toInt().coerceAtLeast(4)
    val left = (minX - pad).coerceIn(0, w - 1)
    val top = (minY - pad).coerceIn(0, h - 1)
    val right = (maxX + pad + 1).coerceIn(left + 1, w)
    val bottom = (maxY + pad + 1).coerceIn(top + 1, h)
    val cw = right - left
    val ch = bottom - top
    if (cw < 24 || ch < 24) return null
    if (cw >= w - 4 && ch >= h - 4) return Bitmap.createBitmap(bmp)
    return Bitmap.createBitmap(bmp, left, top, cw, ch)
  }

  private fun isCloseToBackground(pixel: Int, bg: Int): Boolean {
    val alpha = Color.alpha(pixel)
    if (bg == Color.TRANSPARENT) return alpha < 35
    if (alpha < 35) return true
    val dr = abs(Color.red(pixel) - Color.red(bg))
    val dg = abs(Color.green(pixel) - Color.green(bg))
    val db = abs(Color.blue(pixel) - Color.blue(bg))
    return dr + dg + db < 42
  }
}
