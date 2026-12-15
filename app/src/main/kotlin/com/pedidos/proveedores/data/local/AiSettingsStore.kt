package com.pedidos.proveedores.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AiSettings(
  val geminiApiKey: String = "",
  val geminiModel: String = DEFAULT_MODEL,
) {
  val isConfigured: Boolean
    get() = geminiApiKey.isNotBlank()

  companion object {
    const val DEFAULT_MODEL = "gemini-flash-lite-latest"
    val AVAILABLE_MODELS = listOf(
      "gemini-flash-lite-latest" to "Gemini Flash-Lite Latest (Recomendado · rápido y mayor cuota gratis)",
      "gemini-flash-latest" to "Gemini Flash Latest (Máxima precisión · siempre actualizado)",
      "gemini-3.5-flash-lite" to "Gemini 3.5 Flash-Lite (Estable · gratis)",
    )

    fun migrateLegacyModel(raw: String?): String {
      val trimmed = raw?.trim().orEmpty()
      return when {
        trimmed.isBlank() -> DEFAULT_MODEL
        trimmed.equals("gemini-2.5-flash", ignoreCase = true) -> "gemini-flash-latest"
        trimmed.equals("gemini-2.5-flash-lite", ignoreCase = true) -> "gemini-flash-lite-latest"
        else -> trimmed
      }
    }
  }
}

/**
 * Almacena la clave API gratuita de Google AI Studio únicamente de forma local
 * en las preferencias privadas del teléfono. Nunca se incluye en el código fuente.
 */
class AiSettingsStore(context: Context) {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _settings = MutableStateFlow(load())
  val settings: StateFlow<AiSettings> = _settings.asStateFlow()

  private fun load(): AiSettings {
    val rawModel = prefs.getString(KEY_MODEL, AiSettings.DEFAULT_MODEL)
    val migratedModel = AiSettings.migrateLegacyModel(rawModel)
    val rawStoredKey = prefs.getString(KEY_API_KEY, "").orEmpty()
    val plainKey = SecureSecretBox.decrypt(rawStoredKey)

    val editor = prefs.edit()
    var dirty = false
    if (rawModel != null && migratedModel != rawModel) {
      editor.putString(KEY_MODEL, migratedModel)
      dirty = true
    }
    // Migración transparente: cifrar claves heredadas en texto plano con Android Keystore
    if (plainKey.isNotBlank() && !SecureSecretBox.isEncrypted(rawStoredKey)) {
      SecureSecretBox.encryptChecked(plainKey).onSuccess { enc ->
        editor.putString(KEY_API_KEY, enc)
        dirty = true
      }
    }
    if (dirty) editor.apply()

    return AiSettings(
      geminiApiKey = plainKey,
      geminiModel = migratedModel,
    )
  }

  fun save(apiKey: String, model: String) {
    val cleanKey = apiKey.trim()
    val cleanModel = AiSettings.migrateLegacyModel(model)
    val storedKey = if (cleanKey.isNotBlank()) {
      SecureSecretBox.encryptChecked(cleanKey).getOrElse {
        throw IllegalStateException("No se pudo cifrar la API Key de Gemini con Android Keystore.", it)
      }
    } else ""
    prefs.edit()
      .putString(KEY_API_KEY, storedKey)
      .putString(KEY_MODEL, cleanModel)
      .apply()
    _settings.value = AiSettings(geminiApiKey = cleanKey, geminiModel = cleanModel)
  }

  fun clearKey() {
    prefs.edit().remove(KEY_API_KEY).apply()
    _settings.value = _settings.value.copy(geminiApiKey = "")
  }

  companion object {
    private const val PREFS_NAME = "pedidos_ai_settings"
    private const val KEY_API_KEY = "gemini_api_key"
    private const val KEY_MODEL = "gemini_model"
  }
}
