package com.pedidos.proveedores.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ReminderSettings(
  val enabled: Boolean = false,
  val hourOfDay: Int = 8,
  val minute: Int = 0,
)

class ReminderSettingsStore(context: Context) {
  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val _settings = MutableStateFlow(load())
  val settings: StateFlow<ReminderSettings> = _settings.asStateFlow()

  private fun load(): ReminderSettings = ReminderSettings(
    enabled = prefs.getBoolean(KEY_ENABLED, false),
    hourOfDay = prefs.getInt(KEY_HOUR, 8).coerceIn(0, 23),
    minute = prefs.getInt(KEY_MINUTE, 0).coerceIn(0, 59),
  )

  fun save(enabled: Boolean, hourOfDay: Int = _settings.value.hourOfDay, minute: Int = _settings.value.minute) {
    val clean = ReminderSettings(
      enabled = enabled,
      hourOfDay = hourOfDay.coerceIn(0, 23),
      minute = minute.coerceIn(0, 59),
    )
    prefs.edit()
      .putBoolean(KEY_ENABLED, clean.enabled)
      .putInt(KEY_HOUR, clean.hourOfDay)
      .putInt(KEY_MINUTE, clean.minute)
      .apply()
    _settings.value = clean
  }

  companion object {
    private const val PREFS_NAME = "isaac_orders_reminders"
    private const val KEY_ENABLED = "reminders_enabled"
    private const val KEY_HOUR = "reminders_hour"
    private const val KEY_MINUTE = "reminders_minute"
  }
}
