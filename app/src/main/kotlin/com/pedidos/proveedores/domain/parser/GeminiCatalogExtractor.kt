package com.pedidos.proveedores.domain.parser

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Base64
import com.pedidos.proveedores.data.local.AiSettings
import com.pedidos.proveedores.domain.images.LogoBoxParser
import com.pedidos.proveedores.domain.images.NormalizedLogoBox
import com.pedidos.proveedores.domain.model.InvoiceAuditResult
import com.pedidos.proveedores.domain.model.ModoIvaCatalogo
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.ProductoImportado
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

/**
 * Extrae productos de catálogos PDF e imágenes (JPG/PNG/WebP) con máxima precisión visual
 * enviando imágenes optimizadas a la API oficial de Gemini (compatible con la capa gratuita de Google AI Studio).
 */
class GeminiCatalogExtractor {

  data class GeminiExtractResult(
    val productos: List<ProductoImportado>,
    val paginasProcesadas: Int,
    val advertencia: String? = null,
    val metadataByTempId: Map<Int, ParsedGeminiProductMeta> = emptyMap(),
    val monedaSugerida: MonedaCatalogo? = null,
    val modoIvaSugerido: ModoIvaCatalogo? = null,
  )

  private val fallbackModels = listOf(
    "gemini-flash-lite-latest",
    "gemini-3.5-flash-lite",
    "gemini-flash-latest",
  )

  private fun candidateModelsFor(requestedModel: String): List<String> {
    val primary = AiSettings.migrateLegacyModel(requestedModel)
    return (listOf(primary) + fallbackModels).distinct()
  }

  suspend fun testConnection(apiKey: String, model: String): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanKey = apiKey.trim()
      require(cleanKey.isNotEmpty()) { "Ingresa una clave API de Gemini." }

      val body = JSONObject().apply {
        put(
          "contents",
          JSONArray().put(
            JSONObject().put(
              "parts",
              JSONArray().put(JSONObject().put("text", "Responde únicamente: OK"))
            )
          )
        )
      }

