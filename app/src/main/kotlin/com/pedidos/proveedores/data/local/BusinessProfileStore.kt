package com.pedidos.proveedores.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BusinessProfile(
  val nombreNegocio: String = "",
  val rif: String = "",
  val direccion: String = "",
  val telefono: String = "",
) {
  val isConfigured: Boolean
    get() = nombreNegocio.isNotBlank()
}

/**
 * Guarda localmente los datos del comercio comprador (Razón Social, RIF, Dirección, Teléfono)
 * para imprimirlos automáticamente en el encabezado de las Órdenes de Compra PDF.
 */
class BusinessProfileStore(context: Context) {

  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val _profile = MutableStateFlow(load())
  val profile: StateFlow<BusinessProfile> = _profile.asStateFlow()

  private fun load(): BusinessProfile = BusinessProfile(
    nombreNegocio = prefs.getString(KEY_NAME, "").orEmpty(),
    rif = prefs.getString(KEY_RIF, "").orEmpty(),
    direccion = prefs.getString(KEY_ADDRESS, "").orEmpty(),
    telefono = prefs.getString(KEY_PHONE, "").orEmpty(),
  )

  fun save(nombreNegocio: String, rif: String, direccion: String, telefono: String) {
    val clean = BusinessProfile(
      nombreNegocio = nombreNegocio.trim(),
      rif = rif.trim().uppercase(),
      direccion = direccion.trim(),
      telefono = telefono.trim(),
    )
    prefs.edit()
      .putString(KEY_NAME, clean.nombreNegocio)
      .putString(KEY_RIF, clean.rif)
      .putString(KEY_ADDRESS, clean.direccion)
      .putString(KEY_PHONE, clean.telefono)
      .apply()
    _profile.value = clean
  }

  fun reloadFromDisk() {
    _profile.value = load()
  }

  companion object {
    private const val PREFS_NAME = "isaac_orders_business_profile"
    private const val KEY_NAME = "business_name"
    private const val KEY_RIF = "business_rif"
    private const val KEY_ADDRESS = "business_address"
    private const val KEY_PHONE = "business_phone"
  }
}
