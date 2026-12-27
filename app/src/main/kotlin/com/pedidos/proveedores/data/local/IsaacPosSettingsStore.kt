package com.pedidos.proveedores.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class IsaacPosSettings(
  val supabaseUrl: String = DEFAULT_SUPABASE_URL,
  val publishableKey: String = "",
  val lowStockThreshold: Double = 5.0,
  val lastSyncMillis: Long? = null,
  val authEmail: String = "",
  val authAccessToken: String = "",
  val authRefreshToken: String = "",
) {
  val isConfigured: Boolean
    get() = supabaseUrl.isNotBlank() && publishableKey.isNotBlank()

  val hasAuthSession: Boolean
    get() = authAccessToken.isNotBlank()

  companion object {
    const val DEFAULT_SUPABASE_URL = "https://puvqiipussyktfmgafgv.supabase.co"
  }
}

/**
 * Almacena la URL de Supabase y la clave publishable de solo lectura únicamente en las
 * preferencias privadas del teléfono del usuario. Nunca se incluye ninguna clave en el código fuente.
 */
class IsaacPosSettingsStore(context: Context) {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _settings = MutableStateFlow(load())
  val settings: StateFlow<IsaacPosSettings> = _settings.asStateFlow()

  private fun load(): IsaacPosSettings {
    val lastSync = prefs.getLong(KEY_LAST_SYNC, -1L).takeIf { it > 0L }
    val rawStoredKey = prefs.getString(KEY_API_KEY, "").orEmpty()
    val plainKey = SecureSecretBox.decrypt(rawStoredKey)
    if (plainKey.isNotBlank() && !SecureSecretBox.isEncrypted(rawStoredKey)) {
      SecureSecretBox.encryptChecked(plainKey).onSuccess { enc ->
        prefs.edit().putString(KEY_API_KEY, enc).apply()
      }
    }
    val threshold = if (prefs.contains(KEY_LOW_STOCK_BITS)) {
      Double.fromBits(prefs.getLong(KEY_LOW_STOCK_BITS, 5.0.toRawBits())).takeIf { it.isFinite() } ?: 5.0
    } else {
      prefs.getFloat(KEY_LOW_STOCK, 5f).toDouble()
    }
    val rawAccess = prefs.getString(KEY_AUTH_ACCESS, "").orEmpty()
    val plainAccess = SecureSecretBox.decrypt(rawAccess)
    val rawRefresh = prefs.getString(KEY_AUTH_REFRESH, "").orEmpty()
    val plainRefresh = SecureSecretBox.decrypt(rawRefresh)
    return IsaacPosSettings(
      supabaseUrl = prefs.getString(KEY_URL, IsaacPosSettings.DEFAULT_SUPABASE_URL)
        ?.takeIf { it.isNotBlank() }
        ?: IsaacPosSettings.DEFAULT_SUPABASE_URL,
      publishableKey = plainKey,
      lowStockThreshold = threshold,
      lastSyncMillis = lastSync,
      authEmail = prefs.getString(KEY_AUTH_EMAIL, "").orEmpty(),
      authAccessToken = plainAccess,
      authRefreshToken = plainRefresh,
    )
  }

  fun saveAuthSession(email: String, accessToken: String, refreshToken: String) {
    val encAccess = if (accessToken.isNotBlank()) SecureSecretBox.encryptChecked(accessToken).getOrThrow() else ""
    val encRefresh = if (refreshToken.isNotBlank()) SecureSecretBox.encryptChecked(refreshToken).getOrThrow() else ""
    prefs.edit()
      .putString(KEY_AUTH_EMAIL, email.trim())
      .putString(KEY_AUTH_ACCESS, encAccess)
      .putString(KEY_AUTH_REFRESH, encRefresh)
      .apply()
    _settings.value = _settings.value.copy(
      authEmail = email.trim(),
      authAccessToken = accessToken,
      authRefreshToken = refreshToken,
    )
  }

  fun clearAuthSession() {
    prefs.edit()
      .remove(KEY_AUTH_ACCESS)
      .remove(KEY_AUTH_REFRESH)
      .apply()
    _settings.value = _settings.value.copy(authAccessToken = "", authRefreshToken = "")
  }

  fun save(supabaseUrl: String, publishableKey: String, lowStockThreshold: Double = 5.0) {
    val cleanUrl = supabaseUrl.trim().trimEnd('/').ifBlank { IsaacPosSettings.DEFAULT_SUPABASE_URL }
    val cleanKey = publishableKey.trim()
    val cleanThreshold = lowStockThreshold.coerceAtLeast(0.0)
    val storedKey = if (cleanKey.isNotBlank()) {
      SecureSecretBox.encryptChecked(cleanKey).getOrElse {
        throw IllegalStateException("No se pudo cifrar la clave de Supabase con Android Keystore.", it)
      }
    } else ""
    prefs.edit()
      .putString(KEY_URL, cleanUrl)
      .putString(KEY_API_KEY, storedKey)
      .putLong(KEY_LOW_STOCK_BITS, cleanThreshold.toRawBits())
      .putFloat(KEY_LOW_STOCK, cleanThreshold.toFloat())
      .apply()
    _settings.value = _settings.value.copy(
      supabaseUrl = cleanUrl,
      publishableKey = cleanKey,
      lowStockThreshold = cleanThreshold,
    )
  }

  fun markSyncedNow() {
    val now = System.currentTimeMillis()
    prefs.edit().putLong(KEY_LAST_SYNC, now).apply()
    _settings.value = _settings.value.copy(lastSyncMillis = now)
  }

  fun clearKey() {
    prefs.edit().remove(KEY_API_KEY).apply()
    _settings.value = _settings.value.copy(publishableKey = "")
  }

  companion object {
    private const val PREFS_NAME = "pedidos_isaac_pos_settings"
    private const val KEY_URL = "supabase_url"
    private const val KEY_API_KEY = "supabase_publishable_key"
    private const val KEY_LOW_STOCK = "low_stock_threshold"
    private const val KEY_LOW_STOCK_BITS = "low_stock_threshold_bits"
    private const val KEY_LAST_SYNC = "last_sync_millis"
    private const val KEY_AUTH_EMAIL = "supabase_auth_email"
    private const val KEY_AUTH_ACCESS = "supabase_auth_access_token"
    private const val KEY_AUTH_REFRESH = "supabase_auth_refresh_token"
  }
}