      val candidates = candidateModelsFor(model)
      var lastError: Throwable? = null
      for ((idx, candidate) in candidates.withIndex()) {
        try {
          val text = postGenerateContent(cleanKey, candidate, body)
          if (text.isBlank()) error("Respuesta vacía de Gemini.")
          return@runCatching if (idx == 0) {
            "Conexión exitosa con $candidate"
          } else {
            "Conexión exitosa con $candidate (respaldo automático por saturación temporal de ${candidates.first()})"
          }
        } catch (e: ModelUnavailableException) {
          lastError = e
        } catch (e: TransientGeminiException) {
          lastError = e
        }
      }
      throw (lastError ?: IllegalStateException("No se pudo conectar con ningún modelo Gemini disponible."))
    }
  }

  suspend fun extractFromPdf(
    pdfFile: File,
    apiKey: String,
    model: String,
    onProgress: (currentPage: Int, totalPages: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): GeminiExtractResult = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    require(cleanKey.isNotEmpty()) { "Configura tu clave API gratuita de Gemini en Ajustes de IA." }

    val allProducts = mutableListOf<ProductoImportado>()
    val allMeta = mutableMapOf<Int, ParsedGeminiProductMeta>()
    val seenKeys = mutableSetOf<String>()
    var nextTempId = 1
    var totalPages = 0
    var detectedMoneda: MonedaCatalogo? = null
    var detectedIva: ModoIvaCatalogo? = null
    val failedBatches = mutableListOf<String>()

    // Verificar conteo de páginas primero y usar envío nativo application/pdf si cumple límites (<= 10 MB y <= 25 págs)
    val pageCount = runCatching {
      ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
        PdfRenderer(pfd).use { it.pageCount }
      }
    }.getOrDefault(0)
    totalPages = pageCount

    if (pageCount in 1..25 && pdfFile.length() in 1L..MAX_NATIVE_PDF_BYTES) {
      onProgress(1, pageCount, "Analizando PDF nativo ($pageCount págs.) con IA Gemini...")
      val pdfBytes = runCatching { pdfFile.readBytes() }.getOrNull()
      if (pdfBytes != null) {
        val nativePayload = buildNativePdfRequestPayload(
          pdfBase64 = Base64.encodeToString(pdfBytes, Base64.NO_WRAP),
          pageCount = pageCount,
        )
        val nativeRes = callGeminiPayloadWithRetry(apiKey = cleanKey, model = model, payload = nativePayload)
        if (nativeRes.isSuccess) {
          val parsed = GeminiResponseParser.parseBatchJson(nativeRes.getOrThrow(), defaultPage = 1, startTempId = 1)
          if (parsed.productos.isNotEmpty()) {
            return@withContext GeminiExtractResult(
              productos = parsed.productos,
              paginasProcesadas = pageCount,
              metadataByTempId = parsed.metadataByTempId,
              monedaSugerida = parsed.monedaCatalogo,
              modoIvaSugerido = parsed.modoIva,
            )
          }
        }
        val nativeErr = nativeRes.exceptionOrNull()
        if (nativeErr is CancellationException) throw nativeErr
        if (nativeErr != null && isFatalAuthOrNetworkError(nativeErr)) {
          return@withContext GeminiExtractResult(
            productos = emptyList(),
            paginasProcesadas = pageCount,
            advertencia = "No se pudo completar la extracción con IA: ${nativeErr.message}",
          )
        }
      }
    }

    ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
      PdfRenderer(pfd).use { renderer ->
        totalPages = renderer.pageCount
        val batchSize = 3
        var pageIdx = 0

        while (pageIdx < totalPages) {
          val endExclusive = minOf(pageIdx + batchSize, totalPages)
          val pageNumbers = (pageIdx + 1)..endExclusive
          onProgress(
            pageIdx + 1,
            totalPages,
            "Analizando páginas ${pageNumbers.first}–${pageNumbers.last} de $totalPages con IA...",
          )

          val batchImages = mutableListOf<Pair<Int, String>>()
          for (idx in pageIdx until endExclusive) {
            ensureActive()
            renderer.openPage(idx).use { page ->
              val safeW = page.width.coerceAtLeast(1)
              val safeH = page.height.coerceAtLeast(1)
              val scale = minOf(1100f / safeW, 1800f / safeH)
              val targetW = (safeW * scale).toInt().coerceAtLeast(1)
              val targetH = (safeH * scale).toInt().coerceAtLeast(1)
              val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
              try {
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 78, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                batchImages.add((idx + 1) to b64)
              } finally {
                bmp.recycle()
              }
            }
          }

          val batchResult = callGeminiWithRetry(
            apiKey = cleanKey,
            model = model,
            pageImages = batchImages,
          )

          batchResult.onSuccess { modelText ->
            val parsed = GeminiResponseParser.parseBatchJson(
              rawModelText = modelText,
              defaultPage = pageNumbers.first,
              startTempId = nextTempId,
            )
            if (detectedMoneda == null) detectedMoneda = parsed.monedaCatalogo
            if (detectedIva == null) detectedIva = parsed.modoIva
            for (item in parsed.productos) {
              val key = "${item.codigo.lowercase()}|${item.nombre.lowercase()}|${item.unidad.lowercase()}"
              if (seenKeys.add(key)) {
                val assignedId = nextTempId++
                allProducts.add(item.copy(tempId = assignedId))
                parsed.metadataByTempId[item.tempId]?.let { allMeta[assignedId] = it }
              }
            }
          }.onFailure { err ->
            if (err is CancellationException) throw err
            if (err is OutputTruncatedException && batchImages.size > 1) {
              for (singlePage in batchImages) {
                ensureActive()
                onProgress(singlePage.first, totalPages, "Página ${singlePage.first} densa: extrayendo individualmente...")
                val singleRes = callGeminiWithRetry(cleanKey, model, listOf(singlePage))
                singleRes.onSuccess { txt ->
                  val parsed = GeminiResponseParser.parseBatchJson(txt, defaultPage = singlePage.first, startTempId = nextTempId)
                  if (detectedMoneda == null) detectedMoneda = parsed.monedaCatalogo
                  if (detectedIva == null) detectedIva = parsed.modoIva
                  for (item in parsed.productos) {
                    val key = "${item.codigo.lowercase()}|${item.nombre.lowercase()}|${item.unidad.lowercase()}"
                    if (seenKeys.add(key)) {
                      val assignedId = nextTempId++
                      allProducts.add(item.copy(tempId = assignedId))
                      parsed.metadataByTempId[item.tempId]?.let { allMeta[assignedId] = it }
                    }
                  }
                }.onFailure { sErr ->
                  if (sErr is CancellationException) throw sErr
                  failedBatches.add("Pág. ${singlePage.first}: ${sErr.message}")
                }
                delay(800L)
              }
            } else {
              failedBatches.add("Págs. ${pageNumbers.first}-${pageNumbers.last}: ${err.message}")
              if (isFatalAuthOrNetworkError(err)) {
                pageIdx = totalPages
              }
            }
          }

          if (pageIdx < totalPages) {
            pageIdx = endExclusive
          }
          if (pageIdx < totalPages) {
            delay(1200L)
          }
        }
      }
    }

    val warning = when {
      failedBatches.isNotEmpty() && allProducts.isNotEmpty() ->
        "Algunos lotes fallaron (${failedBatches.joinToString("; ")}). Revisa los productos detectados."
      failedBatches.isNotEmpty() ->
        "No se pudo completar la extracción con IA: ${failedBatches.first()}"
      allProducts.isEmpty() ->
        "La IA analizó las $totalPages páginas y no encontró productos."
      else -> null
    }

    GeminiExtractResult(
      productos = allProducts,
      paginasProcesadas = totalPages,
      advertencia = warning,
      metadataByTempId = allMeta,
      monedaSugerida = detectedMoneda,
      modoIvaSugerido = detectedIva,
    )
  }

  suspend fun extractFromImageFiles(
    imageFiles: List<File>,
    apiKey: String,
    model: String,
    onProgress: (current: Int, total: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): GeminiExtractResult = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    require(cleanKey.isNotEmpty()) { "Configura tu clave API gratuita de Gemini en Ajustes de IA." }
    require(imageFiles.isNotEmpty()) { "No hay imágenes para analizar." }

    val total = imageFiles.size
    val allProducts = mutableListOf<ProductoImportado>()
    val allMeta = mutableMapOf<Int, ParsedGeminiProductMeta>()
    val seenKeys = mutableSetOf<String>()
    var nextTempId = 1
    var detectedMoneda: MonedaCatalogo? = null
    var detectedIva: ModoIvaCatalogo? = null
    val failedBatches = mutableListOf<String>()

    val batchSize = 3
    var idx = 0
    while (idx < total) {
      val endExclusive = minOf(idx + batchSize, total)
      onProgress(
        idx + 1,
        total,
        if (total == 1) "Analizando imagen con IA Gemini..."
        else "Analizando imágenes ${idx + 1}–$endExclusive de $total con IA...",
      )

      val batchImages = mutableListOf<Pair<Int, String>>()
      for (i in idx until endExclusive) {
        ensureActive()
        val bmp = MlKitImageOcrExtractor.decodeScaledBitmap(imageFiles[i], maxDimension = 1200) ?: continue
        val bytes = try {
          val baos = ByteArrayOutputStream()
          bmp.compress(Bitmap.CompressFormat.JPEG, 80, baos)
          baos.toByteArray()
        } finally {
          bmp.recycle()
        }
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        batchImages.add((i + 1) to b64)
      }

      if (batchImages.isNotEmpty()) {
        val batchResult = callGeminiWithRetry(
          apiKey = cleanKey,
          model = model,
          pageImages = batchImages,
        )
        batchResult.onSuccess { modelText ->
          val parsed = GeminiResponseParser.parseBatchJson(
            rawModelText = modelText,
            defaultPage = idx + 1,
            startTempId = nextTempId,
          )
          if (detectedMoneda == null) detectedMoneda = parsed.monedaCatalogo
          if (detectedIva == null) detectedIva = parsed.modoIva
          for (item in parsed.productos) {
            val key = "${item.codigo.lowercase()}|${item.nombre.lowercase()}|${item.unidad.lowercase()}"
            if (seenKeys.add(key)) {
              val assignedId = nextTempId++
              allProducts.add(item.copy(tempId = assignedId))
              parsed.metadataByTempId[item.tempId]?.let { allMeta[assignedId] = it }
            }
          }
        }.onFailure { err ->
          if (err is CancellationException) throw err
          if (err is OutputTruncatedException && batchImages.size > 1) {
            for (singleImg in batchImages) {
              ensureActive()
              onProgress(singleImg.first, total, "Imagen ${singleImg.first} densa: extrayendo individualmente...")
              val singleRes = callGeminiWithRetry(cleanKey, model, listOf(singleImg))
              singleRes.onSuccess { txt ->
                val parsed = GeminiResponseParser.parseBatchJson(txt, defaultPage = singleImg.first, startTempId = nextTempId)
                if (detectedMoneda == null) detectedMoneda = parsed.monedaCatalogo
                if (detectedIva == null) detectedIva = parsed.modoIva
                for (item in parsed.productos) {
                  val key = "${item.codigo.lowercase()}|${item.nombre.lowercase()}|${item.unidad.lowercase()}"
                  if (seenKeys.add(key)) {
                    val assignedId = nextTempId++
                    allProducts.add(item.copy(tempId = assignedId))
                    parsed.metadataByTempId[item.tempId]?.let { allMeta[assignedId] = it }
                  }
                }
              }.onFailure { sErr ->
                if (sErr is CancellationException) throw sErr
                failedBatches.add("Imagen ${singleImg.first}: ${sErr.message}")
              }
              delay(800L)
            }
          } else {
            failedBatches.add("Imágenes ${idx + 1}-$endExclusive: ${err.message}")
            if (isFatalAuthOrNetworkError(err)) {
              idx = total
            }
          }
        }
      }

      if (idx < total) {
        idx = endExclusive
      }
      if (idx < total) {
        delay(1200L)
      }
    }

    val warning = when {
      failedBatches.isNotEmpty() && allProducts.isNotEmpty() ->
        "Algunas imágenes fallaron (${failedBatches.joinToString("; ")}). Revisa los productos detectados."
      failedBatches.isNotEmpty() ->
        "No se pudo completar la extracción con IA: ${failedBatches.first()}"
      allProducts.isEmpty() ->
        "La IA analizó $total imagen(es) y no encontró productos."
      else -> null
    }

    GeminiExtractResult(
      productos = allProducts,
      paginasProcesadas = total,
      advertencia = warning,
      metadataByTempId = allMeta,
      monedaSugerida = detectedMoneda,
      modoIvaSugerido = detectedIva,
    )
  }

  /**
   * Extrae productos estructurados de un mensaje de texto largo de WhatsApp con precios y bultos.
   */
  suspend fun extractFromPlainText(
    rawText: String,
    apiKey: String,
    model: String = AiSettings.DEFAULT_MODEL,
    onProgress: (current: Int, total: Int, statusText: String) -> Unit = { _, _, _ -> },
  ): GeminiExtractResult = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    require(cleanKey.isNotEmpty()) { "Configura primero tu clave API gratuita de Gemini." }
    require(rawText.isNotBlank()) { "El texto está vacío." }

    val chunks = splitTextIntoChunks(rawText, maxCharsPerChunk = 14_000).toMutableList()
    val allProducts = mutableListOf<ProductoImportado>()
    val seenKeys = mutableSetOf<String>()
    var nextTempId = 1
    var lastError: String? = null

    var chunkIdx = 0
    while (chunkIdx < chunks.size) {
      ensureActive()
      val chunk = chunks[chunkIdx]
      onProgress(
        chunkIdx + 1,
        chunks.size,
        if (chunks.size == 1) "Analizando lista de WhatsApp con IA Gemini..."
        else "Analizando bloque ${chunkIdx + 1} de ${chunks.size} con IA Gemini...",
      )
      val payload = buildPlainTextRequestPayload(chunk)
      val result = callGeminiPayloadWithRetry(apiKey = cleanKey, model = model, payload = payload)
      result.onSuccess { modelText ->
        val parsed = GeminiResponseParser.parseProductsJson(
          rawModelText = modelText,
          defaultPage = 1,
          startTempId = nextTempId,
        )
        for (item in parsed) {
          val key = "${item.codigo.lowercase()}|${item.nombre.lowercase()}|${item.unidad.lowercase()}"
          if (seenKeys.add(key)) {
            allProducts.add(item.copy(tempId = nextTempId++))
          }
        }
        chunkIdx++
      }.onFailure { err ->
        if (err is CancellationException) throw err
        if (err is OutputTruncatedException && chunk.length > 1500) {
          val half = splitTextInHalf(chunk)
          if (half != null) {
            chunks[chunkIdx] = half.first
            chunks.add(chunkIdx + 1, half.second)
          } else {
            lastError = err.localizedMessage ?: "salida truncada"
            chunkIdx++
          }
        } else {
          lastError = err.localizedMessage ?: "error temporal"
          chunkIdx++
        }
      }
      if (chunkIdx < chunks.size) delay(900L)
    }

    val warning = when {
      lastError != null && allProducts.isEmpty() -> "No se pudo analizar con Gemini: $lastError"
      lastError != null -> "Parte de la lista falló ($lastError). Revisa los productos detectados."
      allProducts.isEmpty() -> "La IA analizó el mensaje y no encontró productos con precio."
      else -> null
    }
    GeminiExtractResult(
      productos = allProducts,
      paginasProcesadas = chunks.size,
      advertencia = warning,
    )
  }

  /**
   * Detecta la ubicación exacta (`box_2d` en escala 0..1000) del logotipo de la empresa proveedora
   * en la portada o encabezado de un catálogo (PDF o imagen).
   */
  suspend fun detectLogoBox(
    jpegBase64: String,
    apiKey: String,
    model: String,
  ): NormalizedLogoBox? = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isEmpty() || jpegBase64.isBlank()) return@withContext null

    val parts = JSONArray()
      .put(
        JSONObject().put(
          "text",
          """
          Analiza esta portada o primera página de un catálogo de proveedor y localiza ÚNICAMENTE el LOGOTIPO o marca principal de la empresa distribuidora/proveedora (no fotos de productos, no tablas de precios, no textos legales).
          Devuelve ÚNICAMENTE un JSON válido:
          - "found": true si existe un logotipo claro de la empresa; false si no hay logotipo.
          - "box_2d": [ymin, xmin, ymax, xmax] en enteros de 0 a 1000 encerrando ajustadamente el logotipo (o [] si found es false).
          """.trimIndent(),
        )
      )
      .put(
        JSONObject().put(
          "inline_data",
          JSONObject()
            .put("mime_type", "image/jpeg")
            .put("data", jpegBase64),
        )
      )

    val schema = JSONObject()
      .put("type", "OBJECT")
      .put(
        "properties",
        JSONObject()
          .put("found", JSONObject().put("type", "BOOLEAN"))
          .put(
            "box_2d",
            JSONObject()
              .put("type", "ARRAY")
              .put("items", JSONObject().put("type", "INTEGER")),
          ),
      )
      .put("required", JSONArray().put("found").put("box_2d"))

    val payload = JSONObject()
      .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
      .put(
        "generationConfig",
        JSONObject()
          .put("maxOutputTokens", 256)
          .put("responseMimeType", "application/json")
          .put("responseSchema", schema),
      )

    val resp = callGeminiPayloadWithRetry(apiKey = cleanKey, model = model, payload = payload).getOrNull()
      ?: return@withContext null
    LogoBoxParser.parseGeminiLogoResponse(resp)
  }

  /**
   * Lee una factura o nota de entrega de proveedor (PDF o foto) para 3-Way Matching
   * automático contra los ítems de una Orden de Compra.
   */
  suspend fun auditInvoiceFile(
    file: File,
    isPdf: Boolean,
    apiKey: String,
    model: String,
  ): Result<InvoiceAuditResult> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanKey = apiKey.trim()
      require(cleanKey.isNotEmpty()) { "Configura tu clave API de Gemini." }
      require(file.exists()) { "El archivo de factura no existe." }

      val inlineMime: String
      val inlineB64: String
      if (isPdf) {
        require(file.length() <= MAX_NATIVE_PDF_BYTES) { "El PDF supera el límite de 10 MB." }
        inlineMime = "application/pdf"
        inlineB64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
      } else {
        val bmp = MlKitImageOcrExtractor.decodeScaledBitmap(file, maxDimension = 1600)
          ?: error("No se pudo decodificar la imagen de la factura.")
        val bytes = try {
          val baos = ByteArrayOutputStream()
          bmp.compress(Bitmap.CompressFormat.JPEG, 85, baos)
          baos.toByteArray()
        } finally {
          bmp.recycle()
        }
        inlineMime = "image/jpeg"
        inlineB64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
      }

      val prompt = """
        Analiza esta factura o nota de entrega de un proveedor y devuelve ÚNICAMENTE un JSON válido.
        Extrae:
        - "numeroFactura": número de factura, control o nota de entrega ("" si no se ve).
        - "moneda": "USD" o "VES" según los montos.
        - "subtotal", "iva", "total": números decimales (null si no aparecen).
        - "lineas": arreglo con cada producto facturado:
          - "codigo": SKU/EAN si existe ("" si no).
          - "nombre": descripción limpia del producto.
          - "cantidad": cantidad facturada/entregada.
          - "costoUnitario": precio/costo unitario facturado (sin símbolo de moneda).
          - "subtotal": subtotal de esa línea si aparece.
      """.trimIndent()

      val parts = JSONArray()
        .put(JSONObject().put("text", prompt))
        .put(
          JSONObject().put(
            "inline_data",
            JSONObject()
              .put("mime_type", inlineMime)
              .put("data", inlineB64),
          )
        )

      val lineProps = JSONObject()
        .put("codigo", JSONObject().put("type", "STRING"))
        .put("nombre", JSONObject().put("type", "STRING"))
        .put("cantidad", JSONObject().put("type", "NUMBER").put("nullable", true))
        .put("costoUnitario", JSONObject().put("type", "NUMBER").put("nullable", true))
        .put("subtotal", JSONObject().put("type", "NUMBER").put("nullable", true))

      val schema = JSONObject()
        .put("type", "OBJECT")
        .put(
          "properties",
          JSONObject()
            .put("numeroFactura", JSONObject().put("type", "STRING"))
            .put("moneda", JSONObject().put("type", "STRING"))
            .put("subtotal", JSONObject().put("type", "NUMBER").put("nullable", true))
            .put("iva", JSONObject().put("type", "NUMBER").put("nullable", true))
            .put("total", JSONObject().put("type", "NUMBER").put("nullable", true))
            .put(
              "lineas",
              JSONObject()
                .put("type", "ARRAY")
                .put(
                  "items",
                  JSONObject()
                    .put("type", "OBJECT")
                    .put("properties", lineProps)
                    .put("required", JSONArray().put("nombre")),
                ),
            ),
        )
        .put("required", JSONArray().put("lineas"))

      val payload = JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        .put(
          "generationConfig",
          JSONObject()
            .put("maxOutputTokens", 16384)
            .put("responseMimeType", "application/json")
            .put("responseSchema", schema)
            .put("thinkingConfig", JSONObject().put("thinkingBudget", 0)),
        )

      val rawText = callGeminiPayloadWithRetry(cleanKey, model, payload).getOrThrow()
      InvoiceAuditParser.parseGeminiInvoiceJson(rawText)
    }
  }

  private fun splitTextInHalf(text: String): Pair<String, String>? {
    val lines = text.lines()
    if (lines.size < 2) return null
    val mid = lines.size / 2
    val first = lines.subList(0, mid).joinToString("\n")
    val second = lines.subList(mid, lines.size).joinToString("\n")
    return if (first.isNotBlank() && second.isNotBlank()) first to second else null
  }

  private fun splitTextIntoChunks(rawText: String, maxCharsPerChunk: Int): List<String> {
    if (rawText.length <= maxCharsPerChunk) return listOf(rawText)
    val chunks = mutableListOf<String>()
    val sb = StringBuilder()
    for (line in rawText.lineSequence()) {
      if (sb.length + line.length + 1 > maxCharsPerChunk && sb.isNotEmpty()) {
        chunks.add(sb.toString())
        sb.clear()
      }
      if (sb.isNotEmpty()) sb.append('\n')
      sb.append(line)
    }
    if (sb.isNotEmpty()) chunks.add(sb.toString())
    return chunks.ifEmpty { listOf(rawText.take(maxCharsPerChunk)) }
  }

  private suspend fun callGeminiWithRetry(
    apiKey: String,
    model: String,
    pageImages: List<Pair<Int, String>>,
  ): Result<String> {
    val payload = buildBatchRequestPayload(pageImages)
    return callGeminiPayloadWithRetry(apiKey = apiKey, model = model, payload = payload)
  }

  private suspend fun callGeminiPayloadWithRetry(
    apiKey: String,
    model: String,
    payload: JSONObject,
  ): Result<String> {
    val candidates = candidateModelsFor(model)
    var lastError: Throwable? = null

    for (candidate in candidates) {
      for (attempt in 0..2) {
        try {
          val responseText = postGenerateContent(apiKey, candidate, payload)
          return Result.success(responseText)
        } catch (e: CancellationException) {
          throw e
        } catch (e: OutputTruncatedException) {
          return Result.failure(e)
        } catch (e: ModelUnavailableException) {
          lastError = e
          break // Pasar inmediatamente al siguiente modelo de respaldo
        } catch (e: TransientGeminiException) {
          lastError = e
          if (attempt < 2) {
            val waitMs = e.retryAfterMs ?: (3000L * (1 shl attempt))
            delay(waitMs.coerceIn(2000L, 20_000L))
          }
        } catch (e: SocketTimeoutException) {
          lastError = e
          if (attempt < 2) delay(3000L)
        } catch (e: Exception) {
          return Result.failure(e)
        }
      }
    }
    return Result.failure(lastError ?: IllegalStateException("Límite o alta demanda temporal de Gemini alcanzada."))
  }

  private fun buildPlainTextRequestPayload(rawText: String): JSONObject {
    val parts = JSONArray()
    val prompt = """
      Eres un extractor de listas de precios de proveedores enviadas por WhatsApp.
      Analiza el siguiente texto y devuelve ÚNICAMENTE un JSON válido con el campo "productos".

      REGLAS ESTRICTAS:
      1. Ignora saludos, fechas, cuentas bancarias, RIF, teléfonos, notas de pago, horarios o publicidad.
      2. Devuelve UN objeto por cada producto/presentación vendible.
      3. "nombre": nombre limpio del producto con marca y gramaje/volumen (sin emojis ni asteriscos).
      4. "codigo": SKU o código de barras si aparece; si no, "".
      5. "unidad": empaque de pedido (ej. "Bulto x 20", "Caja x 12", "Pack x 6", o "u" si es por unidad).
      6. "precio": número decimal exacto del precio tal cual viene en el mensaje (en USD o Bs., sin convertir moneda); null si no trae precio.
      7. "categoria": "" (déjalo vacío).
      8. "pagina": 1.

      TEXTO DEL PROVEEDOR:
      $rawText
    """.trimIndent()

    parts.put(JSONObject().put("text", prompt))

    val itemProperties = JSONObject()
      .put("codigo", JSONObject().put("type", "STRING"))
      .put("nombre", JSONObject().put("type", "STRING"))
      .put("unidad", JSONObject().put("type", "STRING"))
      .put("precio", JSONObject().put("type", "NUMBER").put("nullable", true))
      .put("precioTexto", JSONObject().put("type", "STRING"))
      .put("categoria", JSONObject().put("type", "STRING"))
      .put("pagina", JSONObject().put("type", "INTEGER"))

    val schema = JSONObject()
      .put("type", "OBJECT")
      .put(
        "properties",
        JSONObject().put(
          "productos",
          JSONObject()
            .put("type", "ARRAY")
            .put(
              "items",
              JSONObject()
                .put("type", "OBJECT")
                .put("properties", itemProperties)
                .put("required", JSONArray().put("nombre").put("codigo").put("unidad").put("categoria").put("pagina")),
            ),
        ),
      )
      .put("required", JSONArray().put("productos"))

    return JSONObject()
      .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
      .put(
        "generationConfig",
        JSONObject()
          .put("maxOutputTokens", 32768)
          .put("responseMimeType", "application/json")
          .put("responseSchema", schema),
      )
  }

  private fun buildBatchRequestPayload(pageImages: List<Pair<Int, String>>): JSONObject {
    val parts = JSONArray()

    val prompt = """
      Eres un extractor de catálogos comerciales de proveedores con precisión quirúrgica.
      Analiza las imágenes adjuntas (pueden ser páginas de catálogo, capturas de listas de precios o fotos de productos) y devuelve ÚNICAMENTE un JSON válido con el campo "productos".

      REGLAS ESTRICTAS:
      1. Ignora portadas, índices o pantallas sin productos vendibles.
      2. Si una imagen muestra varios productos o varias presentaciones/gramajes/sabores, devuelve UN objeto por cada presentación/SKU.
      3. Si una imagen muestra la foto de un solo producto (por ejemplo un empaque, lata o botella), extrae ese producto leyendo la marca, nombre y peso/contenido neto visibles en la etiqueta.
      4. "nombre": nombre comercial completo y limpio incluyendo marca/variante y gramaje/volumen (ej. "Café Amanecer 200g", "Arroz Tradicional Amanecer 900g"). Corrige errores tipográficos evidentes.
      5. "codigo": código de barras (EAN/UPC) o SKU sin espacios (si tiene prefijo repetido como "759 7595461000032", devuelve los 13 dígitos reales "7595461000032"). Si no existe código, usa "".
      6. "unidad": empaque de pedido al proveedor. Si indica unidades por bulto/caja y peso del bulto, usa formato "bulto x 24 u (21.6 kg)". Si es por unidad/caja simple, indícalo claro.
      7. "precio": COSTO DE COMPRA AL PROVEEDOR (número decimal exacto, sin símbolo de moneda) para ese producto. Reglas críticas de costo:
         - Extrae SIEMPRE el costo de compra al proveedor/mayorista (en $, USD, Ref., Bs., €) si aparece en la tabla o tarjeta.
         - Si hay dos precios (costo por bulto/caja y costo por unidad), extrae el costo que corresponda al empaque de pedido en "unidad" (prioriza el costo del bulto/caja si se pide por bulto/caja).
         - Si aparece un PVP sugerido al público junto al costo mayorista, ignora el PVP y extrae el costo mayorista.
         - NUNCA pongas el gramaje, unidades por bulto ni código de barras como precio. Si realmente no hay costo visible, devuelve null.
      8. "precioTexto": texto literal del costo tal cual figura en el catálogo (ej. "${'$'}24.50", "Ref. 18,00", "Bs. 950,00") o "" si no hay precio visible.
      9. "categoria": rubro o línea del producto (ej. "Café", "Arroz", "Enlatados", "Lácteos", "Bebidas", etc.).
      10. "pagina": número entero exacto de la imagen/página donde aparece el producto (según la etiqueta "Página N" antes de cada imagen).
      11. "unidadesPorEmpaque": número entero/decimal de unidades dentro del bulto/caja/pack si se indica (null si no se indica).
      12. "esGravado": true si aparece marcado como gravado/con IVA (G), false si indica exento (E), null si no especifica.
      13. "foto_box_2d": [ymin, xmin, ymax, xmax] en enteros 0..1000 encerrando ajustadamente la foto del producto si hay fotografía visible en la página (o [] si solo es tabla de texto).
      Adicionalmente, devuelve a nivel raíz "monedaCatalogo" ("USD" o "VES"), "modoIva" ("INCLUIDO", "SOLO_GRAVADOS" o "TODO_CATALOGO") y "tasaReferenciaBs" (número si aparece tasa BCV, o null).
    """.trimIndent()

    parts.put(JSONObject().put("text", prompt))

    for ((pageNum, b64) in pageImages) {
      parts.put(JSONObject().put("text", "Página $pageNum:"))
      parts.put(
        JSONObject().put(
          "inline_data",
          JSONObject()
            .put("mime_type", "image/jpeg")
            .put("data", b64),
        )
      )
    }

    return wrapCatalogSchemaPayload(parts)
  }

  private fun buildNativePdfRequestPayload(pdfBase64: String, pageCount: Int): JSONObject {
    val parts = JSONArray()
      .put(
        JSONObject().put(
          "text",
          """
          Eres un extractor de catálogos comerciales de proveedores en formato PDF ($pageCount páginas).
          Devuelve ÚNICAMENTE un JSON válido con "monedaCatalogo" ("USD"|"VES"), "modoIva" ("INCLUIDO"|"SOLO_GRAVADOS"|"TODO_CATALOGO"), "tasaReferenciaBs" (number|null) y "productos".
          Extrae TODOS los productos con su nombre comercial limpio, código/EAN real, unidad/empaque de pedido, COSTO mayorista de compra (ignora PVP al público), categoria, pagina (1..$pageCount), unidadesPorEmpaque, esGravado y foto_box_2d ([ymin,xmin,ymax,xmax] 0..1000 si hay foto del producto).
          """.trimIndent(),
        )
      )
      .put(
        JSONObject().put(
          "inline_data",
          JSONObject()
            .put("mime_type", "application/pdf")
            .put("data", pdfBase64),
        )
      )
    return wrapCatalogSchemaPayload(parts)
  }

  private fun wrapCatalogSchemaPayload(parts: JSONArray): JSONObject {
    val itemProperties = JSONObject()
      .put("codigo", JSONObject().put("type", "STRING"))
      .put("nombre", JSONObject().put("type", "STRING"))
      .put("unidad", JSONObject().put("type", "STRING"))
      .put("precio", JSONObject().put("type", "NUMBER").put("nullable", true))
      .put("precioTexto", JSONObject().put("type", "STRING"))
      .put("categoria", JSONObject().put("type", "STRING"))
      .put("pagina", JSONObject().put("type", "INTEGER"))
      .put("unidadesPorEmpaque", JSONObject().put("type", "NUMBER").put("nullable", true))
      .put("esGravado", JSONObject().put("type", "BOOLEAN").put("nullable", true))
      .put(
        "foto_box_2d",
        JSONObject()
          .put("type", "ARRAY")
          .put("items", JSONObject().put("type", "INTEGER")),
      )

    val schema = JSONObject()
      .put("type", "OBJECT")
      .put(
        "properties",
        JSONObject()
          .put("monedaCatalogo", JSONObject().put("type", "STRING").put("nullable", true))
          .put("modoIva", JSONObject().put("type", "STRING").put("nullable", true))
          .put("tasaReferenciaBs", JSONObject().put("type", "NUMBER").put("nullable", true))
          .put(
            "productos",
            JSONObject()
              .put("type", "ARRAY")
              .put(
                "items",
                JSONObject()
                  .put("type", "OBJECT")
                  .put("properties", itemProperties)
                  .put("required", JSONArray().put("nombre").put("codigo").put("unidad").put("categoria").put("pagina")),
              ),
          ),
      )
      .put("required", JSONArray().put("productos"))

    return JSONObject()
      .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
      .put(
        "generationConfig",
        JSONObject()
          .put("maxOutputTokens", 32768)
          .put("responseMimeType", "application/json")
          .put("responseSchema", schema)
          .put("thinkingConfig", JSONObject().put("thinkingBudget", 0)),
      )
  }

  private fun postGenerateContent(apiKey: String, model: String, body: JSONObject, allowThinkingFallback: Boolean = true): String {
    val safeModel = URLEncoder.encode(model.trim(), "UTF-8")
    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent"
    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = 20_000
      readTimeout = 90_000
      doOutput = true
      setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      setRequestProperty("x-goog-api-key", apiKey)
    }

    try {
      conn.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
        writer.write(body.toString())
      }

      val status = conn.responseCode
      val stream = if (status in 200..299) conn.inputStream else conn.errorStream
      val rawResponse = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

      if (status == 400 && allowThinkingFallback &&
        body.optJSONObject("generationConfig")?.has("thinkingConfig") == true &&
        rawResponse.contains("thinking", ignoreCase = true)
      ) {
        val retryBody = JSONObject(body.toString())
        retryBody.optJSONObject("generationConfig")?.remove("thinkingConfig")
        return postGenerateContent(apiKey, model, retryBody, allowThinkingFallback = false)
      }

      if (status in setOf(408, 429, 500, 502, 503, 504)) {
        val retryAfterSec = conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
        throw TransientGeminiException(
          message = when (status) {
            429 -> "Cuota temporal de Gemini alcanzada (HTTP 429)."
            503 -> "Alta demanda temporal en $model (HTTP 503)."
            else -> "Error temporal de servidor en $model (HTTP $status)."
          },
          retryAfterMs = retryAfterSec?.let { it * 1000L },
        )
      }
      if (status == 404) {
        val apiError = runCatching {
          JSONObject(rawResponse).optJSONObject("error")?.optString("message")
        }.getOrNull()
        throw ModelUnavailableException(apiError?.ifBlank { null } ?: "Modelo $model no disponible (HTTP 404).")
      }
      if (status == 400 || status == 401 || status == 403) {
        val apiError = runCatching {
          JSONObject(rawResponse).optJSONObject("error")?.optString("message")
        }.getOrNull()
        throw FatalGeminiAuthException(apiError?.ifBlank { null } ?: "Acceso denegado o API key inválida (HTTP $status).")
      }
      if (status !in 200..299) {
        val apiError = runCatching {
          JSONObject(rawResponse).optJSONObject("error")?.optString("message")
        }.getOrNull()
        throw IllegalStateException(apiError?.ifBlank { null } ?: "Error HTTP $status de Gemini.")
      }

      val root = JSONObject(rawResponse)
      val candidates = root.optJSONArray("candidates") ?: return ""
      if (candidates.length() == 0) return ""
      val firstCand = candidates.getJSONObject(0)
      val finishReason = firstCand.optString("finishReason", "")
      if (finishReason.equals("MAX_TOKENS", ignoreCase = true)) {
        throw OutputTruncatedException("La respuesta superó el límite de salida para este lote.")
      }
      val parts = firstCand.optJSONObject("content")?.optJSONArray("parts") ?: return ""
      val sb = StringBuilder()
      for (i in 0 until parts.length()) {
        val part = parts.getJSONObject(i)
        if (part.optBoolean("thought", false)) continue
        val t = part.optString("text", "")
        if (t.isNotEmpty()) sb.append(t)
      }
      return sb.toString()
    } finally {
      conn.disconnect()
    }
  }

  private fun isFatalAuthOrNetworkError(err: Throwable): Boolean {
    if (err is FatalGeminiAuthException || err is java.net.UnknownHostException) return true
    val msg = err.message.orEmpty().lowercase()
    return msg.contains("api key") || msg.contains("permission") || msg.contains("http 401") || msg.contains("http 403")
  }

  private class FatalGeminiAuthException(message: String) : Exception(message)
  private class TransientGeminiException(
    message: String,
    val retryAfterMs: Long? = null,
  ) : Exception(message)
  private class ModelUnavailableException(message: String) : Exception(message)
  private class OutputTruncatedException(message: String) : Exception(message)

  companion object {
    private const val MAX_NATIVE_PDF_BYTES = 10L * 1024L * 1024L
  }
}
