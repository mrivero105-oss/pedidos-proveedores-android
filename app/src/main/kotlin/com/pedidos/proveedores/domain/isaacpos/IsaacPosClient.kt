package com.pedidos.proveedores.domain.isaacpos

import com.pedidos.proveedores.domain.model.IsaacPosProducto
import com.pedidos.proveedores.domain.model.SyncHeartbeat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Cliente REST hacia Supabase (PostgREST) para Isaac POS.
 * Enfoque 100% proveedores:
 * - Consulta `cloud_proveedores` (activos) para traer todos los proveedores de Isaac POS.
 * - Consulta `v_isaac_pos_productos_por_proveedor` para traer tanto los productos vinculados
 *   a proveedores como los productos aún "Sin proveedor" en Isaac POS (sin usar categorías como proveedores).
 * - Sincroniza asignaciones producto -> proveedor hacia el servidor mediante la RPC controlada
 *   `rpc_assign_products_to_provider` (principio de mínimo privilegio, sin tocar `cloud_productos`).
 * - Soporta tanto claves modernas `sb_publishable_...` como claves legacy `anon` JWT.
 */
class IsaacPosClient {

  data class FetchResult(
    val productos: List<IsaacPosProducto>,
    val proveedores: List<RemoteProviderSeed> = emptyList(),
    val sourceLabel: String,
    val usedProviderView: Boolean,
  )

  data class PushAssignmentResult(
    val proveedorNombre: String,
    val productosSincronizados: Int,
  )

  data class AuthSession(
    val email: String,
    val accessToken: String,
    val refreshToken: String,
  )

  private val rpcJson = Json { ignoreUnknownKeys = true; isLenient = true }

