package com.pedidos.proveedores.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PricingSettings(
  val tasaBsPorUsd: Double = 0.0,
  val tasaUpdatedAtMillis: Long? = null,
  val tasaSourceLabel: String = "",
  val defaultIvaPercent: Double = 16.0,
  val minOptimalSavingsPercent: Double = 3.0,
) {
  val hasValidExchangeRate: Boolean
    get() = tasaBsPorUsd > 0.0 && tasaBsPorUsd.isFinite()
}

/**
 * Almacena la configuración local de compras a proveedores:
 * tasa Bs/USD (BCV oficial o manual), IVA por defecto para catálogos sin IVA
 * y ahorro mínimo (%) para recomendar cambiar de proveedor en Pedido Óptimo.
 */
class PricingSettingsStore(context: Context) {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _settings = MutableStateFlow(load())
  val settings: StateFlow<PricingSettings> = _settings.asStateFlow()

  private fun readDouble(bitsKey: String, legacyFloatKey: String, defaultValue: Double): Double {
    return if (prefs.contains(bitsKey)) {
      Double.fromBits(prefs.getLong(bitsKey, defaultValue.toRawBits()))
        .takeIf { it.isFinite() } ?: defaultValue
    } else {
      prefs.getFloat(legacyFloatKey, defaultValue.toFloat()).toDouble()
    }
  }

  private fun load(): PricingSettings {
    val updatedAt = prefs.getLong(KEY_TASA_UPDATED_AT, -1L).takeIf { it > 0L }
    return PricingSettings(
      tasaBsPorUsd = readDouble(KEY_TASA_BS_BITS, KEY_TASA_BS, 0.0),
      tasaUpdatedAtMillis = updatedAt,
      tasaSourceLabel = prefs.getString(KEY_TASA_SOURCE, "").orEmpty(),
      defaultIvaPercent = readDouble(KEY_DEFAULT_IVA_BITS, KEY_DEFAULT_IVA, 16.0).coerceIn(0.0, 50.0),
      minOptimalSavingsPercent = readDouble(KEY_MIN_SAVINGS_BITS, KEY_MIN_SAVINGS, 3.0).coerceIn(0.0, 50.0),
    )
  }

  fun updateExchangeRate(rate: Double, sourceLabel: String) {
    if (!rate.isFinite() || rate <= 0.0) return
    val now = System.currentTimeMillis()
    val cleanSource = sourceLabel.trim().ifBlank { "Manual" }
    prefs.edit()
      .putLong(KEY_TASA_BS_BITS, rate.toRawBits())
      .putFloat(KEY_TASA_BS, rate.toFloat())
      .putLong(KEY_TASA_UPDATED_AT, now)
      .putString(KEY_TASA_SOURCE, cleanSource)
      .apply()
    _settings.value = _settings.value.copy(
      tasaBsPorUsd = rate,
      tasaUpdatedAtMillis = now,
      tasaSourceLabel = cleanSource,
    )
  }

  fun saveSettings(
    tasaBsPorUsd: Double,
    tasaSourceLabel: String,
    defaultIvaPercent: Double = 16.0,
    minOptimalSavingsPercent: Double = 3.0,
  ) {
    val safeRate = if (tasaBsPorUsd.isFinite() && tasaBsPorUsd >= 0.0) tasaBsPorUsd else _settings.value.tasaBsPorUsd
    val safeIva = defaultIvaPercent.coerceIn(0.0, 50.0)
    val safeSavings = minOptimalSavingsPercent.coerceIn(0.0, 50.0)
    val rateChanged = kotlin.math.abs(safeRate - _settings.value.tasaBsPorUsd) > 0.0001
    val now = if (rateChanged && safeRate > 0.0) System.currentTimeMillis() else _settings.value.tasaUpdatedAtMillis
    val source = if (rateChanged && safeRate > 0.0) {
      tasaSourceLabel.trim().ifBlank { "Manual" }
    } else {
      _settings.value.tasaSourceLabel
    }

    prefs.edit().apply {
      putLong(KEY_TASA_BS_BITS, safeRate.toRawBits())
      putFloat(KEY_TASA_BS, safeRate.toFloat())
      if (now != null) putLong(KEY_TASA_UPDATED_AT, now) else remove(KEY_TASA_UPDATED_AT)
      putString(KEY_TASA_SOURCE, source)
      putLong(KEY_DEFAULT_IVA_BITS, safeIva.toRawBits())
      putFloat(KEY_DEFAULT_IVA, safeIva.toFloat())
      putLong(KEY_MIN_SAVINGS_BITS, safeSavings.toRawBits())
      putFloat(KEY_MIN_SAVINGS, safeSavings.toFloat())
    }.apply()

    _settings.value = PricingSettings(
      tasaBsPorUsd = safeRate,
      tasaUpdatedAtMillis = now,
      tasaSourceLabel = source,
      defaultIvaPercent = safeIva,
      minOptimalSavingsPercent = safeSavings,
    )
  }

  fun updateMinOptimalSavingsPercent(percent: Double) {
    val safe = percent.coerceIn(0.0, 50.0)
    prefs.edit()
      .putLong(KEY_MIN_SAVINGS_BITS, safe.toRawBits())
      .putFloat(KEY_MIN_SAVINGS, safe.toFloat())
      .apply()
    _settings.value = _settings.value.copy(minOptimalSavingsPercent = safe)
  }

  fun reloadFromDisk() {
    _settings.value = load()
  }

  companion object {
    private const val PREFS_NAME = "pedidos_pricing_settings"
    private const val KEY_TASA_BS = "tasa_bs_usd"
    private const val KEY_TASA_BS_BITS = "tasa_bs_usd_bits"
    private const val KEY_DEFAULT_IVA_BITS = "default_iva_percent_bits"
    private const val KEY_MIN_SAVINGS_BITS = "min_optimal_savings_percent_bits"
    private const val KEY_TASA_UPDATED_AT = "tasa_updated_at"
    private const val KEY_TASA_SOURCE = "tasa_source"
    private const val KEY_DEFAULT_IVA = "default_iva_pct"
    private const val KEY_MIN_SAVINGS = "min_optimal_savings_pct"
  }
}
