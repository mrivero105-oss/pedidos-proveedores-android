package com.pedidos.proveedores.domain.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class ProductImageCandidate(
  val title: String,
  val thumbnailUrl: String,
  val fullImageUrl: String,
  val source: String,
)

/**
 * Busca imágenes reales de productos por código de barras y/o nombre comercial usando fuentes públicas
 * gratuitas sin claves adicionales:
 * 1) Open Food Facts v2 por código de barras EAN/UPC (si está presente).
 * 2) Búsqueda web de imágenes (Bing Images Async) con thumbnails CDN rápidos.
 * 3) Respaldo en Open Food Facts Search-a-licious y Wikimedia Commons.
 *
 * Descarga la imagen elegida, la escala de forma segura en memoria (máx. 512px) y la guarda offline
 * en almacenamiento privado de la app para que funcione sin conexión al armar pedidos.
 */
class ProductImageSearcher(
  private val context: Context,
) {

  private val previewCache = object : LruCache<String, Bitmap>(8 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
  }

  suspend fun searchCandidates(
    productName: String,
    barcode: String = "",
    useExactQuery: Boolean = false,
    maxResults: Int = 12,
  ): List<ProductImageCandidate> = withContext(Dispatchers.IO) {
    val cleanQuery = if (useExactQuery) {
      productName.trim().replace(MULTI_SPACE_REGEX, " ")
    } else {
      cleanProductQuery(productName)
    }
    val digitsBarcode = barcode.filter { it.isDigit() }
    if (cleanQuery.isBlank() && digitsBarcode.length !in 8..14) {
      return@withContext emptyList()
    }

    val collected = mutableListOf<ProductImageCandidate>()
    val seenUrls = mutableSetOf<String>()

    fun addUnique(items: List<ProductImageCandidate>) {
      for (item in items) {
        val key = item.fullImageUrl.ifBlank { item.thumbnailUrl }.lowercase()
        if (key.isNotBlank() && seenUrls.add(key)) {
          collected.add(item)
          if (collected.size >= maxResults) return
        }
      }
    }

    // 1. Coincidencia exacta por código de barras EAN/UPC en Open Food Facts / Open Products Facts
    if (digitsBarcode.length in 8..14) {
      fetchBarcodeCandidate("https://world.openfoodfacts.org/api/v2/product/$digitsBarcode.json?fields=product_name,brands,image_front_small_url,image_front_url,image_url", "Código EAN")
        ?.let { addUnique(listOf(it)) }
      if (collected.isEmpty()) {
        fetchBarcodeCandidate("https://world.openproductsfacts.org/api/v2/product/$digitsBarcode.json?fields=product_name,brands,image_front_small_url,image_front_url,image_url", "Código EAN")
          ?.let { addUnique(listOf(it)) }
      }
    }

    // 2. Búsqueda web de imágenes de producto por nombre (alta cobertura en marcas venezolanas/LATAM)
    if (cleanQuery.isNotBlank() && collected.size < maxResults) {
      val searchTerm = if (useExactQuery) cleanQuery else "$cleanQuery producto"
      val bingResults = fetchBingCandidates(searchTerm, maxResults = maxResults)
      addUnique(bingResults)
    }

    // 3. Respaldo en Open Food Facts Search-a-licious si aún faltan candidatos
    if (cleanQuery.isNotBlank() && collected.size < 4) {
      val offResults = fetchOpenFoodFactsSearch(cleanQuery, maxResults = 6)
      addUnique(offResults)
    }

    // 4. Respaldo final en Wikimedia Commons
    if (cleanQuery.isNotBlank() && collected.size < 3) {
      val wikiResults = fetchWikimediaCandidates(cleanQuery, maxResults = 6)
      addUnique(wikiResults)
    }

    collected.take(maxResults)
  }

  suspend fun loadPreviewBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
    if (url.isBlank()) return@withContext null
    previewCache.get(url)?.let { if (!it.isRecycled) return@withContext it }

    val bytes = downloadBytesSafe(url = url, maxBytes = MAX_PREVIEW_BYTES, timeoutMs = 8_000)
      ?: return@withContext null
    val bmp = decodeScaledBitmapFromBytes(bytes, maxDimension = 320) ?: return@withContext null
    previewCache.put(url, bmp)
    bmp
  }

  suspend fun downloadAndSaveProductImage(
    proveedorId: Long,
    candidate: ProductImageCandidate,
  ): String = withContext(Dispatchers.IO) {
    // Intenta primero la imagen principal y, si el sitio bloquea hotlink o falla, usa el thumbnail CDN confiable
    val urlsToTry = listOf(candidate.fullImageUrl, candidate.thumbnailUrl)
      .map { it.trim() }
      .filter { it.startsWith("https://", ignoreCase = true) }
      .distinct()

    var decoded: Bitmap? = null
    for (url in urlsToTry) {
      val bytes = downloadBytesSafe(url = url, maxBytes = MAX_DOWNLOAD_BYTES, timeoutMs = 12_000) ?: continue
      val bmp = decodeScaledBitmapFromBytes(bytes, maxDimension = 512)
      if (bmp != null) {
        decoded = bmp
        break
      }
    }

    val finalBitmap = decoded ?: error("No se pudo descargar una imagen válida para este producto.")
    try {
      val outDir = File(context.filesDir, "catalogos/prov_$proveedorId/web_thumbs").apply { mkdirs() }
      val uniqueSuffix = UUID.randomUUID().toString().take(8)
      val outFile = File(outDir, "web_${System.currentTimeMillis()}_$uniqueSuffix.jpg")
      FileOutputStream(outFile).use { fos ->
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos)
      }
      outFile.absolutePath
    } finally {
      finalBitmap.recycle()
    }
  }

  private fun fetchBarcodeCandidate(url: String, source: String): ProductImageCandidate? {
    val raw = httpGetText(url, userAgent = APP_USER_AGENT, timeoutMs = 6_000) ?: return null
    return parseOpenFoodFactsBarcodeJson(raw, source)
  }

  private fun fetchBingCandidates(query: String, maxResults: Int): List<ProductImageCandidate> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = "https://www.bing.com/images/async?q=$encoded&first=0&count=${maxResults.coerceIn(6, 20)}&mmasync=1"
    val html = httpGetText(url, userAgent = MOBILE_BROWSER_UA, timeoutMs = 10_000) ?: return emptyList()
    return parseBingAsyncHtml(html, maxResults = maxResults)
  }

  private fun fetchOpenFoodFactsSearch(query: String, maxResults: Int): List<ProductImageCandidate> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = "https://search.openfoodfacts.org/search?q=$encoded&page_size=$maxResults&fields=code,product_name,brands,image_front_small_url,image_front_url"
    val json = httpGetText(url, userAgent = APP_USER_AGENT, timeoutMs = 8_000) ?: return emptyList()
    return parseOpenFoodFactsSearchJson(json, maxResults = maxResults)
  }

  private fun fetchWikimediaCandidates(query: String, maxResults: Int): List<ProductImageCandidate> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6&gsrsearch=$encoded&gsrlimit=$maxResults&prop=imageinfo&iiprop=url&iiurlwidth=400&format=json"
    val json = httpGetText(url, userAgent = APP_USER_AGENT, timeoutMs = 8_000) ?: return emptyList()
    return parseWikimediaCommonsJson(json, maxResults = maxResults)
  }

  private fun httpGetText(url: String, userAgent: String, timeoutMs: Int): String? {
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        instanceFollowRedirects = true
        connectTimeout = timeoutMs
        readTimeout = timeoutMs
        setRequestProperty("User-Agent", userAgent)
        setRequestProperty("Accept-Language", "es-VE,es;q=0.9,en;q=0.7")
      }
      val code = conn.responseCode
      if (code !in 200..299) return null
      conn.inputStream.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (true) {
          val r = input.read(buf)
          if (r == -1) break
          total += r
          if (total > MAX_TEXT_RESPONSE_BYTES) break
          out.write(buf, 0, r)
        }
        out.toString(Charsets.UTF_8.name())
      }
    } catch (_: Exception) {
      null
    } finally {
      conn?.disconnect()
    }
  }

  private fun downloadBytesSafe(url: String, maxBytes: Int, timeoutMs: Int): ByteArray? {
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        instanceFollowRedirects = true
        connectTimeout = timeoutMs
        readTimeout = timeoutMs
        setRequestProperty("User-Agent", MOBILE_BROWSER_UA)
        setRequestProperty("Accept", "image/webp,image/jpeg,image/png,image/*;q=0.8")
      }
      val code = conn.responseCode
      if (code !in 200..299) return null
      val contentType = conn.contentType.orEmpty().lowercase()
      if (contentType.contains("text/html") || contentType.contains("svg")) return null

      conn.inputStream.use { input ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
          val read = input.read(buf)
          if (read == -1) break
          total += read
          if (total > maxBytes) return null
          out.write(buf, 0, read)
        }
        if (total < 256) null else out.toByteArray()
      }
    } catch (_: Exception) {
      null
    } finally {
      conn?.disconnect()
    }
  }

  private fun decodeScaledBitmapFromBytes(bytes: ByteArray, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > maxDimension * 2 || bounds.outHeight / sample > maxDimension * 2) {
      sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null

    val maxSide = maxOf(raw.width, raw.height)
    if (maxSide <= maxDimension) return raw

    val ratio = maxDimension.toFloat() / maxSide.toFloat()
    val targetW = (raw.width * ratio).toInt().coerceAtLeast(1)
    val targetH = (raw.height * ratio).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
    if (scaled != raw) raw.recycle()
    return scaled
  }

  companion object {
    private const val APP_USER_AGENT = "IsaacOrders-Android/1.5"
    private const val MOBILE_BROWSER_UA =
      "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"
    private const val MAX_PREVIEW_BYTES = 1_500_000
    private const val MAX_DOWNLOAD_BYTES = 5_000_000

    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val PAREN_PACK_REGEX = Regex(
      """\((?:[^)]*(?:bulto|caja|pack|fardo|display|paquete|estuche|docena|und|uds?|u\b|kg|x\s*\d+)[^)]*)\)""",
      RegexOption.IGNORE_CASE,
    )
    private val INLINE_PACK_REGEX = Regex(
      """\b(?:bulto|caja|fardo|display|paquete|pack|estuche|caja\s+master)\s*(?:de|x|×|\*)?\s*\d{1,3}\s*(?:unds?|uds?|unidades?|u|pzas?)?\b""",
      RegexOption.IGNORE_CASE,
    )
    private val TRAILING_MULTIPLIER_REGEX = Regex(
      """(?:(?<=\s)|^)[x×*]\s*\d{1,3}\s*(?:unds?|uds?|u)?\b""",
      RegexOption.IGNORE_CASE,
    )
    private val PRICE_NOISE_REGEX = Regex(
      """(?i)(?:us\$|\$|usd|bs\.?[sd]?|ves|ref\.?)\s*\d+(?:[.,]\d+)?|\bc/u\b|\+?\s*iva\b""",
    )
    private val SYMBOL_NOISE_REGEX = Regex("""[*_~|`•▪▫➤►✅🔥⭐#]+""")
    private val EDGE_PUNCTUATION_REGEX = Regex("""^[\s\-–—/|:,;]+|[\s\-–—/|:,;]+$""")
    private val BING_M_ATTR_REGEX = Regex("""\bm="([^"]+)"""")
    private val lenientJson = Json { ignoreUnknownKeys = true }

    private fun JsonObject.str(key: String): String =
      this[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

    /**
     * Indica si un producto carece de foto individual real (sin imagen o solo con captura genérica de página PDF).
     */
    fun needsIndividualPhoto(imagePath: String?): Boolean {
      if (imagePath.isNullOrBlank()) return true
      val fileName = File(imagePath).name.lowercase()
      return fileName.startsWith("page_")
    }

    /**
     * Limpia el nombre del producto eliminando ruido mayorista (bultos, cajas, precios, símbolos)
     * para maximizar la relevancia al buscar fotos reales del producto por su nombre.
     */
    fun cleanProductQuery(rawName: String): String {
      var text = rawName.trim()
      if (text.isBlank()) return ""
      text = PAREN_PACK_REGEX.replace(text, " ")
      text = INLINE_PACK_REGEX.replace(text, " ")
      text = TRAILING_MULTIPLIER_REGEX.replace(text, " ")
      text = PRICE_NOISE_REGEX.replace(text, " ")
      text = SYMBOL_NOISE_REGEX.replace(text, " ")
      text = text.replace(MULTI_SPACE_REGEX, " ").trim()
      text = EDGE_PUNCTUATION_REGEX.replace(text, "").trim()
      return text.ifBlank { rawName.trim().take(60) }.take(80)
    }

    fun decodeHtmlEntities(raw: String): String {
      return raw
        .replace("&quot;", "\"")
        .replace("&#34;", "\"")
        .replace("&amp;", "&")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&#x2F;", "/")
        .replace("&#47;", "/")
    }

    fun parseBingAsyncHtml(html: String, maxResults: Int = 12): List<ProductImageCandidate> {
      if (html.isBlank()) return emptyList()
      val results = mutableListOf<ProductImageCandidate>()
      val seen = mutableSetOf<String>()

      for (match in BING_M_ATTR_REGEX.findAll(html)) {
        val decoded = decodeHtmlEntities(match.groupValues[1])
        if (!decoded.startsWith("{")) continue
        val obj = runCatching { lenientJson.parseToJsonElement(decoded).jsonObject }.getOrNull() ?: continue
        val murl = obj.str("murl")
        val turl = obj.str("turl")
        val title = obj.str("t").ifBlank { obj.str("desc") }

        val preview = turl.ifBlank { murl }
        val full = murl.ifBlank { turl }
        if (!isUsableImageUrl(preview) && !isUsableImageUrl(full)) continue
        if (full.lowercase().endsWith(".svg")) continue

        val key = full.lowercase()
        if (seen.add(key)) {
          results.add(
            ProductImageCandidate(
              title = title.ifBlank { "Imagen web" },
              thumbnailUrl = if (isUsableImageUrl(preview)) preview else full,
              fullImageUrl = if (isUsableImageUrl(full)) full else preview,
              source = "Web",
            )
          )
          if (results.size >= maxResults) break
        }
      }
      return results
    }

    fun parseOpenFoodFactsBarcodeJson(
      rawJson: String,
      sourceLabel: String = "Código EAN",
    ): ProductImageCandidate? {
      val root = runCatching { lenientJson.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
      val status = root["status"]?.jsonPrimitive?.intOrNull ?: 0
      if (status != 1) return null
      val prod = root["product"] as? JsonObject ?: return null
      val thumb = prod.str("image_front_small_url")
      val full = prod.str("image_front_url")
        .ifBlank { prod.str("image_url") }
        .ifBlank { thumb }
      if (!isUsableImageUrl(full)) return null

      val name = prod.str("product_name")
      val brand = prod.str("brands")
      val label = listOf(name, brand).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Producto verificado" }
      return ProductImageCandidate(
        title = label,
        thumbnailUrl = if (isUsableImageUrl(thumb)) thumb else full,
        fullImageUrl = full,
        source = sourceLabel,
      )
    }

    fun parseOpenFoodFactsSearchJson(rawJson: String, maxResults: Int = 8): List<ProductImageCandidate> {
      val root = runCatching { lenientJson.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
      val hits = (root["hits"] as? JsonArray) ?: (root["products"] as? JsonArray) ?: return emptyList()
      val results = mutableListOf<ProductImageCandidate>()
      for (elem in hits) {
        val obj = elem as? JsonObject ?: continue
        val thumb = obj.str("image_front_small_url")
        val full = obj.str("image_front_url")
          .ifBlank { obj.str("image_url") }
          .ifBlank { thumb }
        if (!isUsableImageUrl(full)) continue
        val name = obj.str("product_name")
        val brand = obj.str("brands").replace("xx:", "").trim()
        val title = listOf(name, brand).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "OpenFoodFacts" }
        results.add(
          ProductImageCandidate(
            title = title,
            thumbnailUrl = if (isUsableImageUrl(thumb)) thumb else full,
            fullImageUrl = full,
            source = "Catálogo OFF",
          )
        )
        if (results.size >= maxResults) break
      }
      return results
    }

    fun parseWikimediaCommonsJson(rawJson: String, maxResults: Int = 6): List<ProductImageCandidate> {
      val root = runCatching { lenientJson.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
      val pages = (root["query"] as? JsonObject)?.get("pages") as? JsonObject ?: return emptyList()
      val results = mutableListOf<ProductImageCandidate>()
      for ((_, pageElem) in pages) {
        val page = pageElem as? JsonObject ?: continue
        val title = page.str("title").removePrefix("File:").substringBeforeLast('.').trim()
        val infoArr = page["imageinfo"] as? JsonArray ?: continue
        val info = infoArr.firstOrNull() as? JsonObject ?: continue
        val thumb = info.str("thumburl")
        val full = info.str("url")
        val bestUrl = if (full.lowercase().endsWith(".svg")) thumb else full.ifBlank { thumb }
        val previewUrl = thumb.ifBlank { bestUrl }
        if (!isUsableImageUrl(bestUrl) || !isUsableImageUrl(previewUrl)) continue
        results.add(
          ProductImageCandidate(
            title = title.ifBlank { "Wikimedia" },
            thumbnailUrl = previewUrl,
            fullImageUrl = bestUrl,
            source = "Wikimedia",
          )
        )
        if (results.size >= maxResults) break
      }
      return results
    }

    private const val MAX_TEXT_RESPONSE_BYTES = 2 * 1024 * 1024

    private fun isUsableImageUrl(url: String): Boolean {
      if (url.isBlank()) return false
      val lower = url.lowercase()
      return lower.startsWith("https://") && !lower.startsWith("data:")
    }
  }
}