  suspend fun signInWithPassword(
    supabaseUrl: String,
    apiKey: String,
    email: String,
    password: String,
  ): Result<AuthSession> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = validateBaseUrl(supabaseUrl)
      val key = apiKey.trim()
      val cleanEmail = email.trim()
      require(key.isNotEmpty() && cleanEmail.isNotEmpty() && password.isNotEmpty()) {
        "Completa URL, clave Publishable, correo y contraseña."
      }
      val payload = buildJsonObject {
        put("email", cleanEmail)
        put("password", password)
      }.toString()
      val resp = httpPostJson(
        url = "$baseUrl/auth/v1/token?grant_type=password",
        apiKey = key,
        jsonBody = payload,
      )
      if (resp.status !in 200..299) {
        error(buildHttpErrorMessage(resp.status, resp.body))
      }
      val obj = rpcJson.parseToJsonElement(resp.body).jsonObject
      val access = obj["access_token"]?.jsonPrimitive?.contentOrNull.orEmpty()
      val refresh = obj["refresh_token"]?.jsonPrimitive?.contentOrNull.orEmpty()
      require(access.isNotBlank()) { "Supabase Auth no devolvió un token válido." }
      AuthSession(email = cleanEmail, accessToken = access, refreshToken = refresh)
    }
  }

  suspend fun fetchLatestSyncHeartbeat(
    supabaseUrl: String,
    apiKey: String,
    bearerToken: String = "",
  ): SyncHeartbeat? = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = validateBaseUrl(supabaseUrl)
      val key = apiKey.trim()
      if (key.isEmpty()) return@runCatching null
      val resp = httpGet(
        url = "$baseUrl/rest/v1/cloud_sync_runs?select=source,status,products_synced,suppliers_synced,message,finished_at&order=finished_at.desc&limit=1",
        apiKey = key,
        bearerToken = bearerToken,
      )
      if (resp.status !in 200..299) return@runCatching null
      val arr = rpcJson.parseToJsonElement(resp.body).jsonArray
      val first = arr.firstOrNull()?.jsonObject ?: return@runCatching null
      val finishedIso = first["finished_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
      val finishedMs = runCatching { Instant.parse(finishedIso).toEpochMilli() }.getOrDefault(0L)
      SyncHeartbeat(
        source = first["source"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "pc" },
        status = first["status"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "ok" },
        lastRunAtMillis = finishedMs,
        productsSynced = first["products_synced"]?.jsonPrimitive?.intOrNull ?: 0,
        suppliersSynced = first["suppliers_synced"]?.jsonPrimitive?.intOrNull ?: 0,
        message = first["message"]?.jsonPrimitive?.contentOrNull.orEmpty(),
      )
    }.getOrNull()
  }

  suspend fun testConnection(
    supabaseUrl: String,
    apiKey: String,
    bearerToken: String = "",
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = validateBaseUrl(supabaseUrl)
      val key = apiKey.trim()
      require(key.isNotEmpty()) { "Ingresa la clave Publishable o Anon de Supabase." }

      val provResp = httpGet(
        url = "$baseUrl/rest/v1/cloud_proveedores?select=id&activo=eq.true&limit=1",
        apiKey = key,
        bearerToken = bearerToken,
      )
      val viewResp = httpGet(
        url = "$baseUrl/rest/v1/v_isaac_pos_productos_por_proveedor?select=producto_id&limit=1",
        apiKey = key,
        bearerToken = bearerToken,
      )
      if (provResp.status in 200..299 && viewResp.status in 200..299) {
        return@runCatching "Conexión exitosa con Isaac POS (proveedores y productos sin proveedor)"
      }

      val errResp = if (provResp.status !in 200..299) provResp else viewResp
      error(buildHttpErrorMessage(errResp.status, errResp.body))
    }
  }

  suspend fun fetchAllProducts(
    supabaseUrl: String,
    apiKey: String,
    bearerToken: String = "",
    defaultLowStock: Double = 5.0,
    onProgress: (fetchedCount: Int, statusText: String) -> Unit = { _, _ -> },
  ): FetchResult = withContext(Dispatchers.IO) {
    val baseUrl = validateBaseUrl(supabaseUrl)
    val key = apiKey.trim()
    require(key.isNotEmpty()) { "Configura tu clave Publishable o Anon de Supabase." }

    // 1. Traer todos los proveedores activos de Isaac POS (incluso los que aún no tienen productos)
    onProgress(0, "Descargando proveedores de Isaac POS...")
    val providersResp = httpGet(
      url = "$baseUrl/rest/v1/cloud_proveedores?select=nombre,telefono_whatsapp,notas,activo&activo=eq.true&order=nombre.asc",
      apiKey = key,
      bearerToken = bearerToken,
    )
    if (providersResp.status !in 200..299 && providersResp.status != 404) {
      error(buildHttpErrorMessage(providersResp.status, providersResp.body))
    }
    val remoteProviders = if (providersResp.status in 200..299) {
      IsaacPosJsonParser.parseProvidersArray(providersResp.body)
    } else {
      emptyList()
    }

    // 2. Traer todos los productos reales de Isaac POS (con proveedor y sin proveedor)
    onProgress(0, "Descargando productos de Isaac POS (${remoteProviders.size} prov. + sin proveedor)...")
    val allProducts = fetchPaginated(
      baseUrl = baseUrl,
      resourcePath = "v_isaac_pos_productos_por_proveedor?select=*&order=proveedor_nombre.asc.nullslast,producto_nombre.asc",
      apiKey = key,
      bearerToken = bearerToken,
      defaultLowStock = defaultLowStock,
      onProgress = onProgress,
    )

    if (allProducts != null) {
      return@withContext FetchResult(
        productos = allProducts,
        proveedores = remoteProviders,
        sourceLabel = "cloud_proveedores + v_isaac_pos_productos_por_proveedor (todos)",
        usedProviderView = true,
      )
    }

    error("No se encontró la vista de proveedores en Supabase. Aplica el script SQL de proveedores de Isaac POS.")
  }

  suspend fun pushProviderAssignment(
    supabaseUrl: String,
    apiKey: String,
    proveedorNombre: String,
    productoIds: List<String>,
    telefonoWhatsApp: String = "",
    notas: String = "",
    unidadPedido: String? = null,
    costoUnitario: Double? = null,
    replaceExisting: Boolean = true,
    bearerToken: String = "",
  ): Result<PushAssignmentResult> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = validateBaseUrl(supabaseUrl)
      val key = apiKey.trim()
      require(key.isNotEmpty()) { "Configura tu clave Publishable o Anon de Supabase." }
      val cleanProv = proveedorNombre.trim()
      require(cleanProv.isNotEmpty()) { "El nombre del proveedor está vacío." }
      val cleanIds = productoIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
      require(cleanIds.isNotEmpty()) { "No hay productos de Isaac POS para sincronizar." }

      var totalSynced = 0
      for (chunk in cleanIds.chunked(200)) {
        val payload = buildJsonObject {
          put("p_proveedor_nombre", cleanProv)
          put("p_telefono_whatsapp", telefonoWhatsApp.trim())
          put("p_notas", notas.trim())
          putJsonArray("p_producto_ids") {
            chunk.forEach { add(it) }
          }
          if (!unidadPedido.isNullOrBlank()) put("p_unidad_pedido", unidadPedido.trim())
          if (costoUnitario != null && costoUnitario >= 0.0) put("p_costo_unitario", costoUnitario)
          put("p_replace_existing", replaceExisting)
        }.toString()

        val resp = httpPostJson(
          url = "$baseUrl/rest/v1/rpc/rpc_assign_products_to_provider",
          apiKey = key,
          jsonBody = payload,
          bearerToken = bearerToken,
        )
        if (resp.status == 404) {
          error("Falta aplicar el script supabase/003_sync_asignaciones_proveedores.sql en Supabase para guardar en el servidor.")
        }
        if (resp.status !in 200..299) {
          error(buildHttpErrorMessage(resp.status, resp.body))
        }
        val assigned = runCatching {
          rpcJson.parseToJsonElement(resp.body).jsonObject["productos_asignados"]?.jsonPrimitive?.intOrNull
        }.getOrNull() ?: chunk.size
        totalSynced += assigned
      }

      PushAssignmentResult(
        proveedorNombre = cleanProv,
        productosSincronizados = totalSynced,
      )
    }
  }

  /**
   * Devuelve null únicamente si el recurso no existe (404). Para errores de autenticación/red lanza excepción.
   */
  private fun fetchPaginated(
    baseUrl: String,
    resourcePath: String,
    apiKey: String,
    bearerToken: String = "",
    defaultLowStock: Double,
    onProgress: (fetchedCount: Int, statusText: String) -> Unit,
  ): List<IsaacPosProducto>? {
    val pageSize = 500
    var offset = 0
    val all = mutableListOf<IsaacPosProducto>()
    val syncNow = System.currentTimeMillis()

    while (offset < 25_000) {
      val rangeHeader = "$offset-${offset + pageSize - 1}"
      val resp = httpGet(
        url = "$baseUrl/rest/v1/$resourcePath",
        apiKey = apiKey,
        bearerToken = bearerToken,
        rangeHeader = rangeHeader,
      )

      if (resp.status == 404 && offset == 0) {
        return null
      }
      if (resp.status == 416) {
        // Range Not Satisfiable = ya llegamos al final exacto de los registros
        break
      }
      if (resp.status !in 200..299) {
        error(buildHttpErrorMessage(resp.status, resp.body))
      }

      val batch = IsaacPosJsonParser.parseProductsArray(
        rawJson = resp.body,
        defaultLowStock = defaultLowStock,
        syncTimestamp = syncNow,
      )
      all.addAll(batch)
      onProgress(all.size, "Descargados ${all.size} productos de Isaac POS...")

      if (batch.size < pageSize) break
      offset += pageSize
    }

    return all
  }

  private data class HttpResp(val status: Int, val body: String)

  private fun httpGet(
    url: String,
    apiKey: String,
    bearerToken: String = "",
    rangeHeader: String? = null,
  ): HttpResp {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 15_000
      readTimeout = 30_000
      setRequestProperty("apikey", apiKey)
      when {
        bearerToken.isNotBlank() -> setRequestProperty("Authorization", "Bearer $bearerToken")
        apiKey.startsWith("eyJ") -> setRequestProperty("Authorization", "Bearer $apiKey")
      }
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Range-Unit", "items")
      if (rangeHeader != null) {
        setRequestProperty("Range", rangeHeader)
      }
    }
    return try {
      val status = conn.responseCode
      val stream = if (status in 200..299) conn.inputStream else conn.errorStream
      val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
      HttpResp(status = status, body = body)
    } finally {
      conn.disconnect()
    }
  }

  private fun httpPostJson(
    url: String,
    apiKey: String,
    jsonBody: String,
    bearerToken: String = "",
  ): HttpResp {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = 15_000
      readTimeout = 30_000
      doOutput = true
      setRequestProperty("apikey", apiKey)
      when {
        bearerToken.isNotBlank() -> setRequestProperty("Authorization", "Bearer $bearerToken")
        apiKey.startsWith("eyJ") -> setRequestProperty("Authorization", "Bearer $apiKey")
      }
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Content-Type", "application/json; charset=UTF-8")
    }
    return try {
      conn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(jsonBody) }
      val status = conn.responseCode
      val stream = if (status in 200..299) conn.inputStream else conn.errorStream
      val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
      HttpResp(status = status, body = body)
    } finally {
      conn.disconnect()
    }
  }

  private fun validateBaseUrl(raw: String): String {
    val clean = raw.trim().trimEnd('/')
    require(clean.startsWith("https://")) { "La URL de Supabase debe comenzar con https://" }
    return clean
  }

  private fun buildHttpErrorMessage(status: Int, body: String): String {
    val detail = runCatching {
      val obj = rpcJson.parseToJsonElement(body).jsonObject
      obj["message"]?.jsonPrimitive?.content ?: obj["hint"]?.jsonPrimitive?.content
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: body.trim().take(120).takeIf { it.isNotBlank() }
    return when (status) {
      401, 403 -> "Acceso denegado (HTTP $status)${if (detail != null) ": $detail" else ". Verifica la clave Publishable o Anon de Supabase y permisos RLS."}"
      else -> "Error HTTP $status al conectar con Supabase${if (detail != null) ": $detail" else "."}"
    }
  }
}
