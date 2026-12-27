package com.pedidos.proveedores.domain.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.pedidos.proveedores.data.local.AiSettings
import com.pedidos.proveedores.domain.images.NormalizedLogoBox
import com.pedidos.proveedores.domain.images.ProviderLogoExtractor
import com.pedidos.proveedores.domain.model.CatalogoArchivo
import com.pedidos.proveedores.domain.model.CatalogoFormato
import com.pedidos.proveedores.domain.model.InvoiceAuditResult
import com.pedidos.proveedores.domain.model.ResultadoImportacion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class CatalogImporter(
  private val context: Context,
  private val geminiExtractor: GeminiCatalogExtractor = GeminiCatalogExtractor(),
) {

  suspend fun importFromUri(
    proveedorId: Long,
    uri: Uri,
    aiSettings: AiSettings = AiSettings(),
    providerAlreadyHasLogo: Boolean = false,
    onProgress: (current: Int, total: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): ResultadoImportacion =
    withContext(Dispatchers.IO) {
      val displayName = resolveDisplayName(uri)
      val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()
      val formato = detectFormat(displayName, mimeType)

      if (formato == CatalogoFormato.IMAGEN) {
        return@withContext importImagesFromUris(
          proveedorId = proveedorId,
          uris = listOf(uri),
          aiSettings = aiSettings,
          providerAlreadyHasLogo = providerAlreadyHasLogo,
          onProgress = onProgress,
        )
      }

      val dir = File(context.filesDir, "catalogos/prov_$proveedorId").apply { mkdirs() }
      val safeName = sanitizeFileName(displayName)
      val targetFile = File(dir, "${System.currentTimeMillis()}_$safeName")

      context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(targetFile).use { output ->
          input.copyTo(output)
        }
      } ?: error("No se pudo abrir el archivo seleccionado.")

      when (formato) {
        CatalogoFormato.PDF -> {
          val offline = parsePdfOffline(proveedorId, targetFile, displayName, onProgress)
          val offlineHasPrices = offline.productos.any { it.precio != null }
          val shouldEscalateToAi = aiSettings.isConfigured &&
            (offline.productos.size < 2 || (!offlineHasPrices && offline.monedaSugerida != null))
          val chosen = if (shouldEscalateToAi) {
            onProgress(
              0,
              1,
              if (offline.productos.size < 2) "PDF visual detectado; leyendo productos y costos con IA Gemini..."
              else "Detectando costos del catálogo PDF con IA Gemini...",
            )
            val aiAttempt = runCatching {
              extractPdfWithGemini(
                proveedorId = proveedorId,
                pdfFile = targetFile,
                displayName = displayName,
                apiKey = aiSettings.geminiApiKey,
                model = aiSettings.geminiModel,
                skipLogoExtraction = providerAlreadyHasLogo,
                onProgress = onProgress,
              )
            }
            if (aiAttempt.isSuccess) {
              val aiRes = aiAttempt.getOrThrow()
              val aiHasPrices = aiRes.productos.any { it.precio != null }
              if (aiRes.productos.isNotEmpty() && (offline.productos.size < 2 || aiHasPrices)) {
                aiRes.copy(
                  monedaSugerida = aiRes.monedaSugerida ?: offline.monedaSugerida,
                  modoIvaSugerido = aiRes.modoIvaSugerido ?: offline.modoIvaSugerido,
                )
              } else {
                offline
              }
            } else {
              offline
            }
          } else {
            offline
          }
          if (chosen.logoCandidatoRuta != null || providerAlreadyHasLogo) {
            chosen
          } else {
            onProgress(1, 1, "Detectando logo del proveedor en la portada...")
            val logoPath = runCatching {
              ProviderLogoExtractor.extractFromPdf(
                context = context,
                proveedorId = proveedorId,
                pdfFile = targetFile,
                aiSettings = aiSettings,
                geminiExtractor = geminiExtractor,
              )
            }.getOrNull()
            chosen.copy(logoCandidatoRuta = logoPath)
          }
        }
        CatalogoFormato.XLSX -> parseExcel(targetFile, displayName)
        CatalogoFormato.CSV -> parseCsv(targetFile, displayName)
        CatalogoFormato.TEXTO -> {
          val rawText = runCatching { targetFile.readText(Charsets.UTF_8) }.getOrDefault("")
          parsePlainTextInternal(
            targetFile = targetFile,
            displayName = displayName,
            rawText = rawText,
            aiSettings = aiSettings,
            onProgress = onProgress,
          )
        }
        CatalogoFormato.IMAGEN -> error("Formato imagen gestionado arriba")
      }
    }

  suspend fun importFromPlainText(
    proveedorId: Long,
    rawText: String,
    displayName: String = "",
    aiSettings: AiSettings = AiSettings(),
    onProgress: (current: Int, total: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): ResultadoImportacion = withContext(Dispatchers.IO) {
    require(rawText.isNotBlank()) { "El mensaje de texto está vacío." }
    val stamp = System.currentTimeMillis()
    val finalTitle = displayName.trim().ifBlank {
      val dateTag = java.text.SimpleDateFormat("dd-MM HH.mm", java.util.Locale.US).format(java.util.Date(stamp))
      "Lista WhatsApp $dateTag.txt"
    }
    val dir = File(context.filesDir, "catalogos/prov_$proveedorId").apply { mkdirs() }
    val safeName = sanitizeFileName(finalTitle).let { if (it.endsWith(".txt", true)) it else "$it.txt" }
    val targetFile = File(dir, "${stamp}_$safeName")
    targetFile.writeText(rawText.trim(), Charsets.UTF_8)

    parsePlainTextInternal(
      targetFile = targetFile,
      displayName = finalTitle,
      rawText = rawText,
      aiSettings = aiSettings,
      onProgress = onProgress,
    )
  }

  suspend fun extractTextWithGemini(
    rawText: String,
    displayName: String,
    savedFilePath: String,
    apiKey: String,
    model: String,
    onProgress: (current: Int, total: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): ResultadoImportacion = withContext(Dispatchers.IO) {
    val offlineHints = WhatsAppCatalogTextParser.parse(rawText)
    val aiRes = geminiExtractor.extractFromPlainText(
      rawText = rawText,
      apiKey = apiKey,
      model = model,
      onProgress = onProgress,
    )
    ResultadoImportacion(
      formato = CatalogoFormato.TEXTO,
      nombreArchivo = displayName,
      rutaLocal = savedFilePath,
      productos = aiRes.productos,
      advertencia = aiRes.advertencia,
      metodoExtraccion = "IA Gemini ($model)",
      monedaSugerida = offlineHints.monedaSugerida,
      modoIvaSugerido = offlineHints.modoIvaSugerido,
      textoOriginal = rawText,
    )
  }

  private suspend fun parsePlainTextInternal(
    targetFile: File,
    displayName: String,
    rawText: String,
    aiSettings: AiSettings,
    onProgress: (current: Int, total: Int, statusText: String) -> Unit,
  ): ResultadoImportacion {
    onProgress(1, 1, "Extrayendo precios de lista de texto...")
    val offline = WhatsAppCatalogTextParser.parse(rawText)
    if (offline.productos.isEmpty() && aiSettings.isConfigured) {
      val aiAttempt = runCatching {
        extractTextWithGemini(
          rawText = rawText,
          displayName = displayName,
          savedFilePath = targetFile.absolutePath,
          apiKey = aiSettings.geminiApiKey,
          model = aiSettings.geminiModel,
          onProgress = onProgress,
        )
      }
      if (aiAttempt.isSuccess && aiAttempt.getOrThrow().productos.isNotEmpty()) {
        return aiAttempt.getOrThrow()
      }
    }

    val warning = when {
      offline.productos.isEmpty() ->
        "No se detectaron líneas con producto y precio en modo offline. Pulsa \"Mejorar con IA\" o revisa el formato del texto."
      else -> null
    }
    return ResultadoImportacion(
      formato = CatalogoFormato.TEXTO,
      nombreArchivo = displayName,
      rutaLocal = targetFile.absolutePath,
      productos = offline.productos,
      advertencia = warning,
      metodoExtraccion = "Lista WhatsApp (offline)",
      monedaSugerida = offline.monedaSugerida,
      modoIvaSugerido = offline.modoIvaSugerido,
      textoOriginal = rawText,
    )
  }

  suspend fun importImagesFromUris(
    proveedorId: Long,
    uris: List<Uri>,
    aiSettings: AiSettings = AiSettings(),
    providerAlreadyHasLogo: Boolean = false,
    onProgress: (current: Int, total: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): ResultadoImportacion = withContext(Dispatchers.IO) {
    require(uris.isNotEmpty()) { "Selecciona al menos una imagen." }

    val batchStamp = System.currentTimeMillis()
    val imgDir = File(context.filesDir, "catalogos/prov_$proveedorId/imgs_$batchStamp")
    val thumbsDir = File(context.filesDir, "catalogos/prov_$proveedorId/thumbs_$batchStamp")

    val savedPairs = mutableListOf<Triple<String, MlKitImageOcrExtractor.SavedImagePair, Int>>()
    uris.forEachIndexed { idx, uri ->
      onProgress(idx + 1, uris.size, "Preparando imagen ${idx + 1} de ${uris.size}...")
      val name = resolveDisplayName(uri)
      val pair = MlKitImageOcrExtractor.saveImageAndThumbnail(
        context = context,
        uri = uri,
        targetDir = imgDir,
        thumbsDir = thumbsDir,
        filePrefix = "img_${idx + 1}",
      )
      savedPairs.add(Triple(name, pair, idx + 1))
    }

    val displayName = if (savedPairs.size == 1) {
      savedPairs.first().first
    } else {
      "Catálogo en imágenes (${savedPairs.size} fotos)"
    }
    val fullImagePaths = savedPairs.map { it.second.fullImageFile.absolutePath }
    val thumbByPage = savedPairs.associate { it.third to it.second.thumbFile.absolutePath }

    // Si la IA gratuita Gemini está configurada, priorizar lectura visual con Gemini (con fallback offline ML Kit si falla)
    if (aiSettings.isConfigured) {
      val aiAttempt = runCatching {
        geminiExtractor.extractFromImageFiles(
          imageFiles = savedPairs.map { it.second.fullImageFile },
          apiKey = aiSettings.geminiApiKey,
          model = aiSettings.geminiModel,
          onProgress = onProgress,
        )
      }
      if (aiAttempt.isSuccess) {
        val aiRes = aiAttempt.getOrThrow()
        if (aiRes.productos.isNotEmpty()) {
          val cropsDir = File(context.filesDir, "catalogos/prov_$proveedorId/crops_$batchStamp")
          val fullByPage = savedPairs.associate { it.third to it.second.fullImageFile }
          val enriched = aiRes.productos.map { item ->
            val box = aiRes.metadataByTempId[item.tempId]?.fotoBox2d
            val cropped = if (box != null) {
              val srcFile = item.paginaPdf?.let { fullByPage[it] } ?: fullByPage[1]
              srcFile?.let { cropImageBoxToFile(it, box, cropsDir, "crop_${item.tempId}") }
            } else null
            val thumb = cropped ?: item.paginaPdf?.let { thumbByPage[it] } ?: thumbByPage[1]
            item.copy(imagenRuta = thumb)
          }
          val logoPath = if (providerAlreadyHasLogo) null else runCatching {
            ProviderLogoExtractor.extractFromImageFile(
              context = context,
              proveedorId = proveedorId,
              imageFile = savedPairs.first().second.fullImageFile,
              aiSettings = aiSettings,
              geminiExtractor = geminiExtractor,
            )
          }.getOrNull()
          return@withContext ResultadoImportacion(
            formato = CatalogoFormato.IMAGEN,
            nombreArchivo = displayName,
            rutaLocal = fullImagePaths.first(),
            rutasImagenesFuente = fullImagePaths,
            productos = enriched,
            advertencia = aiRes.advertencia,
            metodoExtraccion = "IA Gemini (${aiSettings.geminiModel})",
            monedaSugerida = aiRes.monedaSugerida,
            modoIvaSugerido = aiRes.modoIvaSugerido,
            logoCandidatoRuta = logoPath,
          )
        }
      }
    }

    // Modo offline con Google ML Kit Text Recognition (0 internet, 0 API key)
    val ocrPages = mutableListOf<ImageOcrPage>()
    savedPairs.forEach { (name, pair, pageIdx) ->
      onProgress(pageIdx, savedPairs.size, "Leyendo texto de imagen $pageIdx de ${savedPairs.size} (OCR offline)...")
      val ocrPage = MlKitImageOcrExtractor.recognizePage(
        imageFile = pair.fullImageFile,
        thumbFile = pair.thumbFile,
        index1Based = pageIdx,
        displayName = name,
      )
      ocrPages.add(ocrPage)
    }

    val productos = ImageCatalogTextMapper.mapOcrPages(ocrPages)
    val hint = if (!aiSettings.isConfigured) {
      "Extraído en modo OCR offline. Si alguna imagen tiene precios en etiquetas o diseño complejo, activa \"IA Gemini\" gratis para máxima precisión visual."
    } else {
      null
    }

    val logoPath = if (providerAlreadyHasLogo) null else runCatching {
      ProviderLogoExtractor.extractFromImageFile(
        context = context,
        proveedorId = proveedorId,
        imageFile = savedPairs.first().second.fullImageFile,
        aiSettings = aiSettings,
        geminiExtractor = geminiExtractor,
      )
    }.getOrNull()

    ResultadoImportacion(
      formato = CatalogoFormato.IMAGEN,
      nombreArchivo = displayName,
      rutaLocal = fullImagePaths.first(),
      rutasImagenesFuente = fullImagePaths,
      productos = productos,
      advertencia = hint,
      metodoExtraccion = "OCR Imágenes (offline)",
      logoCandidatoRuta = logoPath,
    )
  }

  suspend fun extractPdfWithGemini(
    proveedorId: Long,
    pdfFile: File,
    displayName: String,
    apiKey: String,
    model: String,
    skipLogoExtraction: Boolean = false,
    onProgress: (currentPage: Int, totalPages: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): ResultadoImportacion = withContext(Dispatchers.IO) {
    val result = geminiExtractor.extractFromPdf(
      pdfFile = pdfFile,
      apiKey = apiKey,
      model = model,
      onProgress = onProgress,
    )

    val thumbsDir = File(context.filesDir, "catalogos/prov_$proveedorId/thumbs_${pdfFile.nameWithoutExtension}")
    val cropsDir = File(context.filesDir, "catalogos/prov_$proveedorId/crops_${pdfFile.nameWithoutExtension}")
    val pagesNeeded = result.productos.mapNotNull { it.paginaPdf }.toSet()
    val thumbsByPage = SpatialPdfBoxExtractor.renderPageThumbnails(pdfFile, thumbsDir, pagesNeeded)
    val boxesByPage = result.productos.mapNotNull { item ->
      val box = result.metadataByTempId[item.tempId]?.fotoBox2d
      val pg = item.paginaPdf
      if (box != null && pg != null) Triple(pg, item.tempId, box) else null
    }.groupBy { it.first }

    val croppedByTempId = mutableMapOf<Int, String>()
    if (boxesByPage.isNotEmpty()) {
      runCatching {
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
          PdfRenderer(pfd).use { renderer ->
            for ((pageNum, entries) in boxesByPage) {
              val idx = pageNum - 1
              if (idx !in 0 until renderer.pageCount) continue
              renderer.openPage(idx).use { page ->
                val scale = minOf(1200f / page.width.coerceAtLeast(1), 1700f / page.height.coerceAtLeast(1))
                val bmp = Bitmap.createBitmap(
                  (page.width * scale).toInt().coerceAtLeast(1),
                  (page.height * scale).toInt().coerceAtLeast(1),
                  Bitmap.Config.ARGB_8888,
                )
                try {
                  bmp.eraseColor(Color.WHITE)
                  page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                  cropsDir.mkdirs()
                  for ((_, tempId, box) in entries) {
                    saveCroppedBox(bmp, box, File(cropsDir, "crop_${tempId}.jpg"))?.let {
                      croppedByTempId[tempId] = it
                    }
                  }
                } finally {
                  bmp.recycle()
                }
              }
            }
          }
        }
      }
    }

    val enriched = result.productos.map { item ->
      val thumb = croppedByTempId[item.tempId] ?: item.paginaPdf?.let { thumbsByPage[it] }
      item.copy(imagenRuta = thumb)
    }

    val logoPath = if (skipLogoExtraction) null else runCatching {
      ProviderLogoExtractor.extractFromPdf(
        context = context,
        proveedorId = proveedorId,
        pdfFile = pdfFile,
        aiSettings = AiSettings(geminiApiKey = apiKey, geminiModel = model),
        geminiExtractor = geminiExtractor,
      )
    }.getOrNull()

    ResultadoImportacion(
      formato = CatalogoFormato.PDF,
      nombreArchivo = displayName,
      rutaLocal = pdfFile.absolutePath,
      productos = enriched,
      advertencia = result.advertencia,
      metodoExtraccion = "IA Gemini ($model)",
      monedaSugerida = result.monedaSugerida,
      modoIvaSugerido = result.modoIvaSugerido,
      logoCandidatoRuta = logoPath,
    )
  }

  /**
   * Audita una factura o nota de entrega (URI de cámara, galería o PDF) devolviendo
   * cantidades y costos detectados mediante Gemini Vision o fallback OCR offline ML Kit.
   */
  suspend fun auditInvoiceFromUri(
    uri: Uri,
    aiSettings: AiSettings,
  ): Result<InvoiceAuditResult> = withContext(Dispatchers.IO) {
    runCatching {
      val name = resolveDisplayName(uri)
      val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
      val isPdf = name.endsWith(".pdf", true) || mime.contains("pdf")
      val cacheDir = File(context.cacheDir, "invoice_captures").apply { mkdirs() }
      val ext = if (isPdf) "pdf" else "jpg"
      val tmpFile = File(cacheDir, "fact_${System.currentTimeMillis()}.$ext")
      context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(tmpFile).use { output -> input.copyTo(output) }
      } ?: error("No se pudo abrir la factura seleccionada.")

      try {
        if (aiSettings.isConfigured) {
          val aiAttempt = geminiExtractor.auditInvoiceFile(
            file = tmpFile,
            isPdf = isPdf,
            apiKey = aiSettings.geminiApiKey,
            model = aiSettings.geminiModel,
          )
          if (aiAttempt.isSuccess && aiAttempt.getOrThrow().lineas.isNotEmpty()) {
            return@runCatching aiAttempt.getOrThrow()
          }
        }
        // Fallback OCR offline con ML Kit (1 página si es PDF o imagen directa)
        val ocrText = if (isPdf) {
          val tmpImg = File(cacheDir, "fact_ocr_${System.currentTimeMillis()}.jpg")
          try {
            ParcelFileDescriptor.open(tmpFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
              PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount > 0) {
                  renderer.openPage(0).use { page ->
                    val scale = minOf(1500f / page.width.coerceAtLeast(1), 2100f / page.height.coerceAtLeast(1))
                    val bmp = Bitmap.createBitmap(
                      (page.width * scale).toInt().coerceAtLeast(1),
                      (page.height * scale).toInt().coerceAtLeast(1),
                      Bitmap.Config.ARGB_8888,
                    )
                    try {
                      bmp.eraseColor(Color.WHITE)
                      page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                      FileOutputStream(tmpImg).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    } finally {
                      bmp.recycle()
                    }
                  }
                }
              }
            }
            if (tmpImg.exists()) {
              MlKitImageOcrExtractor.recognizePage(tmpImg, tmpImg, 1, name).plainText
            } else ""
          } finally {
            runCatching { tmpImg.delete() }
          }
        } else {
          MlKitImageOcrExtractor.recognizePage(tmpFile, tmpFile, 1, name).plainText
        }
        InvoiceAuditParser.parseFromOcrText(ocrText)
      } finally {
        runCatching { tmpFile.delete() }
      }
    }
  }

  private fun cropImageBoxToFile(srcFile: File, box: NormalizedLogoBox, outDir: File, prefix: String): String? {
    val bmp = runCatching { BitmapFactory.decodeFile(srcFile.absolutePath) }.getOrNull() ?: return null
    return try {
      outDir.mkdirs()
      saveCroppedBox(bmp, box, File(outDir, "$prefix.jpg"))
    } finally {
      bmp.recycle()
    }
  }

  private fun saveCroppedBox(src: Bitmap, box: NormalizedLogoBox, outFile: File): String? {
    val left = ((box.xmin / 1000f) * src.width).toInt().coerceIn(0, (src.width - 1).coerceAtLeast(0))
    val top = ((box.ymin / 1000f) * src.height).toInt().coerceIn(0, (src.height - 1).coerceAtLeast(0))
    val right = ((box.xmax / 1000f) * src.width).toInt().coerceIn(left + 1, src.width)
    val bottom = ((box.ymax / 1000f) * src.height).toInt().coerceIn(top + 1, src.height)
    val w = right - left
    val h = bottom - top
    if (w < 40 || h < 40) return null
    val cropped = Bitmap.createBitmap(src, left, top, w, h)
    return try {
      val maxSide = 480
      val finalBmp = if (maxOf(cropped.width, cropped.height) > maxSide) {
        val ratio = maxSide.toFloat() / maxOf(cropped.width, cropped.height).toFloat()
        Bitmap.createScaledBitmap(cropped, (cropped.width * ratio).toInt().coerceAtLeast(1), (cropped.height * ratio).toInt().coerceAtLeast(1), true)
      } else cropped
      try {
        FileOutputStream(outFile).use { fos -> finalBmp.compress(Bitmap.CompressFormat.JPEG, 84, fos) }
        outFile.absolutePath
      } finally {
        if (finalBmp !== cropped) finalBmp.recycle()
      }
    } finally {
      cropped.recycle()
    }
  }

  suspend fun extractImagesWithGemini(
    imagePaths: List<String>,
    displayName: String,
    apiKey: String,
    model: String,
    onProgress: (current: Int, total: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): ResultadoImportacion = withContext(Dispatchers.IO) {
    val files = imagePaths.map { File(it) }.filter { it.exists() }
    require(files.isNotEmpty()) { "Las imágenes temporales ya no están disponibles." }

    val result = geminiExtractor.extractFromImageFiles(
      imageFiles = files,
      apiKey = apiKey,
      model = model,
      onProgress = onProgress,
    )

    val enriched = result.productos.map { item ->
      val idx = ((item.paginaPdf ?: 1) - 1).coerceIn(0, files.lastIndex)
      val imgFile = files[idx]
      val siblingThumb = File(imgFile.parentFile?.parentFile, "thumbs_${imgFile.parentFile?.name?.removePrefix("imgs_")}/${imgFile.nameWithoutExtension}_thumb.jpg")
      val bestImgPath = if (siblingThumb.exists()) siblingThumb.absolutePath else imgFile.absolutePath
      item.copy(imagenRuta = bestImgPath)
    }

    ResultadoImportacion(
      formato = CatalogoFormato.IMAGEN,
      nombreArchivo = displayName,
      rutaLocal = files.first().absolutePath,
      rutasImagenesFuente = files.map { it.absolutePath },
      productos = enriched,
      advertencia = result.advertencia,
      metodoExtraccion = "IA Gemini ($model)",
    )
  }

  suspend fun saveSingleProductPhoto(proveedorId: Long, uri: Uri): String = withContext(Dispatchers.IO) {
    val dir = File(context.filesDir, "catalogos/prov_$proveedorId/manual_photos")
    val thumbsDir = File(context.filesDir, "catalogos/prov_$proveedorId/manual_thumbs")
    val pair = MlKitImageOcrExtractor.saveImageAndThumbnail(
      context = context,
      uri = uri,
      targetDir = dir,
      thumbsDir = thumbsDir,
      filePrefix = "prod_${System.currentTimeMillis()}",
    )
    // Solo se utiliza la miniatura; eliminar la copia grande evita fugas de almacenamiento
    runCatching { pair.fullImageFile.delete() }
    pair.thumbFile.absolutePath
  }

  suspend fun extractProviderLogoFromCatalog(
    proveedorId: Long,
    catalogo: CatalogoArchivo,
    aiSettings: AiSettings,
  ): String? {
    val file = File(catalogo.rutaLocal)
    if (!file.exists()) return null
    val candidate = when (catalogo.formato) {
      CatalogoFormato.PDF -> ProviderLogoExtractor.extractFromPdf(
        context = context,
        proveedorId = proveedorId,
        pdfFile = file,
        aiSettings = aiSettings,
        geminiExtractor = geminiExtractor,
      )
      CatalogoFormato.IMAGEN -> ProviderLogoExtractor.extractFromImageFile(
        context = context,
        proveedorId = proveedorId,
        imageFile = file,
        aiSettings = aiSettings,
        geminiExtractor = geminiExtractor,
      )
      else -> null
    } ?: return null
    return ProviderLogoExtractor.promoteCandidateToPermanentLogo(context, proveedorId, candidate)
  }

  suspend fun saveManualProviderLogo(proveedorId: Long, uri: Uri): String? {
    return ProviderLogoExtractor.saveManualLogoFromUri(context, proveedorId, uri)
  }

  fun promoteCandidateLogo(proveedorId: Long, candidatePath: String): String? {
    return ProviderLogoExtractor.promoteCandidateToPermanentLogo(context, proveedorId, candidatePath)
  }

  private suspend fun parsePdfOffline(
    proveedorId: Long,
    file: File,
    displayName: String,
    onProgress: (current: Int, total: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): ResultadoImportacion {
    val bundle = try {
      SpatialPdfBoxExtractor.extractSpatialAndText(file)
    } catch (e: Exception) {
      return ResultadoImportacion(
        formato = CatalogoFormato.PDF,
        nombreArchivo = displayName,
        rutaLocal = file.absolutePath,
        productos = emptyList(),
        advertencia = "No se pudo leer el texto del PDF (${e.localizedMessage ?: "archivo protegido o dañado"}). Prueba con \"Leer con IA\" o abre el visor PDF.",
      )
    }

    // Fallback OCR offline (ML Kit) para PDFs escaneados sin texto seleccionable (máx. 12 págs.)
    if (bundle.plainText.isBlank()) {
      val ocrFallback = runCatching {
        runOfflineOcrOnScannedPdf(proveedorId, file, displayName, onProgress)
      }.getOrNull()
      if (ocrFallback != null && ocrFallback.productos.isNotEmpty()) {
        return ocrFallback
      }
    }

    val sheetProducts = PdfProductSheetParser.extractFromPages(bundle.pages)
    val textProducts = PdfTextProductExtractor.extractFromText(bundle.plainText)
    val (monedaHint, ivaHint) = PdfTextProductExtractor.detectPricingHints(bundle.plainText)
    val (productosBase, metodo) = if (sheetProducts.isNotEmpty()) {
      // Si el parser de fichas no trajo precio en alguna fila pero el texto tabular sí, complementar costos
      val textPriceByCode = textProducts.mapNotNull { p ->
        val c = p.codigo.trim().lowercase()
        val pr = p.precio
        if (c.isNotEmpty() && pr != null) c to pr else null
      }.toMap()
      val merged = sheetProducts.map { item ->
        if (item.precio != null) item
        else {
          val byCode = item.codigo.trim().lowercase().takeIf { it.isNotEmpty() }?.let { textPriceByCode[it] }
          if (byCode != null) item.copy(precio = byCode) else item
        }
      }
      merged to "Espacial fichas PDF (offline)"
    } else {
      textProducts to "Tabla de precios PDF (offline)"
    }

    val thumbsDir = File(context.filesDir, "catalogos/prov_$proveedorId/thumbs_${file.nameWithoutExtension}")
    val pagesNeeded = productosBase.mapNotNull { it.paginaPdf }.toSet()
    val thumbsByPage = SpatialPdfBoxExtractor.renderPageThumbnails(file, thumbsDir, pagesNeeded)

    val productos = productosBase.map { item ->
      val thumb = item.paginaPdf?.let { thumbsByPage[it] }
      item.copy(imagenRuta = thumb)
    }

    val advertencia = when {
      bundle.plainText.isBlank() ->
        "Este PDF no tiene texto seleccionable (es puramente imagen/escaneado). Usa \"Leer con IA\" para leerlo visualmente o guárdalo para verlo en el visor PDF."
      productos.isEmpty() ->
        "No se reconocieron productos automáticamente en modo offline. Usa \"Leer con IA\" para analizar el diseño visual del catálogo o consulta el PDF en el visor."
      productos.none { it.precio != null } ->
        "Productos extraídos sin costo visible en el PDF. Puedes editar el costo de cada ítem aquí o usar \"Mejorar con IA\" si el PDF tiene precios en imagen."
      else -> null
    }

    return ResultadoImportacion(
      formato = CatalogoFormato.PDF,
      nombreArchivo = displayName,
      rutaLocal = file.absolutePath,
      productos = productos,
      advertencia = advertencia,
      metodoExtraccion = metodo,
      monedaSugerida = monedaHint,
      modoIvaSugerido = ivaHint,
    )
  }

  private suspend fun runOfflineOcrOnScannedPdf(
    proveedorId: Long,
    pdfFile: File,
    displayName: String,
    onProgress: (current: Int, total: Int, statusText: String) -> Unit,
  ): ResultadoImportacion {
    val ocrDir = File(context.cacheDir, "pdf_ocr_tmp_${System.currentTimeMillis()}").apply { mkdirs() }
    val thumbsDir = File(context.filesDir, "catalogos/prov_$proveedorId/thumbs_${pdfFile.nameWithoutExtension}").apply { mkdirs() }
    val ocrPages = mutableListOf<ImageOcrPage>()
    try {
      ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
        PdfRenderer(pfd).use { renderer ->
          val limit = minOf(renderer.pageCount, 12)
          for (idx in 0 until limit) {
            onProgress(idx + 1, limit, "PDF escaneado: OCR offline pág. ${idx + 1} de $limit...")
            renderer.openPage(idx).use { page ->
              val scale = minOf(1200f / page.width.coerceAtLeast(1), 1700f / page.height.coerceAtLeast(1))
              val bmp = Bitmap.createBitmap(
                (page.width * scale).toInt().coerceAtLeast(1),
                (page.height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
              )
              val tmpPage = File(ocrDir, "page_${idx + 1}.jpg")
              val thumbFile = File(thumbsDir, "page_${idx + 1}.jpg")
              try {
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                FileOutputStream(tmpPage).use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
                val tw = (bmp.width * 0.35f).toInt().coerceAtLeast(1)
                val th = (bmp.height * 0.35f).toInt().coerceAtLeast(1)
                val thumbBmp = Bitmap.createScaledBitmap(bmp, tw, th, true)
                try {
                  FileOutputStream(thumbFile).use { thumbBmp.compress(Bitmap.CompressFormat.JPEG, 76, it) }
                } finally {
                  if (thumbBmp !== bmp) thumbBmp.recycle()
                }
              } finally {
                bmp.recycle()
              }
              ocrPages.add(
                MlKitImageOcrExtractor.recognizePage(
                  imageFile = tmpPage,
                  thumbFile = thumbFile,
                  index1Based = idx + 1,
                  displayName = "$displayName pág. ${idx + 1}",
                )
              )
            }
          }
        }
      }
    } finally {
      runCatching { ocrDir.deleteRecursively() }
    }
    val productos = ImageCatalogTextMapper.mapOcrPages(ocrPages)
    val allText = ocrPages.joinToString("\n") { it.plainText }
    val (monedaHint, ivaHint) = PdfTextProductExtractor.detectPricingHints(allText)
    return ResultadoImportacion(
      formato = CatalogoFormato.PDF,
      nombreArchivo = displayName,
      rutaLocal = pdfFile.absolutePath,
      productos = productos,
      advertencia = if (productos.isNotEmpty()) {
        "Leído con OCR offline en PDF escaneado. Revisa precios y cantidades o pulsa \"Mejorar con IA\"."
      } else null,
      metodoExtraccion = "OCR PDF escaneado (offline)",
      monedaSugerida = monedaHint,
      modoIvaSugerido = ivaHint,
    )
  }

  private fun parseExcel(file: File, displayName: String): ResultadoImportacion {
    val output = try {
      FileInputStream(file).use { XlsxCatalogParser.parse(it) }
    } catch (e: Exception) {
      XlsxCatalogParser.XlsxParseOutput(
        productos = emptyList(),
        advertencia = "Error al leer el archivo Excel: ${e.localizedMessage ?: "formato no compatible"}.",
      )
    }
    return ResultadoImportacion(
      formato = CatalogoFormato.XLSX,
      nombreArchivo = displayName,
      rutaLocal = file.absolutePath,
      productos = output.productos,
      advertencia = output.advertencia,
      metodoExtraccion = "Excel (.xlsx) offline",
    )
  }

  private fun parseCsv(file: File, displayName: String): ResultadoImportacion {
    val productos = try {
      FileInputStream(file).use { CsvCatalogParser.parse(it) }
    } catch (e: Exception) {
      return ResultadoImportacion(
        formato = CatalogoFormato.CSV,
        nombreArchivo = displayName,
        rutaLocal = file.absolutePath,
        productos = emptyList(),
        advertencia = "Error al leer el archivo CSV: ${e.localizedMessage ?: "archivo inválido"}.",
      )
    }

    val advertencia = if (productos.isEmpty()) {
      "No se detectaron productos en el CSV. Verifica que tenga al menos una columna con nombres de producto."
    } else null

    return ResultadoImportacion(
      formato = CatalogoFormato.CSV,
      nombreArchivo = displayName,
      rutaLocal = file.absolutePath,
      productos = productos,
      advertencia = advertencia,
      metodoExtraccion = "CSV offline",
    )
  }

  private fun resolveDisplayName(uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) {
          val name = cursor.getString(0)
          if (!name.isNullOrBlank()) return name
        }
      }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "catalogo_importado"
  }

  private fun detectFormat(fileName: String, mimeType: String): CatalogoFormato {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
      ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif") || mimeType.startsWith("image/") ->
        CatalogoFormato.IMAGEN
      ext == "pdf" || mimeType.contains("pdf") -> CatalogoFormato.PDF
      ext == "xlsx" || ext == "xlsm" || ext == "xls" ||
        mimeType.contains("spreadsheet") || mimeType.contains("excel") -> CatalogoFormato.XLSX
      ext == "csv" || ext == "tsv" ||
        mimeType.contains("csv") || mimeType.contains("comma-separated") ->
        CatalogoFormato.CSV
      ext == "txt" || mimeType == "text/plain" -> CatalogoFormato.TEXTO
      else -> CatalogoFormato.PDF
    }
  }

  private fun sanitizeFileName(name: String): String {
    return name.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80).ifBlank { "catalogo" }
  }
}
