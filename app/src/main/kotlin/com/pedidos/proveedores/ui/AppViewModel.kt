package com.pedidos.proveedores.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pedidos.proveedores.BuildConfig
import com.pedidos.proveedores.data.local.AiSettings
import com.pedidos.proveedores.data.local.AiSettingsStore
import com.pedidos.proveedores.data.local.AppBackupManager
import com.pedidos.proveedores.data.local.BusinessProfile
import com.pedidos.proveedores.data.local.BusinessProfileStore
import com.pedidos.proveedores.data.local.IsaacPosSettings
import com.pedidos.proveedores.data.local.IsaacPosSettingsStore
import com.pedidos.proveedores.data.local.OtaSettings
import com.pedidos.proveedores.data.local.OtaSettingsStore
import com.pedidos.proveedores.data.local.PedidosRepository
import com.pedidos.proveedores.data.local.PricingSettings
import com.pedidos.proveedores.data.local.PricingSettingsStore
import com.pedidos.proveedores.data.local.ReminderSettings
import com.pedidos.proveedores.data.local.ReminderSettingsStore
import com.pedidos.proveedores.domain.barcode.BarcodeCatalogLookup
import com.pedidos.proveedores.domain.barcode.BarcodeMatchResult
import com.pedidos.proveedores.domain.export.OrderTabularExporter
import com.pedidos.proveedores.domain.images.ProductImageCandidate
import com.pedidos.proveedores.domain.images.ProductImageSearcher
import com.pedidos.proveedores.domain.isaacpos.IsaacPosClient
import com.pedidos.proveedores.domain.isaacpos.IsaacPosSyncSummary
import com.pedidos.proveedores.domain.model.InvoiceAuditResult
import com.pedidos.proveedores.domain.model.PedidoPago
import com.pedidos.proveedores.domain.model.ReplenishmentCalculator
import com.pedidos.proveedores.domain.model.SyncHeartbeat
import com.pedidos.proveedores.domain.voice.VoiceParsedEntry
import com.pedidos.proveedores.notifications.OrderReminderWorker
import com.pedidos.proveedores.domain.pricing.BcvRateClient
import com.pedidos.proveedores.domain.pricing.OptimalOrderPlan
import com.pedidos.proveedores.domain.pricing.PricingIntelligenceEngine
import com.pedidos.proveedores.domain.pricing.PricingIntelligenceSummary
import com.pedidos.proveedores.domain.reconcile.CatalogReconciliationLink
import com.pedidos.proveedores.domain.model.CatalogImportSaveResult
import com.pedidos.proveedores.domain.model.CatalogoArchivo
import com.pedidos.proveedores.domain.model.CatalogoFormato
import com.pedidos.proveedores.domain.model.EstadoPagoPedido
import com.pedidos.proveedores.domain.model.HistorialPrecio
import com.pedidos.proveedores.domain.model.IsaacPosProducto
import com.pedidos.proveedores.domain.model.ModoImportacionCatalogo
import com.pedidos.proveedores.domain.model.ModoIvaCatalogo
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.OrderFraction
import com.pedidos.proveedores.domain.model.OrderFractionCalculator
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.model.PedidoItem
import com.pedidos.proveedores.domain.model.Producto
import com.pedidos.proveedores.domain.model.ProductoImportado
import com.pedidos.proveedores.domain.model.Proveedor
import com.pedidos.proveedores.domain.model.ProveedorResumen
import com.pedidos.proveedores.domain.model.RecepcionItemInput
import com.pedidos.proveedores.domain.model.ResultadoImportacion
import com.pedidos.proveedores.domain.ota.OtaCheckResult
import com.pedidos.proveedores.domain.ota.OtaInstallLaunchResult
import com.pedidos.proveedores.domain.ota.OtaReleaseInfo
import com.pedidos.proveedores.domain.ota.OtaUpdater
import com.pedidos.proveedores.domain.parser.CatalogImporter
import com.pedidos.proveedores.domain.parser.GeminiCatalogExtractor
import com.pedidos.proveedores.domain.pdf.PurchaseOrderPdfGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

sealed interface CatalogImportUiState {
  data object Idle : CatalogImportUiState
  data class Loading(
    val proveedorId: Long,
    val statusText: String = "Analizando catálogo...",
    val currentPage: Int = 0,
    val totalPages: Int = 0,
  ) : CatalogImportUiState
  data class Ready(
    val proveedorId: Long,
    val resultado: ResultadoImportacion,
    val modoImportacion: ModoImportacionCatalogo = ModoImportacionCatalogo.ACTUALIZAR_Y_AGREGAR,
    val moneda: MonedaCatalogo = MonedaCatalogo.USD,
    val tasaFijaBs: Double? = null,
    val modoIva: ModoIvaCatalogo = ModoIvaCatalogo.INCLUIDO,
    val porcentajeIva: Double = 16.0,
    val aplicarLogoProveedor: Boolean = true,
    val guardando: Boolean = false,
  ) : CatalogImportUiState
  data class Error(val proveedorId: Long, val mensaje: String) : CatalogImportUiState
}

sealed interface OtaUiState {
  data object Idle : OtaUiState
  data object Checking : OtaUiState
  data class UpToDate(val currentVersion: String, val latestTag: String?) : OtaUiState
  data class UpdateAvailable(val release: OtaReleaseInfo) : OtaUiState
  data class Downloading(
    val release: OtaReleaseInfo,
    val downloadedBytes: Long,
    val totalBytes: Long,
  ) : OtaUiState
  data class ReadyToInstall(
    val release: OtaReleaseInfo,
    val apkFile: File,
    val waitingForPermission: Boolean = false,
  ) : OtaUiState
  data class Error(val message: String) : OtaUiState
}

sealed interface IsaacPosSyncUiState {
  data object Idle : IsaacPosSyncUiState
  data class Syncing(val fetchedCount: Int, val statusText: String) : IsaacPosSyncUiState
  data class LastResult(val summary: IsaacPosSyncSummary, val sourceLabel: String) : IsaacPosSyncUiState
  data class TestSuccess(val message: String) : IsaacPosSyncUiState
  data class Error(val message: String) : IsaacPosSyncUiState
}

data class BatchImageSearchState(
  val isRunning: Boolean = false,
  val proveedorId: Long = 0L,
  val processed: Int = 0,
  val total: Int = 0,
  val found: Int = 0,
  val currentProductName: String = "",
  val forImportPreview: Boolean = false,
)

data class OrderDraftState(
  val editingPedidoId: Long? = null,
  val proveedorId: Long? = null,
  val quantitiesByProductId: Map<Long, Double> = emptyMap(),
  val customPricesByProductId: Map<Long, Double> = emptyMap(),
  val customUnitsByProductId: Map<Long, String> = emptyMap(),
  val clearedPriceProductIds: Set<Long> = emptySet(),
  val manualItems: List<PedidoItem> = emptyList(),
  val notas: String = "",
  val incluirPrecios: Boolean = false,
) {
  val itemCount: Int
    get() = quantitiesByProductId.count { it.value > 0.0 } + manualItems.size

  fun effectiveUnitFor(producto: Producto): String =
    customUnitsByProductId[producto.id]?.takeIf { it.isNotBlank() } ?: producto.unidad

  fun effectivePriceFor(producto: Producto): Double? = when {
    customPricesByProductId.containsKey(producto.id) -> customPricesByProductId[producto.id]
    producto.id in clearedPriceProductIds -> null
    else -> producto.precio
  }
}

class AppViewModel(
  private val repository: PedidosRepository,
  private val backupManager: AppBackupManager,
  private val catalogImporter: CatalogImporter,
  private val productImageSearcher: ProductImageSearcher,
  private val aiSettingsStore: AiSettingsStore,
  private val geminiExtractor: GeminiCatalogExtractor,
  private val otaSettingsStore: OtaSettingsStore,
  private val otaUpdater: OtaUpdater,
  private val isaacPosSettingsStore: IsaacPosSettingsStore,
  private val isaacPosClient: IsaacPosClient,
  private val pricingSettingsStore: PricingSettingsStore,
  private val bcvRateClient: BcvRateClient,
  private val businessProfileStore: BusinessProfileStore,
  private val reminderSettingsStore: ReminderSettingsStore,
) : ViewModel() {

  val proveedoresResumen: StateFlow<List<ProveedorResumen>> = repository.proveedoresResumen
  val productos: StateFlow<List<Producto>> = repository.productos
  val catalogos: StateFlow<List<CatalogoArchivo>> = repository.catalogos
  val pedidos: StateFlow<List<Pedido>> = repository.pedidos
  val isaacPosProductos: StateFlow<List<IsaacPosProducto>> = repository.isaacPosProductos
  val historialPrecios: StateFlow<List<HistorialPrecio>> = repository.historialPrecios
  val aiSettings: StateFlow<AiSettings> = aiSettingsStore.settings
  val otaSettings: StateFlow<OtaSettings> = otaSettingsStore.settings
  val isaacPosSettings: StateFlow<IsaacPosSettings> = isaacPosSettingsStore.settings
  val pricingSettings: StateFlow<PricingSettings> = pricingSettingsStore.settings
  val businessProfile: StateFlow<BusinessProfile> = businessProfileStore.profile
  val reminderSettings: StateFlow<ReminderSettings> = reminderSettingsStore.settings

  private val _syncHeartbeat = MutableStateFlow<SyncHeartbeat?>(null)
  val syncHeartbeat: StateFlow<SyncHeartbeat?> = _syncHeartbeat.asStateFlow()

  private val _draftCountsByProveedor = MutableStateFlow<Map<Long, Int>>(emptyMap())
  val draftCountsByProveedor: StateFlow<Map<Long, Int>> = _draftCountsByProveedor.asStateFlow()

  private val draftController = OrderDraftController()

  private val _bcvRefreshing = MutableStateFlow(false)
  val bcvRefreshing: StateFlow<Boolean> = _bcvRefreshing.asStateFlow()

  private val _importState = MutableStateFlow<CatalogImportUiState>(CatalogImportUiState.Idle)
  val importState: StateFlow<CatalogImportUiState> = _importState.asStateFlow()

  private val _otaState = MutableStateFlow<OtaUiState>(OtaUiState.Idle)
  val otaState: StateFlow<OtaUiState> = _otaState.asStateFlow()

  private val _isaacPosState = MutableStateFlow<IsaacPosSyncUiState>(IsaacPosSyncUiState.Idle)
  val isaacPosState: StateFlow<IsaacPosSyncUiState> = _isaacPosState.asStateFlow()

  private val _orderDraft = MutableStateFlow(OrderDraftState())
  val orderDraft: StateFlow<OrderDraftState> = _orderDraft.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  private val _aiTestRunning = MutableStateFlow(false)
  val aiTestRunning: StateFlow<Boolean> = _aiTestRunning.asStateFlow()

  private val _aiTestFeedback = MutableStateFlow<String?>(null)
  val aiTestFeedback: StateFlow<String?> = _aiTestFeedback.asStateFlow()

  private val _batchImageSearch = MutableStateFlow(BatchImageSearchState())
  val batchImageSearch: StateFlow<BatchImageSearchState> = _batchImageSearch.asStateFlow()

  private val _backupRunning = MutableStateFlow(false)
  val backupRunning: StateFlow<Boolean> = _backupRunning.asStateFlow()

  private val _backupStatusMessage = MutableStateFlow<String?>(null)
  val backupStatusMessage: StateFlow<String?> = _backupStatusMessage.asStateFlow()

  private val _extractingProviderLogo = MutableStateFlow(false)
  val extractingProviderLogo: StateFlow<Boolean> = _extractingProviderLogo.asStateFlow()

  private var batchImageSearchJob: Job? = null
  private var catalogImportJob: Job? = null
  private var draftPersistJob: Job? = null

  /**
   * Cálculo del motor de inteligencia de costos ejecutado fuera del hilo principal (`Dispatchers.Default`).
   */
  val pricingSummary: StateFlow<PricingIntelligenceSummary> = combine(
    combine(proveedoresResumen, productos, catalogos) { provs, prods, cats -> Triple(provs, prods, cats) },
    combine(isaacPosProductos, historialPrecios, pricingSettings) { pos, hist, cfg -> Triple(pos, hist, cfg) },
  ) { (provs, prods, cats), (pos, hist, cfg) ->
    PricingIntelligenceEngine.analyze(
      proveedores = provs.map { it.proveedor },
      productos = prods,
      catalogos = cats,
      posProducts = pos,
      historialPrecios = hist,
      settings = cfg,
    )
  }
    .flowOn(Dispatchers.Default)
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = PricingIntelligenceEngine.analyze(
        proveedores = emptyList(),
        productos = emptyList(),
        catalogos = emptyList(),
        posProducts = emptyList(),
        historialPrecios = emptyList(),
        settings = pricingSettingsStore.settings.value,
      ),
    )

  init {
    repository.setLowStockThreshold(isaacPosSettingsStore.settings.value.lowStockThreshold)
    viewModelScope.launch {
      repository.refreshAll()
      restorePersistedOrderDraft()
      val posCfg = isaacPosSettingsStore.settings.value
      val elapsedMs = posCfg.lastSyncMillis?.let { System.currentTimeMillis() - it } ?: Long.MAX_VALUE
      if (posCfg.isConfigured && elapsedMs >= AUTO_SYNC_INTERVAL_MS) {
        syncIsaacPosNow(silent = true)
      }
    }
    if (otaSettingsStore.settings.value.autoCheckOnLaunch) {
      checkForOtaUpdate(silent = true)
    }
    val pCfg = pricingSettingsStore.settings.value
    val bcvElapsed = pCfg.tasaUpdatedAtMillis?.let { System.currentTimeMillis() - it } ?: Long.MAX_VALUE
    val shouldAutoFetchBcv = !pCfg.hasValidExchangeRate ||
      (pCfg.tasaSourceLabel.startsWith("BCV", ignoreCase = true) && bcvElapsed >= BCV_AUTO_REFRESH_MS)
    if (shouldAutoFetchBcv) {
      fetchOfficialBcvRate(silent = true)
    }
  }

  fun showMessage(message: String) {
    _snackbarMessage.value = message
  }

  fun clearMessage() {
    _snackbarMessage.value = null
  }

  // --- Actualizaciones OTA (GitHub Releases) ---

  fun saveOtaSettings(repoSlug: String, autoCheckOnLaunch: Boolean) {
    otaSettingsStore.save(repoSlug, autoCheckOnLaunch)
  }

  fun checkForOtaUpdate(
    repoSlugOverride: String? = null,
    silent: Boolean = false,
  ) {
    val slug = repoSlugOverride ?: otaSettingsStore.settings.value.repoSlug
    if (!silent) {
      _otaState.value = OtaUiState.Checking
    }
    viewModelScope.launch {
      when (val res = otaUpdater.checkForUpdate(slug, BuildConfig.VERSION_NAME)) {
        is OtaCheckResult.UpdateAvailable -> {
          _otaState.value = OtaUiState.UpdateAvailable(res.release)
        }
        is OtaCheckResult.UpToDate -> {
          if (!silent) {
            _otaState.value = OtaUiState.UpToDate(res.currentVersion, res.latestTag)
          }
        }
        is OtaCheckResult.Error -> {
          if (!silent) {
            _otaState.value = OtaUiState.Error(res.message)
          }
        }
      }
    }
  }

  fun downloadAndInstallOta() {
    val release = when (val s = _otaState.value) {
      is OtaUiState.UpdateAvailable -> s.release
      is OtaUiState.ReadyToInstall -> s.release
      else -> return
    }
    _otaState.value = OtaUiState.Downloading(release, 0L, release.apkSizeBytes)
    viewModelScope.launch {
      val result = otaUpdater.downloadApk(release) { downloaded, total ->
        _otaState.value = OtaUiState.Downloading(release, downloaded, total)
      }
      result.onSuccess { apkFile ->
        _otaState.value = OtaUiState.ReadyToInstall(release, apkFile, waitingForPermission = false)
        installDownloadedOta()
      }.onFailure { err ->
        _otaState.value = OtaUiState.Error(err.localizedMessage ?: "No se pudo descargar el APK.")
      }
    }
  }

  fun installDownloadedOta() {
    val current = _otaState.value as? OtaUiState.ReadyToInstall ?: return
    when (otaUpdater.launchApkInstall(current.apkFile)) {
      OtaInstallLaunchResult.LAUNCHED_INSTALLER -> {
        _otaState.value = current.copy(waitingForPermission = false)
      }
      OtaInstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
        _otaState.value = current.copy(waitingForPermission = true)
        showMessage("Activa el permiso para instalar actualizaciones y vuelve a la app")
      }
      OtaInstallLaunchResult.FAILED -> {
        _otaState.value = OtaUiState.Error("No se pudo abrir el instalador de Android para el APK descargado.")
      }
    }
  }

  // --- Sincronización Isaac POS (Supabase solo lectura) ---

  fun saveIsaacPosSettings(url: String, publishableKey: String, lowStockThreshold: Double) {
    runCatching {
      isaacPosSettingsStore.save(url, publishableKey, lowStockThreshold)
    }.onSuccess {
      repository.setLowStockThreshold(lowStockThreshold)
      viewModelScope.launch { repository.refreshAll() }
      showMessage("Configuración de Isaac POS guardada")
    }.onFailure { err ->
      showMessage(err.localizedMessage ?: "No se pudo cifrar/guardar la clave de Supabase")
    }
  }

  fun testIsaacPosConnection(url: String, apiKey: String) {
    _isaacPosState.value = IsaacPosSyncUiState.Syncing(0, "Probando conexión con Supabase...")
    val bearer = isaacPosSettingsStore.settings.value.authAccessToken
    viewModelScope.launch {
      val result = isaacPosClient.testConnection(url, apiKey, bearerToken = bearer)
      result.onSuccess { msg ->
        _isaacPosState.value = IsaacPosSyncUiState.TestSuccess(msg)
        showMessage(msg)
      }.onFailure { err ->
        val msg = err.localizedMessage ?: "No se pudo conectar con Supabase"
        _isaacPosState.value = IsaacPosSyncUiState.Error(msg)
      }
    }
  }

  fun signInIsaacPosAuth(url: String, apiKey: String, email: String, password: String) {
    viewModelScope.launch {
      val res = isaacPosClient.signInWithPassword(url, apiKey, email, password)
      res.onSuccess { session ->
        isaacPosSettingsStore.saveAuthSession(session.email, session.accessToken, session.refreshToken)
        showMessage("Sesión segura Supabase Auth iniciada (${session.email})")
      }.onFailure { err ->
        showMessage(err.localizedMessage ?: "No se pudo iniciar sesión en Supabase Auth")
      }
    }
  }

  fun signOutIsaacPosAuth() {
    isaacPosSettingsStore.clearAuthSession()
    showMessage("Sesión Supabase Auth cerrada")
  }

  fun refreshSyncHeartbeat() {
    val cfg = isaacPosSettingsStore.settings.value
    if (!cfg.isConfigured) return
    viewModelScope.launch {
      _syncHeartbeat.value = isaacPosClient.fetchLatestSyncHeartbeat(
        supabaseUrl = cfg.supabaseUrl,
        apiKey = cfg.publishableKey,
        bearerToken = cfg.authAccessToken,
      )
    }
  }

  fun syncIsaacPosIfStale(minIntervalMs: Long = FOREGROUND_SYNC_INTERVAL_MS) {
    val cfg = isaacPosSettingsStore.settings.value
    if (!cfg.isConfigured) return
    val elapsedMs = cfg.lastSyncMillis?.let { System.currentTimeMillis() - it } ?: Long.MAX_VALUE
    if (elapsedMs >= minIntervalMs) {
      syncIsaacPosNow(silent = true)
    }
  }

  fun syncIsaacPosNow(silent: Boolean = false) {
    val cfg = isaacPosSettingsStore.settings.value
    if (!cfg.isConfigured) {
      if (!silent) showMessage("Configura primero tu clave Publishable de Supabase")
      return
    }
    if (_isaacPosState.value is IsaacPosSyncUiState.Syncing) return
    if (!silent) {
      _isaacPosState.value = IsaacPosSyncUiState.Syncing(0, "Conectando con Isaac POS...")
    }
    viewModelScope.launch {
      try {
        val fetched = isaacPosClient.fetchAllProducts(
          supabaseUrl = cfg.supabaseUrl,
          apiKey = cfg.publishableKey,
          bearerToken = cfg.authAccessToken,
          defaultLowStock = cfg.lowStockThreshold,
          onProgress = { count, msg ->
            if (!silent) {
              _isaacPosState.value = IsaacPosSyncUiState.Syncing(count, msg)
            }
          },
        )
        _syncHeartbeat.value = isaacPosClient.fetchLatestSyncHeartbeat(
          supabaseUrl = cfg.supabaseUrl,
          apiKey = cfg.publishableKey,
          bearerToken = cfg.authAccessToken,
        )
        if (!silent) {
          _isaacPosState.value = IsaacPosSyncUiState.Syncing(
            fetched.productos.size,
            "Sincronizando ${fetched.proveedores.size} proveedor(es) y ${fetched.productos.size} productos...",
          )
        }
        val summary = repository.syncIsaacPosProducts(fetched.productos, fetched.proveedores)
        isaacPosSettingsStore.markSyncedNow()
        _isaacPosState.value = IsaacPosSyncUiState.LastResult(summary, fetched.sourceLabel)
        if (!silent) {
          val provCount = fetched.proveedores.size
          val unlinkedHint = if (summary.sinProveedorAsignado > 0) " · ${summary.sinProveedorAsignado} sin proveedor" else ""
          showMessage("Isaac POS sincronizado: $provCount prov. · ${summary.totalDescargados} prod.$unlinkedHint")
        }
      } catch (e: Exception) {
        if (!silent) {
          val msg = e.localizedMessage ?: "Error al sincronizar con Isaac POS"
          _isaacPosState.value = IsaacPosSyncUiState.Error(msg)
          showMessage(msg)
        }
      }
    }
  }

  fun assignIsaacPosProductsToProveedor(
    proveedorId: Long,
    items: List<IsaacPosProducto>,
    syncToServer: Boolean = true,
  ) {
    viewModelScope.launch {
      val count = repository.assignIsaacPosProductsToProveedor(proveedorId, items)
      val prov = proveedoresResumen.value.firstOrNull { it.proveedor.id == proveedorId }?.proveedor
      val cfg = isaacPosSettingsStore.settings.value
      if (syncToServer && cfg.isConfigured && prov != null && items.isNotEmpty()) {
        val pushRes = isaacPosClient.pushProviderAssignment(
          supabaseUrl = cfg.supabaseUrl,
          apiKey = cfg.publishableKey,
          proveedorNombre = prov.nombre,
          productoIds = items.map { it.productoId },
          telefonoWhatsApp = prov.telefonoWhatsApp,
          notas = prov.notas,
          bearerToken = cfg.authAccessToken,
        )
        pushRes.onSuccess { res ->
          repository.updateIsaacPosCacheProvider(
            productoIds = items.map { it.productoId },
            proveedorNombre = prov.nombre,
            proveedorTelefono = prov.telefonoWhatsApp,
          )
          showMessage("$count producto(s) asignados a ${prov.nombre} y sincronizados con Isaac POS (${res.productosSincronizados})")
        }.onFailure { err ->
          showMessage("$count producto(s) guardados localmente. Servidor: ${err.localizedMessage ?: "sin respuesta"}")
        }
      } else {
        showMessage("$count producto(s) de Isaac POS asignados al proveedor")
      }
    }
  }

  fun createProveedorAndAssignIsaacPos(
    proveedor: Proveedor,
    items: List<IsaacPosProducto>,
    syncToServer: Boolean = true,
  ) {
    viewModelScope.launch {
      val provId = repository.saveProveedor(proveedor)
      val count = repository.assignIsaacPosProductsToProveedor(provId, items)
      val cfg = isaacPosSettingsStore.settings.value
      if (syncToServer && cfg.isConfigured && items.isNotEmpty()) {
        val pushRes = isaacPosClient.pushProviderAssignment(
          supabaseUrl = cfg.supabaseUrl,
          apiKey = cfg.publishableKey,
          proveedorNombre = proveedor.nombre,
          productoIds = items.map { it.productoId },
          telefonoWhatsApp = proveedor.telefonoWhatsApp,
          notas = proveedor.notas,
          bearerToken = cfg.authAccessToken,
        )
        pushRes.onSuccess { res ->
          repository.updateIsaacPosCacheProvider(
            productoIds = items.map { it.productoId },
            proveedorNombre = proveedor.nombre,
            proveedorTelefono = proveedor.telefonoWhatsApp,
          )
          showMessage("Proveedor \"${proveedor.nombre}\" creado y sincronizado con Isaac POS (${res.productosSincronizados} prod.)")
        }.onFailure { err ->
          showMessage("Proveedor \"${proveedor.nombre}\" creado localmente ($count prod.). Servidor: ${err.localizedMessage ?: "pendiente"}")
        }
      } else {
        showMessage("Proveedor \"${proveedor.nombre}\" creado con $count producto(s) de Isaac POS")
      }
    }
  }

  fun syncLocalAssignmentsToServer() {
    val cfg = isaacPosSettingsStore.settings.value
    if (!cfg.isConfigured) {
      showMessage("Configura primero tu conexión Supabase de Isaac POS")
      return
    }
    if (_isaacPosState.value is IsaacPosSyncUiState.Syncing) return

    viewModelScope.launch {
      val provById = proveedoresResumen.value.associate { it.proveedor.id to it.proveedor }
      val cacheByPosId = isaacPosProductos.value.associateBy { it.productoId }

      // Agrupar productos locales vinculados a Isaac POS cuyo proveedor local difiere del servidor
      val pendingByProvId = linkedMapOf<Long, MutableList<String>>()
      for (prod in productos.value) {
        val posId = prod.isaacPosId?.takeIf { it.isNotBlank() } ?: continue
        val prov = provById[prod.proveedorId] ?: continue
        val cached = cacheByPosId[posId] ?: continue
        val remoteProv = cached.proveedorNombreRemoto.trim()
        if (!remoteProv.equals(prov.nombre.trim(), ignoreCase = true)) {
          pendingByProvId.getOrPut(prov.id) { mutableListOf() }.add(posId)
        }
      }

      if (pendingByProvId.isEmpty()) {
        showMessage("Todas tus asignaciones locales ya están sincronizadas con Isaac POS")
        return@launch
      }

      val totalItems = pendingByProvId.values.sumOf { it.distinct().size }
      _isaacPosState.value = IsaacPosSyncUiState.Syncing(0, "Subiendo $totalItems asignación(es) al servidor Isaac POS...")

      var syncedTotal = 0
      var syncedProviders = 0
      var lastError: String? = null

      for ((provId, rawIds) in pendingByProvId) {
        val prov = provById[provId] ?: continue
        val uniqueIds = rawIds.distinct()
        _isaacPosState.value = IsaacPosSyncUiState.Syncing(
          syncedTotal,
          "Sincronizando ${prov.nombre} (${uniqueIds.size} prod.)...",
        )
        val res = isaacPosClient.pushProviderAssignment(
          supabaseUrl = cfg.supabaseUrl,
          apiKey = cfg.publishableKey,
          proveedorNombre = prov.nombre,
          productoIds = uniqueIds,
          telefonoWhatsApp = prov.telefonoWhatsApp,
          notas = prov.notas,
          bearerToken = cfg.authAccessToken,
        )
        res.onSuccess { ok ->
          syncedTotal += ok.productosSincronizados
          syncedProviders++
          repository.updateIsaacPosCacheProvider(
            productoIds = uniqueIds,
            proveedorNombre = prov.nombre,
            proveedorTelefono = prov.telefonoWhatsApp,
          )
        }.onFailure { err ->
          lastError = err.localizedMessage ?: "Error al subir asignaciones"
        }
      }

      if (lastError != null && syncedTotal == 0) {
        _isaacPosState.value = IsaacPosSyncUiState.Error(lastError)
        showMessage(lastError)
      } else {
        _isaacPosState.value = IsaacPosSyncUiState.Idle
        val suffix = if (lastError != null) " (con avisos: $lastError)" else ""
        showMessage("Sincronizadas $syncedTotal asignación(es) en $syncedProviders proveedor(es) en Isaac POS$suffix")
      }
    }
  }

  fun reconcileCatalogLinks(proveedorId: Long, links: List<CatalogReconciliationLink>) {
    if (links.isEmpty()) return
    viewModelScope.launch {
      val count = repository.reconcileCatalogLinks(proveedorId, links)
      val prov = proveedoresResumen.value.firstOrNull { it.proveedor.id == proveedorId }?.proveedor
      val cfg = isaacPosSettingsStore.settings.value
      var syncedRemote = 0
      if (cfg.isConfigured && prov != null) {
        val posIds = links.map { it.posProduct.productoId }.distinct()
        val pushRes = isaacPosClient.pushProviderAssignment(
          supabaseUrl = cfg.supabaseUrl,
          apiKey = cfg.publishableKey,
          proveedorNombre = prov.nombre,
          productoIds = posIds,
          telefonoWhatsApp = prov.telefonoWhatsApp,
          notas = prov.notas,
          bearerToken = cfg.authAccessToken,
        )
        if (pushRes.isSuccess) {
          syncedRemote = pushRes.getOrThrow().productosSincronizados
          repository.updateIsaacPosCacheProvider(
            productoIds = posIds,
            proveedorNombre = prov.nombre,
            proveedorTelefono = prov.telefonoWhatsApp,
          )
        }
      }
      val baseMsg = if (count == 1) "1 producto conciliado con Isaac POS" else "$count productos conciliados con Isaac POS"
      showMessage(if (syncedRemote > 0) "$baseMsg y actualizado en servidor" else baseMsg)
    }
  }

  fun unlinkCatalogProductFromPos(localProductId: Long) {
    viewModelScope.launch {
      repository.unlinkCatalogProductFromPos(localProductId)
      showMessage("Vínculo con Isaac POS eliminado")
    }
  }

  // --- Ajustes de IA (Gemini Vision gratuito) ---

  fun saveAiSettings(apiKey: String, model: String) {
    runCatching {
      aiSettingsStore.save(apiKey, model)
    }.onSuccess {
      _aiTestFeedback.value = null
      showMessage(if (apiKey.isNotBlank()) "IA Gemini configurada" else "Configuración de IA guardada")
    }.onFailure { err ->
      showMessage(err.localizedMessage ?: "No se pudo cifrar/guardar la clave API de Gemini")
    }
  }

  fun clearAiApiKey() {
    aiSettingsStore.clearKey()
    _aiTestFeedback.value = null
    showMessage("Clave API eliminada")
  }

  fun testGeminiConnection(apiKey: String, model: String) {
    _aiTestRunning.value = true
    _aiTestFeedback.value = null
    viewModelScope.launch {
      val result = geminiExtractor.testConnection(apiKey, model)
      _aiTestRunning.value = false
      _aiTestFeedback.value = result.fold(
        onSuccess = { it },
        onFailure = { "Error: ${it.localizedMessage ?: "no se pudo conectar"}" },
      )
    }
  }

  fun resetAiTestFeedback() {
    _aiTestFeedback.value = null
  }

  // --- Proveedores ---

  fun saveProveedor(proveedor: Proveedor, onSaved: (Long) -> Unit = {}) {
    viewModelScope.launch {
      val id = repository.saveProveedor(proveedor)
      showMessage(if (proveedor.id == 0L) "Proveedor creado" else "Proveedor actualizado")
      onSaved(id)
    }
  }

  fun deleteProveedor(proveedorId: Long, onDeleted: () -> Unit = {}) {
    viewModelScope.launch {
      draftController.removeForProveedor(proveedorId)
      repository.saveOrderDraftForProveedor(proveedorId, null)
      if (_orderDraft.value.proveedorId == proveedorId) {
        _orderDraft.value = OrderDraftState()
      }
      _draftCountsByProveedor.value = draftController.draftCountsByProveedor()
      repository.deleteProveedor(proveedorId)
      showMessage("Proveedor eliminado")
      onDeleted()
    }
  }

  // --- Productos ---

  fun saveProducto(producto: Producto, newPhotoUri: Uri? = null) {
    viewModelScope.launch {
      val finalProducto = if (newPhotoUri != null) {
        val savedThumbPath = runCatching {
          catalogImporter.saveSingleProductPhoto(producto.proveedorId, newPhotoUri)
        }.getOrNull()
        producto.copy(imagenRuta = savedThumbPath ?: producto.imagenRuta)
      } else {
        producto
      }
      repository.saveProducto(finalProducto, pricingSettingsStore.settings.value)
      showMessage(if (producto.id == 0L) "Producto agregado" else "Producto actualizado")
    }
  }

  // --- Inteligencia de Compras y Márgenes ---

  fun fetchOfficialBcvRate(silent: Boolean = false) {
    if (_bcvRefreshing.value) return
    _bcvRefreshing.value = true
    viewModelScope.launch {
      try {
        val result = bcvRateClient.fetchOfficialRate()
        result.onSuccess { quote ->
          val label = if (quote.dateLabel.isNotBlank()) "${quote.sourceLabel} (${quote.dateLabel})" else quote.sourceLabel
          pricingSettingsStore.updateExchangeRate(quote.rateBsPerUsd, label)
          if (!silent) {
            showMessage("Tasa BCV actualizada: Bs. ${"%.2f".format(quote.rateBsPerUsd)} / USD")
          }
        }.onFailure { err ->
          if (!silent) {
            showMessage(err.localizedMessage ?: "No se pudo consultar la tasa BCV; puedes ingresarla manualmente")
          }
        }
      } finally {
        _bcvRefreshing.value = false
      }
    }
  }

  fun savePricingSettings(
    tasaBsPorUsd: Double,
    tasaSourceLabel: String,
    defaultIvaPercent: Double = 16.0,
    minOptimalSavingsPercent: Double = 3.0,
  ) {
    pricingSettingsStore.saveSettings(
      tasaBsPorUsd = tasaBsPorUsd,
      tasaSourceLabel = tasaSourceLabel,
      defaultIvaPercent = defaultIvaPercent,
      minOptimalSavingsPercent = minOptimalSavingsPercent,
    )
    showMessage("Configuración de tasa e IVA guardada")
  }

  fun updateMinOptimalSavingsPercent(percent: Double) {
    pricingSettingsStore.updateMinOptimalSavingsPercent(percent)
  }

  fun updateCatalogPricingConfig(
    catalogoId: Long,
    moneda: MonedaCatalogo,
    tasaFijaBs: Double?,
    modoIva: ModoIvaCatalogo,
    porcentajeIva: Double = 16.0,
  ) {
    viewModelScope.launch {
      repository.updateCatalogPricingConfig(
        catalogoId = catalogoId,
        moneda = moneda,
        tasaFijaBs = tasaFijaBs,
        modoIva = modoIva,
        porcentajeIva = porcentajeIva,
        pricingSettings = pricingSettingsStore.settings.value,
      )
      showMessage("Moneda, IVA e historial del catálogo actualizados")
    }
  }

  fun updateProductoPricingOverrides(
    productoId: Long,
    unidadesPorEmpaque: Double?,
    esGravado: Boolean?,
  ) {
    viewModelScope.launch {
      repository.updateProductoPricingOverrides(
        productoId = productoId,
        unidadesPorEmpaque = unidadesPorEmpaque,
        esGravado = esGravado,
      )
      showMessage("Empaque e IVA del producto actualizados")
    }
  }

  fun createDraftOrdersFromOptimalPlan(
    plan: OptimalOrderPlan,
    onCreated: (Int) -> Unit,
  ) {
    val drafts = PricingIntelligenceEngine.buildDraftPedidosFromPlan(plan)
    if (drafts.isEmpty()) {
      showMessage("No hay productos seleccionados para generar borradores")
      return
    }
    viewModelScope.launch {
      val ids = repository.saveMultiplePedidos(drafts)
      showMessage(
        if (ids.size == 1) "1 borrador de pedido creado en Pedidos"
        else "${ids.size} borradores de pedido creados en Pedidos"
      )
      onCreated(ids.size)
    }
  }

  fun deleteProducto(productoId: Long) {
    viewModelScope.launch {
      repository.deleteProducto(productoId)
      updateOrderDraft { draft ->
        draft.copy(
          quantitiesByProductId = draft.quantitiesByProductId - productoId,
          customPricesByProductId = draft.customPricesByProductId - productoId,
          customUnitsByProductId = draft.customUnitsByProductId - productoId,
          clearedPriceProductIds = draft.clearedPriceProductIds - productoId,
        )
      }
      showMessage("Producto eliminado")
    }
  }

  // --- Importación de Catálogos (PDF / Excel / CSV / Imágenes + IA Gemini opcional) ---

  fun startCatalogImport(proveedorId: Long, uri: Uri) {
    catalogImportJob?.cancel()
    _importState.value = CatalogImportUiState.Loading(
      proveedorId = proveedorId,
      statusText = "Analizando archivo...",
    )
    catalogImportJob = viewModelScope.launch {
      try {
        val hasLogo = !proveedoresResumen.value
          .firstOrNull { it.proveedor.id == proveedorId }
          ?.proveedor?.logoRuta.isNullOrBlank()
        val result = catalogImporter.importFromUri(
          proveedorId = proveedorId,
          uri = uri,
          aiSettings = aiSettingsStore.settings.value,
          providerAlreadyHasLogo = hasLogo,
          onProgress = { cur, total, msg ->
            _importState.value = CatalogImportUiState.Loading(
              proveedorId = proveedorId,
              statusText = msg,
              currentPage = cur,
              totalPages = total,
            )
          },
        )
        _importState.value = CatalogImportUiState.Ready(
          proveedorId = proveedorId,
          resultado = result,
          modoImportacion = ModoImportacionCatalogo.ACTUALIZAR_Y_AGREGAR,
          moneda = result.monedaSugerida ?: MonedaCatalogo.USD,
          modoIva = result.modoIvaSugerido ?: ModoIvaCatalogo.INCLUIDO,
          porcentajeIva = pricingSettingsStore.settings.value.defaultIvaPercent,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _importState.value = CatalogImportUiState.Error(
          proveedorId = proveedorId,
          mensaje = e.localizedMessage ?: "No se pudo procesar el archivo seleccionado.",
        )
      }
    }
  }

  fun startImagesImport(proveedorId: Long, uris: List<Uri>) {
    if (uris.isEmpty()) return
    catalogImportJob?.cancel()
    _importState.value = CatalogImportUiState.Loading(
      proveedorId = proveedorId,
      statusText = "Preparando ${uris.size} imagen(es)...",
      currentPage = 0,
      totalPages = uris.size,
    )
    catalogImportJob = viewModelScope.launch {
      try {
        val hasLogo = !proveedoresResumen.value
          .firstOrNull { it.proveedor.id == proveedorId }
          ?.proveedor?.logoRuta.isNullOrBlank()
        val result = catalogImporter.importImagesFromUris(
          proveedorId = proveedorId,
          uris = uris,
          aiSettings = aiSettingsStore.settings.value,
          providerAlreadyHasLogo = hasLogo,
          onProgress = { cur, total, msg ->
            _importState.value = CatalogImportUiState.Loading(
              proveedorId = proveedorId,
              statusText = msg,
              currentPage = cur,
              totalPages = total,
            )
          },
        )
        _importState.value = CatalogImportUiState.Ready(
          proveedorId = proveedorId,
          resultado = result,
          modoImportacion = ModoImportacionCatalogo.ACTUALIZAR_Y_AGREGAR,
          moneda = result.monedaSugerida ?: MonedaCatalogo.USD,
          modoIva = result.modoIvaSugerido ?: ModoIvaCatalogo.INCLUIDO,
          porcentajeIva = pricingSettingsStore.settings.value.defaultIvaPercent,
        )
      } catch (e: Exception) {
        _importState.value = CatalogImportUiState.Error(
          proveedorId = proveedorId,
          mensaje = e.localizedMessage ?: "No se pudieron procesar las imágenes seleccionadas.",
        )
      }
    }
  }

  fun startPlainTextImport(proveedorId: Long, rawText: String, displayName: String = "") {
    if (rawText.isBlank()) {
      showMessage("Pega o comparte una lista de texto con productos")
      return
    }
    _importState.value = CatalogImportUiState.Loading(
      proveedorId = proveedorId,
      statusText = "Extrayendo precios de la lista de WhatsApp...",
      currentPage = 0,
      totalPages = 1,
    )
    viewModelScope.launch {
      try {
        val result = catalogImporter.importFromPlainText(
          proveedorId = proveedorId,
          rawText = rawText,
          displayName = displayName,
          aiSettings = aiSettingsStore.settings.value,
          onProgress = { cur, total, msg ->
            _importState.value = CatalogImportUiState.Loading(
              proveedorId = proveedorId,
              statusText = msg,
              currentPage = cur,
              totalPages = total,
            )
          },
        )
        _importState.value = CatalogImportUiState.Ready(
          proveedorId = proveedorId,
          resultado = result,
          modoImportacion = ModoImportacionCatalogo.ACTUALIZAR_Y_AGREGAR,
          moneda = result.monedaSugerida ?: MonedaCatalogo.USD,
          modoIva = result.modoIvaSugerido ?: ModoIvaCatalogo.INCLUIDO,
          porcentajeIva = pricingSettingsStore.settings.value.defaultIvaPercent,
        )
      } catch (e: Exception) {
        _importState.value = CatalogImportUiState.Error(
          proveedorId = proveedorId,
          mensaje = e.localizedMessage ?: "No se pudo leer la lista de texto.",
        )
      }
    }
  }

  fun reExtractCurrentWithGemini() {
    val current = _importState.value as? CatalogImportUiState.Ready ?: return
    val formato = current.resultado.formato
    if (formato != CatalogoFormato.PDF && formato != CatalogoFormato.IMAGEN && formato != CatalogoFormato.TEXTO) return
    val settings = aiSettingsStore.settings.value
    if (!settings.isConfigured) {
      showMessage("Primero configura tu clave API gratuita de Gemini")
      return
    }

    val displayName = current.resultado.nombreArchivo
    val proveedorId = current.proveedorId
    val prevMode = current.modoImportacion
    val prevMoneda = current.moneda
    val prevTasaFija = current.tasaFijaBs
    val prevModoIva = current.modoIva
    val prevPorcentajeIva = current.porcentajeIva

    _importState.value = CatalogImportUiState.Loading(
      proveedorId = proveedorId,
      statusText = when (formato) {
        CatalogoFormato.PDF -> "Preparando páginas para Gemini Vision..."
        CatalogoFormato.IMAGEN -> "Enviando imágenes a Gemini Vision..."
        CatalogoFormato.TEXTO -> "Analizando lista de WhatsApp con Gemini..."
        CatalogoFormato.XLSX, CatalogoFormato.CSV -> "Analizando catálogo..."
      },
    )

    catalogImportJob?.cancel()
    catalogImportJob = viewModelScope.launch {
      try {
        val aiResult = when (formato) {
          CatalogoFormato.PDF -> catalogImporter.extractPdfWithGemini(
            proveedorId = proveedorId,
            pdfFile = File(current.resultado.rutaLocal),
            displayName = displayName,
            apiKey = settings.geminiApiKey,
            model = settings.geminiModel,
            onProgress = { cur, total, msg ->
              _importState.value = CatalogImportUiState.Loading(
                proveedorId = proveedorId,
                statusText = msg,
                currentPage = cur,
                totalPages = total,
              )
            },
          )
          CatalogoFormato.IMAGEN -> {
            val paths = current.resultado.rutasImagenesFuente.ifEmpty { listOf(current.resultado.rutaLocal) }
            catalogImporter.extractImagesWithGemini(
              imagePaths = paths,
              displayName = displayName,
              apiKey = settings.geminiApiKey,
              model = settings.geminiModel,
              onProgress = { cur, total, msg ->
                _importState.value = CatalogImportUiState.Loading(
                  proveedorId = proveedorId,
                  statusText = msg,
                  currentPage = cur,
                  totalPages = total,
                )
              },
            )
          }
          CatalogoFormato.TEXTO -> {
            val text = current.resultado.textoOriginal
              ?: runCatching { File(current.resultado.rutaLocal).readText(Charsets.UTF_8) }.getOrDefault("")
            catalogImporter.extractTextWithGemini(
              rawText = text,
              displayName = displayName,
              savedFilePath = current.resultado.rutaLocal,
              apiKey = settings.geminiApiKey,
              model = settings.geminiModel,
              onProgress = { cur, total, msg ->
                _importState.value = CatalogImportUiState.Loading(
                  proveedorId = proveedorId,
                  statusText = msg,
                  currentPage = cur,
                  totalPages = total,
                )
              },
            )
          }
          CatalogoFormato.XLSX, CatalogoFormato.CSV -> current.resultado
        }

        _importState.value = CatalogImportUiState.Ready(
          proveedorId = proveedorId,
          resultado = aiResult,
          modoImportacion = prevMode,
          moneda = prevMoneda,
          tasaFijaBs = prevTasaFija,
          modoIva = prevModoIva,
          porcentajeIva = prevPorcentajeIva,
        )
      } catch (e: Exception) {
        _importState.value = current.copy(
          resultado = current.resultado.copy(
            advertencia = "Error con Gemini IA: ${e.localizedMessage ?: "verifica tu conexión o clave API"}. Se mantienen los resultados locales.",
          )
        )
      }
    }
  }

  fun toggleImportedItem(tempId: Int) {
    _importState.update { state ->
      if (state !is CatalogImportUiState.Ready) return@update state
      val updated = state.resultado.productos.map { item ->
        if (item.tempId == tempId) item.copy(seleccionado = !item.seleccionado) else item
      }
      state.copy(resultado = state.resultado.copy(productos = updated))
    }
  }

  fun selectAllImported(selected: Boolean) {
    _importState.update { state ->
      if (state !is CatalogImportUiState.Ready) return@update state
      val updated = state.resultado.productos.map { it.copy(seleccionado = selected) }
      state.copy(resultado = state.resultado.copy(productos = updated))
    }
  }

  fun updateImportedItem(updatedItem: ProductoImportado) {
    _importState.update { state ->
      if (state !is CatalogImportUiState.Ready) return@update state
      val updated = state.resultado.productos.map { item ->
        if (item.tempId == updatedItem.tempId) updatedItem else item
      }
      state.copy(resultado = state.resultado.copy(productos = updated))
    }
  }

  fun setImportMode(modo: ModoImportacionCatalogo) {
    _importState.update { state ->
      if (state !is CatalogImportUiState.Ready) return@update state
      state.copy(modoImportacion = modo)
    }
  }

  fun setImportPricingConfig(
    moneda: MonedaCatalogo,
    tasaFijaBs: Double?,
    modoIva: ModoIvaCatalogo,
    porcentajeIva: Double = 16.0,
  ) {
    _importState.update { state ->
      if (state !is CatalogImportUiState.Ready) return@update state
      state.copy(
        moneda = moneda,
        tasaFijaBs = tasaFijaBs,
        modoIva = modoIva,
        porcentajeIva = porcentajeIva,
      )
    }
  }

  fun setApplyDetectedLogo(apply: Boolean) {
    _importState.update { state ->
      if (state !is CatalogImportUiState.Ready) return@update state
      state.copy(aplicarLogoProveedor = apply)
    }
  }

  fun replaceImportedLogoFromGallery(uri: Uri) {
    val current = _importState.value as? CatalogImportUiState.Ready ?: return
    viewModelScope.launch {
      val saved = runCatching {
        catalogImporter.saveManualProviderLogo(current.proveedorId, uri)
      }.getOrNull()
      if (saved != null) {
        current.resultado.logoCandidatoRuta?.let { old ->
          if (old != saved) runCatching { File(old).delete() }
        }
        _importState.update { state ->
          if (state !is CatalogImportUiState.Ready) return@update state
          state.copy(
            resultado = state.resultado.copy(logoCandidatoRuta = saved),
            aplicarLogoProveedor = true,
          )
        }
        showMessage("Logo personalizado cargado")
      } else {
        showMessage("No se pudo cargar esa imagen como logo")
      }
    }
  }

  fun clearImportedLogo() {
    var logoToDelete: String? = null
    _importState.update { state ->
      if (state !is CatalogImportUiState.Ready) return@update state
      logoToDelete = state.resultado.logoCandidatoRuta
      state.copy(
        resultado = state.resultado.copy(logoCandidatoRuta = null),
        aplicarLogoProveedor = false,
      )
    }
    logoToDelete?.let { path ->
      viewModelScope.launch(Dispatchers.IO) { runCatching { File(path).delete() } }
    }
  }

  fun extractLogoFromLatestCatalog(proveedorId: Long) {
    if (_extractingProviderLogo.value) return
    val visualCatalog = catalogos.value.firstOrNull {
      it.proveedorId == proveedorId && (it.formato == CatalogoFormato.PDF || it.formato == CatalogoFormato.IMAGEN)
    }
    if (visualCatalog == null) {
      showMessage("Este proveedor aún no tiene catálogos PDF o en imagen para extraer el logo")
      return
    }
    _extractingProviderLogo.value = true
    viewModelScope.launch {
      try {
        val logoPath = catalogImporter.extractProviderLogoFromCatalog(
          proveedorId = proveedorId,
          catalogo = visualCatalog,
          aiSettings = aiSettingsStore.settings.value,
        )
        if (logoPath != null) {
          repository.updateProveedorLogo(proveedorId, logoPath)
          showMessage("Logo extraído del catálogo y asignado al proveedor")
        } else {
          showMessage("No se detectó un logo claro en la portada del catálogo. Puedes elegir uno desde tu galería.")
        }
      } catch (e: Exception) {
        showMessage("No se pudo extraer el logo: ${e.localizedMessage ?: "error"}")
      } finally {
        _extractingProviderLogo.value = false
      }
    }
  }

  fun updateProveedorLogoFromUri(proveedorId: Long, uri: Uri) {
    viewModelScope.launch {
      val logoPath = runCatching { catalogImporter.saveManualProviderLogo(proveedorId, uri) }.getOrNull()
      if (logoPath != null) {
        repository.updateProveedorLogo(proveedorId, logoPath)
        showMessage("Logo del proveedor actualizado")
      } else {
        showMessage("No se pudo guardar el logo seleccionado")
      }
    }
  }

  fun clearProveedorLogo(proveedorId: Long) {
    viewModelScope.launch {
      repository.updateProveedorLogo(proveedorId, null)
      showMessage("Logo eliminado")
    }
  }

  fun confirmCatalogImport(onDone: (CatalogImportSaveResult) -> Unit) {
    cancelBatchImageSearch()
    val current = _importState.value as? CatalogImportUiState.Ready ?: return
    if (current.guardando) return
    _importState.value = current.copy(guardando = true)

    viewModelScope.launch {
      try {
        val saveRes = repository.saveImportedCatalog(
          proveedorId = current.proveedorId,
          nombreArchivo = current.resultado.nombreArchivo,
          formato = current.resultado.formato,
          rutaLocal = current.resultado.rutaLocal,
          productosImportados = current.resultado.productos,
          modoImportacion = current.modoImportacion,
          moneda = current.moneda,
          tasaFijaBs = current.tasaFijaBs,
          modoIva = current.modoIva,
          porcentajeIva = current.porcentajeIva,
          pricingSettings = pricingSettingsStore.settings.value,
        )
        val candidateLogo = current.resultado.logoCandidatoRuta
        var logoApplied = false
        if (!candidateLogo.isNullOrBlank()) {
          if (current.aplicarLogoProveedor) {
            val permanent = catalogImporter.promoteCandidateLogo(current.proveedorId, candidateLogo)
            if (permanent != null) {
              repository.updateProveedorLogo(current.proveedorId, permanent)
              logoApplied = true
            }
          } else {
            runCatching { File(candidateLogo).delete() }
          }
        }
        _importState.value = CatalogImportUiState.Idle
        val baseMsg = when {
          saveRes.updatedCount > 0 && saveRes.insertedCount > 0 ->
            "${saveRes.updatedCount} precios actualizados · ${saveRes.insertedCount} nuevos"
          saveRes.updatedCount > 0 ->
            "${saveRes.updatedCount} precio(s) actualizados sin duplicar"
          saveRes.insertedCount > 0 ->
            "Catálogo guardado con ${saveRes.insertedCount} producto(s)"
          else -> "Lista guardada para consulta"
        }
        showMessage(if (logoApplied) "$baseMsg · Logo asignado" else baseMsg)
        onDone(saveRes)
      } catch (e: Exception) {
        _importState.value = current.copy(guardando = false)
        showMessage("Error al guardar el catálogo: ${e.localizedMessage ?: "desconocido"}")
      }
    }
  }

  fun cancelCatalogImport() {
    catalogImportJob?.cancel()
    catalogImportJob = null
    cancelBatchImageSearch()
    val current = _importState.value
    _importState.value = CatalogImportUiState.Idle
    if (current is CatalogImportUiState.Ready) {
      viewModelScope.launch(Dispatchers.IO) {
        current.resultado.logoCandidatoRuta?.let { runCatching { File(it).delete() } }
        val mainFile = File(current.resultado.rutaLocal)
        runCatching { mainFile.delete() }
        mainFile.parentFile?.let { parent ->
          runCatching { File(parent, "thumbs_${mainFile.nameWithoutExtension}").deleteRecursively() }
          if (parent.name.startsWith("imgs_")) {
            val suffix = parent.name.removePrefix("imgs_")
            runCatching { parent.deleteRecursively() }
            parent.parentFile?.let { grand -> runCatching { File(grand, "thumbs_$suffix").deleteRecursively() } }
          }
        }
        current.resultado.rutasImagenesFuente.forEach { path -> runCatching { File(path).delete() } }
      }
    }
  }

  // --- Respaldo y restauración completa (.zip) ---

  fun resetBackupFeedback() {
    if (!_backupRunning.value) _backupStatusMessage.value = null
  }

  fun exportFullBackup(targetUri: Uri) {
    if (_backupRunning.value) return
    _backupRunning.value = true
    _backupStatusMessage.value = "Empaquetando base de datos, catálogos y fotos..."
    viewModelScope.launch {
      val res = backupManager.exportBackupToUri(targetUri)
      _backupRunning.value = false
      res.onSuccess { summary ->
        val mb = String.format(Locale.US, "%.2f", summary.totalBytes / (1024.0 * 1024.0))
        val msg = "Respaldo guardado ($mb MB · ${summary.mediaFilesCount} archivo(s) de catálogos/fotos)"
        _backupStatusMessage.value = msg
        showMessage("Respaldo exportado correctamente")
      }.onFailure { err ->
        val msg = "Error al respaldar: ${err.localizedMessage ?: "desconocido"}"
        _backupStatusMessage.value = msg
        showMessage(msg)
      }
    }
  }

  fun restoreFullBackup(sourceUri: Uri) {
    if (_backupRunning.value) return
    cancelBatchImageSearch()
    _backupRunning.value = true
    _backupStatusMessage.value = "Validando y restaurando respaldo..."
    viewModelScope.launch {
      val res = backupManager.restoreBackupFromUri(sourceUri)
      if (res.isSuccess) {
        repository.refreshAll()
        restorePersistedOrderDraft()
        val summary = res.getOrThrow()
        val msg = "Respaldo restaurado (${summary.mediaFilesCount} archivo(s) y base de datos actualizados)"
        _backupStatusMessage.value = msg
        showMessage("Datos restaurados correctamente")
      } else {
        val err = res.exceptionOrNull()
        val msg = "No se pudo restaurar: ${err?.localizedMessage ?: "archivo inválido"}"
        _backupStatusMessage.value = msg
        showMessage(msg)
      }
      _backupRunning.value = false
    }
  }

  // --- Búsqueda y asignación de imágenes por nombre de producto ---

  suspend fun searchProductImageCandidates(
    query: String,
    barcode: String = "",
    exactQuery: Boolean = false,
  ): List<ProductImageCandidate> {
    return productImageSearcher.searchCandidates(
      productName = query,
      barcode = barcode,
      useExactQuery = exactQuery,
    )
  }

  suspend fun loadProductImagePreview(url: String): Bitmap? {
    return productImageSearcher.loadPreviewBitmap(url)
  }

  suspend fun assignWebImageToImportedItem(
    tempId: Int,
    candidate: ProductImageCandidate,
  ): Result<Unit> {
    val current = _importState.value as? CatalogImportUiState.Ready
      ?: return Result.failure(IllegalStateException("No hay importación activa."))
    return runCatching {
      val savedPath = productImageSearcher.downloadAndSaveProductImage(
        proveedorId = current.proveedorId,
        candidate = candidate,
      )
      _importState.update { state ->
        if (state !is CatalogImportUiState.Ready) return@update state
        val updated = state.resultado.productos.map { item ->
          if (item.tempId == tempId) item.copy(imagenRuta = savedPath) else item
        }
        state.copy(resultado = state.resultado.copy(productos = updated))
      }
      showMessage("Foto asignada al producto")
    }
  }

  fun assignLocalPhotoToImportedItem(tempId: Int, uri: Uri) {
    val current = _importState.value as? CatalogImportUiState.Ready ?: return
    viewModelScope.launch {
      runCatching {
        catalogImporter.saveSingleProductPhoto(current.proveedorId, uri)
      }.onSuccess { savedPath ->
        _importState.update { state ->
          if (state !is CatalogImportUiState.Ready) return@update state
          val updated = state.resultado.productos.map { item ->
            if (item.tempId == tempId) item.copy(imagenRuta = savedPath) else item
          }
          state.copy(resultado = state.resultado.copy(productos = updated))
        }
        showMessage("Foto de galería asignada")
      }.onFailure { err ->
        showMessage("No se pudo guardar la foto: ${err.localizedMessage ?: "error"}")
      }
    }
  }

  fun clearImageFromImportedItem(tempId: Int) {
    _importState.update { state ->
      if (state !is CatalogImportUiState.Ready) return@update state
      val updated = state.resultado.productos.map { item ->
        if (item.tempId == tempId) item.copy(imagenRuta = null) else item
      }
      state.copy(resultado = state.resultado.copy(productos = updated))
    }
  }

  fun autoFetchMissingImagesForImport() {
    val current = _importState.value as? CatalogImportUiState.Ready ?: return
    if (_batchImageSearch.value.isRunning) return

    val pending = current.resultado.productos.filter {
      it.seleccionado && it.nombre.isNotBlank() && ProductImageSearcher.needsIndividualPhoto(it.imagenRuta)
    }
    if (pending.isEmpty()) {
      showMessage("Todos los productos seleccionados ya tienen imagen")
      return
    }

    val provId = current.proveedorId
    batchImageSearchJob?.cancel()
    batchImageSearchJob = viewModelScope.launch {
      var found = 0
      var processed = 0
      _batchImageSearch.value = BatchImageSearchState(
        isRunning = true,
        proveedorId = provId,
        processed = 0,
        total = pending.size,
        found = 0,
        currentProductName = pending.first().nombre,
        forImportPreview = true,
      )
      try {
        for (item in pending) {
          ensureActive()
          _batchImageSearch.update {
            it.copy(processed = processed, found = found, currentProductName = item.nombre)
          }
          val candidates = runCatching {
            productImageSearcher.searchCandidates(
              productName = item.nombre,
              barcode = item.codigo,
              useExactQuery = false,
              maxResults = 4,
            )
          }.getOrDefault(emptyList())

          for (cand in candidates.take(3)) {
            ensureActive()
            val savedPath = runCatching {
              productImageSearcher.downloadAndSaveProductImage(provId, cand)
            }.getOrNull()
            if (savedPath != null) {
              _importState.update { state ->
                if (state !is CatalogImportUiState.Ready) return@update state
                val updated = state.resultado.productos.map { p ->
                  if (p.tempId == item.tempId) p.copy(imagenRuta = savedPath) else p
                }
                state.copy(resultado = state.resultado.copy(productos = updated))
              }
              found++
              break
            }
          }
          processed++
          _batchImageSearch.update { it.copy(processed = processed, found = found) }
          if (processed < pending.size) {
            delay(280L)
          }
        }
        showMessage("Fotos completadas: $found de ${pending.size} producto(s)")
      } catch (e: CancellationException) {
        showMessage("Búsqueda detenida ($found foto(s) agregadas)")
        throw e
      } finally {
        _batchImageSearch.value = BatchImageSearchState()
      }
    }
  }

  suspend fun assignWebImageToSavedProduct(
    producto: Producto,
    candidate: ProductImageCandidate,
  ): Result<Unit> {
    return runCatching {
      val savedPath = productImageSearcher.downloadAndSaveProductImage(
        proveedorId = producto.proveedorId,
        candidate = candidate,
      )
      repository.saveProducto(
        producto = producto.copy(imagenRuta = savedPath),
        pricingSettings = pricingSettingsStore.settings.value,
      )
      showMessage("Foto guardada en \"${producto.nombre}\"")
    }
  }

  fun clearImageFromSavedProduct(producto: Producto) {
    viewModelScope.launch {
      repository.saveProducto(
        producto = producto.copy(imagenRuta = null),
        pricingSettings = pricingSettingsStore.settings.value,
      )
      showMessage("Foto eliminada del producto")
    }
  }

  fun autoFetchMissingImagesForProveedor(proveedorId: Long) {
    if (_batchImageSearch.value.isRunning) return
    val pending = productos.value.filter {
      it.proveedorId == proveedorId && it.nombre.isNotBlank() && ProductImageSearcher.needsIndividualPhoto(it.imagenRuta)
    }
    if (pending.isEmpty()) {
      showMessage("Todos los productos de este proveedor ya tienen imagen")
      return
    }

    batchImageSearchJob?.cancel()
    batchImageSearchJob = viewModelScope.launch {
      var found = 0
      var processed = 0
      _batchImageSearch.value = BatchImageSearchState(
        isRunning = true,
        proveedorId = proveedorId,
        processed = 0,
        total = pending.size,
        found = 0,
        currentProductName = pending.first().nombre,
        forImportPreview = false,
      )
      try {
        for (prod in pending) {
          ensureActive()
          _batchImageSearch.update {
            it.copy(processed = processed, found = found, currentProductName = prod.nombre)
          }
          val candidates = runCatching {
            productImageSearcher.searchCandidates(
              productName = prod.nombre,
              barcode = prod.codigo,
              useExactQuery = false,
              maxResults = 4,
            )
          }.getOrDefault(emptyList())

          for (cand in candidates.take(3)) {
            ensureActive()
            val savedPath = runCatching {
              productImageSearcher.downloadAndSaveProductImage(proveedorId, cand)
            }.getOrNull()
            if (savedPath != null) {
              repository.saveProducto(
                producto = prod.copy(imagenRuta = savedPath),
                pricingSettings = pricingSettingsStore.settings.value,
              )
              found++
              break
            }
          }
          processed++
          _batchImageSearch.update { it.copy(processed = processed, found = found) }
          if (processed < pending.size) {
            delay(280L)
          }
        }
        showMessage("Fotos agregadas: $found de ${pending.size} producto(s)")
      } catch (e: CancellationException) {
        showMessage("Búsqueda detenida ($found foto(s) guardadas)")
        throw e
      } finally {
        _batchImageSearch.value = BatchImageSearchState()
      }
    }
  }

  fun cancelBatchImageSearch() {
    batchImageSearchJob?.cancel()
    batchImageSearchJob = null
    _batchImageSearch.value = BatchImageSearchState()
  }

  fun deleteCatalogo(catalogoId: Long, eliminarProductos: Boolean) {
    viewModelScope.launch {
      repository.deleteCatalogo(catalogoId, eliminarProductos)
      showMessage(if (eliminarProductos) "Catálogo y productos eliminados" else "Archivo de catálogo eliminado")
    }
  }

  // --- Armado de Pedidos (con borrador persistente en SQLite) ---

  private suspend fun restorePersistedOrderDraft() {
    val validIds = proveedoresResumen.value.map { it.proveedor.id }.toSet()
    val allRaw = runCatching { repository.loadAllOrderDraftsJson() }.getOrDefault(emptyMap())
    val hydrated = draftController.hydrateAll(allRaw, validIds)
    if (hydrated.isNotEmpty()) {
      _orderDraft.value = hydrated.values.first()
      _draftCountsByProveedor.value = draftController.draftCountsByProveedor()
      return
    }
    // Compatibilidad con borrador único heredado v9
    val legacyRaw = runCatching { repository.loadSavedOrderDraftJson() }.getOrNull() ?: return
    val decoded = draftController.decodeDraft(legacyRaw) ?: return
    val provId = decoded.proveedorId
    if (provId != null && provId !in validIds) {
      repository.saveOrderDraftJson(null)
      return
    }
    draftController.store(decoded)
    _orderDraft.value = decoded
    _draftCountsByProveedor.value = draftController.draftCountsByProveedor()
  }

  private fun persistDraftAsync(draft: OrderDraftState, immediate: Boolean = false) {
    draftController.store(draft)
    _draftCountsByProveedor.value = draftController.draftCountsByProveedor()
    draftPersistJob?.cancel()
    draftPersistJob = viewModelScope.launch {
      val hasContent = draftController.hasContent(draft)
      if (!immediate && hasContent) {
        delay(220L)
      }
      val serialized = withContext(Dispatchers.Default) {
        draftController.encodeDraft(draft)
      }
      val provKey = draft.proveedorId ?: 0L
      runCatching {
        repository.saveOrderDraftForProveedor(provKey, serialized)
        // Mantener vacío el slot legado único si se limpió
        if (serialized == null && provKey == 0L) repository.saveOrderDraftJson(null)
      }
    }
  }

  private fun replaceOrderDraft(next: OrderDraftState, immediate: Boolean = false) {
    _orderDraft.value = next
    persistDraftAsync(next, immediate = immediate)
  }

  private fun updateOrderDraft(transform: (OrderDraftState) -> OrderDraftState) {
    var updated = _orderDraft.value
    _orderDraft.update { current ->
      updated = transform(current)
      updated
    }
    persistDraftAsync(updated)
  }

  fun startOrderForProveedor(proveedorId: Long) {
    val current = _orderDraft.value
    if (current.proveedorId == proveedorId) return
    // Guardar el borrador actual en el controlador multi-proveedor y restaurar el del destino
    draftController.store(current)
    val savedForTarget = draftController.getForProveedor(proveedorId)
    val next = savedForTarget ?: OrderDraftState(proveedorId = proveedorId)
    _orderDraft.value = next
    _draftCountsByProveedor.value = draftController.draftCountsByProveedor()
    persistDraftAsync(current, immediate = true)
  }

  fun incrementProduct(producto: Producto) {
    updateOrderDraft { draft ->
      if (draft.proveedorId != null && draft.proveedorId != producto.proveedorId) {
        draftController.store(draft)
        val target = draftController.getForProveedor(producto.proveedorId) ?: OrderDraftState(proveedorId = producto.proveedorId)
        val nextQty = (target.quantitiesByProductId[producto.id] ?: 0.0) + 1.0
        target.copy(
          proveedorId = producto.proveedorId,
          quantitiesByProductId = target.quantitiesByProductId + (producto.id to nextQty),
        )
      } else {
        val currentQty = draft.quantitiesByProductId[producto.id] ?: 0.0
        draft.copy(
          proveedorId = producto.proveedorId,
          quantitiesByProductId = draft.quantitiesByProductId + (producto.id to (currentQty + 1.0)),
        )
      }
    }
  }

  fun decrementProduct(producto: Producto) {
    updateOrderDraft { draft ->
      val currentQty = draft.quantitiesByProductId[producto.id] ?: 0.0
      val next = (currentQty - 1.0).coerceAtLeast(0.0)
      if (next <= 0.0) {
        draft.copy(
          quantitiesByProductId = draft.quantitiesByProductId - producto.id,
          customPricesByProductId = draft.customPricesByProductId - producto.id,
          customUnitsByProductId = draft.customUnitsByProductId - producto.id,
          clearedPriceProductIds = draft.clearedPriceProductIds - producto.id,
        )
      } else {
        draft.copy(quantitiesByProductId = draft.quantitiesByProductId + (producto.id to next))
      }
    }
  }

  /**
   * Fracciona un producto directamente en el borrador (Unidad, Media caja, Paquete o Bulto)
   * recalculando automáticamente el costo proporcional estimado si el catálogo tiene factor conocido.
   */
  fun setProductFraction(producto: Producto, fraction: OrderFraction) {
    updateOrderDraft { draft ->
      val base = if (draft.proveedorId != null && draft.proveedorId != producto.proveedorId) {
        draftController.store(draft)
        draftController.getForProveedor(producto.proveedorId) ?: OrderDraftState(proveedorId = producto.proveedorId)
      } else {
        draft
      }
      draftController.applyFraction(base, producto, fraction)
    }
  }

  fun setProductQuantityAndPrice(
    producto: Producto,
    quantity: Double,
    unitPrice: Double?,
    customUnit: String? = null,
    savePriceToCatalog: Boolean = false,
  ) {
    val cleanUnit = customUnit?.trim()?.takeIf { it.isNotBlank() }
    val isSameAsCatalogUnit = cleanUnit == null || cleanUnit.equals(producto.unidad.trim(), ignoreCase = true)

    updateOrderDraft { draft ->
      val base = if (draft.proveedorId != null && draft.proveedorId != producto.proveedorId) {
        OrderDraftState(proveedorId = producto.proveedorId)
      } else {
        draft
      }
      if (quantity <= 0.0) {
        return@updateOrderDraft base.copy(
          proveedorId = producto.proveedorId,
          quantitiesByProductId = base.quantitiesByProductId - producto.id,
          customPricesByProductId = base.customPricesByProductId - producto.id,
          customUnitsByProductId = base.customUnitsByProductId - producto.id,
          clearedPriceProductIds = base.clearedPriceProductIds - producto.id,
        )
      }
      val updatedQty = base.quantitiesByProductId + (producto.id to quantity)
      val updatedUnits = if (isSameAsCatalogUnit) {
        base.customUnitsByProductId - producto.id
      } else {
        base.customUnitsByProductId + (producto.id to cleanUnit)
      }
      val (updatedPrices, updatedCleared) = when {
        unitPrice != null -> (base.customPricesByProductId + (producto.id to unitPrice)) to (base.clearedPriceProductIds - producto.id)
        !isSameAsCatalogUnit -> (base.customPricesByProductId - producto.id) to (base.clearedPriceProductIds + producto.id)
        else -> (base.customPricesByProductId - producto.id) to (base.clearedPriceProductIds + producto.id)
      }
      base.copy(
        proveedorId = producto.proveedorId,
        quantitiesByProductId = updatedQty,
        customPricesByProductId = updatedPrices,
        customUnitsByProductId = updatedUnits,
        clearedPriceProductIds = updatedCleared,
      )
    }

    // Protección: solo guardar al catálogo si la presentación coincide con la unidad base del catálogo
    if (savePriceToCatalog && unitPrice != null && isSameAsCatalogUnit) {
      viewModelScope.launch {
        repository.saveProducto(producto.copy(precio = unitPrice), pricingSettingsStore.settings.value)
      }
    }
  }

  fun addManualItem(nombre: String, cantidad: Double, unidad: String, precio: Double?) {
    if (nombre.isBlank() || cantidad <= 0.0) return
    updateOrderDraft { draft ->
      val newItem = PedidoItem(
        nombre = nombre.trim(),
        unidad = unidad.trim().ifBlank { "u" },
        precioUnitario = precio,
        cantidad = cantidad,
      )
      draft.copy(manualItems = draft.manualItems + newItem)
    }
  }

  fun removeManualItem(index: Int) {
    updateOrderDraft { draft ->
      if (index !in draft.manualItems.indices) return@updateOrderDraft draft
      draft.copy(manualItems = draft.manualItems.filterIndexed { i, _ -> i != index })
    }
  }

  fun setOrderNotes(notas: String) {
    updateOrderDraft { it.copy(notas = notas) }
  }

  fun setOrderIncludePrices(incluir: Boolean) {
    updateOrderDraft { it.copy(incluirPrecios = incluir) }
  }

  fun saveBusinessProfile(
    nombreNegocio: String,
    rif: String,
    direccion: String,
    telefono: String,
  ) {
    businessProfileStore.save(nombreNegocio, rif, direccion, telefono)
    showMessage("Datos de tu negocio guardados para las Órdenes de Compra")
  }

  suspend fun searchProductsFts(
    query: String,
    proveedorId: Long? = null,
    limit: Int = 80,
  ): List<Producto> {
    return repository.searchProductsFts(query = query, proveedorId = proveedorId, limit = limit)
  }

  fun prefillHabitualOrderForCurrentProveedor() {
    val draft = _orderDraft.value
    val provId = draft.proveedorId ?: proveedoresResumen.value.firstOrNull()?.proveedor?.id ?: return
    viewModelScope.launch {
      val suggestions = repository.getHabitualReorderSuggestions(provId, limit = 40)
      if (suggestions.isEmpty()) {
        showMessage("Aún no hay pedidos enviados o recibidos de este proveedor para calcular su pedido habitual")
        return@launch
      }
      val validProdIds = productos.value.asSequence()
        .filter { it.proveedorId == provId }
        .map { it.id }
        .toSet()
      val applicable = suggestions.filter { it.productoId in validProdIds && it.cantidadSugerida > 0.0 }
      if (applicable.isEmpty()) {
        showMessage("Los productos de pedidos anteriores ya no están en el catálogo actual de este proveedor")
        return@launch
      }
      var addedCount = 0
      updateOrderDraft { current ->
        val updatedMap = current.quantitiesByProductId.toMutableMap()
        for (sug in applicable) {
          if ((updatedMap[sug.productoId] ?: 0.0) <= 0.0) {
            updatedMap[sug.productoId] = sug.cantidadSugerida
            addedCount++
          }
        }
        current.copy(
          proveedorId = provId,
          quantitiesByProductId = updatedMap,
        )
      }
      if (addedCount > 0) {
        showMessage("$addedCount producto(s) habituales precargados según tu historial SQLite")
      } else {
        showMessage("Los productos habituales ya estaban en este pedido")
      }
    }
  }

  fun prefillLowStockForCurrentProveedor(onlyOutOfStock: Boolean = false) {
    val draft = _orderDraft.value
    val provId = draft.proveedorId ?: proveedoresResumen.value.firstOrNull()?.proveedor?.id ?: return
    prefillStockAlertsForProveedor(proveedorId = provId, onlyOutOfStock = onlyOutOfStock)
  }

  fun prefillStockAlertsForProveedor(
    proveedorId: Long,
    onlyOutOfStock: Boolean = false,
  ) {
    val threshold = isaacPosSettingsStore.settings.value.lowStockThreshold
    val posById = isaacPosProductos.value.associateBy { it.productoId }
    val matchingProducts = productos.value.filter { prod ->
      if (prod.proveedorId != proveedorId) return@filter false
      val stock = prod.stockPos ?: return@filter false
      val minPos = prod.isaacPosId?.let { posById[it]?.stockMinimo } ?: threshold
      if (onlyOutOfStock) {
        stock <= 0.0
      } else {
        stock <= maxOf(threshold, minPos)
      }
    }
    if (matchingProducts.isEmpty()) {
      val label = if (onlyOutOfStock) "productos agotados (stock 0)" else "productos agotados o por agotarse (≤ ${threshold.toInt()})"
      showMessage("Este proveedor no tiene $label")
      return
    }
    var addedCount = 0
    updateOrderDraft { current ->
      if (current.proveedorId != null && current.proveedorId != proveedorId) {
        draftController.store(current)
      }
      val baseDraft = if (current.proveedorId == proveedorId && current.editingPedidoId == null) {
        current
      } else {
        draftController.getForProveedor(proveedorId)?.takeIf { it.editingPedidoId == null }
          ?: OrderDraftState(proveedorId = proveedorId)
      }
      val baseMap = baseDraft.quantitiesByProductId.toMutableMap()
      for (prod in matchingProducts) {
        if ((baseMap[prod.id] ?: 0.0) <= 0.0) {
          val minPos = prod.isaacPosId?.let { posById[it]?.stockMinimo }
          val unitsPerPack = OrderFractionCalculator.detectUnitsPerPack(prod)
          val suggestion = ReplenishmentCalculator.suggestPacks(
            stockActualPos = prod.stockPos,
            minStockPos = minPos,
            globalThreshold = threshold,
            unitsPerPack = unitsPerPack,
          )
          baseMap[prod.id] = suggestion.suggestedPacks.coerceAtLeast(1.0)
          addedCount++
        }
      }
      baseDraft.copy(proveedorId = proveedorId, quantitiesByProductId = baseMap)
    }
    if (addedCount > 0) {
      val tipo = if (onlyOutOfStock) "agotado(s)" else "agotado(s) / por agotarse"
      showMessage("$addedCount producto(s) $tipo agregados con cantidad sugerida")
    } else {
      showMessage("Todos esos productos ya estaban en el pedido")
    }
  }

  fun clearOrderDraft() {
    val provId = _orderDraft.value.proveedorId
    replaceOrderDraft(OrderDraftState(proveedorId = provId))
  }

  fun buildCurrentPedido(estado: PedidoEstado = PedidoEstado.BORRADOR): Pedido? {
    val draft = _orderDraft.value
    val proveedorId = draft.proveedorId ?: return null
    val proveedor = proveedoresResumen.value.firstOrNull { it.proveedor.id == proveedorId }?.proveedor ?: return null
    val provProducts = productos.value.filter { it.proveedorId == proveedorId }.associateBy { it.id }

    val catalogItems = draft.quantitiesByProductId.entries
      .filter { it.value > 0.0 }
      .mapNotNull { (prodId, qty) ->
        val prod = provProducts[prodId] ?: return@mapNotNull null
        val effectivePrice = draft.effectivePriceFor(prod)
        val effectiveUnit = draft.effectiveUnitFor(prod)
        PedidoItem(
          productoId = prod.id,
          codigo = prod.codigo,
          nombre = prod.nombre,
          unidad = effectiveUnit,
          precioUnitario = effectivePrice,
          cantidad = qty,
        )
      }

    val allItems = catalogItems + draft.manualItems
    if (allItems.isEmpty()) return null

    val catsById = catalogos.value.associateBy { it.id }
    val itemMonedas = catalogItems.mapNotNull { item ->
      val catId = item.productoId?.let { provProducts[it]?.catalogoId }
      catId?.let { catsById[it]?.moneda }
    }
    val resolvedMoneda = if (itemMonedas.isNotEmpty() && itemMonedas.all { it == MonedaCatalogo.VES }) {
      MonedaCatalogo.VES
    } else {
      MonedaCatalogo.USD
    }
    val existingPedido = draft.editingPedidoId?.let { editId ->
      pedidos.value.firstOrNull { it.id == editId }
    }
    val now = System.currentTimeMillis()
    return Pedido(
      id = draft.editingPedidoId ?: 0L,
      proveedorId = proveedor.id,
      proveedorNombre = proveedor.nombre,
      proveedorTelefono = proveedor.telefonoWhatsApp,
      estado = estado,
      notas = draft.notas.trim(),
      incluirPrecios = draft.incluirPrecios,
      creadoEn = existingPedido?.creadoEn ?: now,
      enviadoEn = if (estado == PedidoEstado.ENVIADO) (existingPedido?.enviadoEn ?: now) else existingPedido?.enviadoEn,
      numeroOc = existingPedido?.numeroOc.orEmpty(),
      estadoPago = existingPedido?.estadoPago ?: EstadoPagoPedido.PENDIENTE,
      montoPagado = existingPedido?.montoPagado ?: 0.0,
      fechaVencimiento = existingPedido?.fechaVencimiento,
      recibidoEn = existingPedido?.recibidoEn,
      notasRecepcion = existingPedido?.notasRecepcion.orEmpty(),
      moneda = existingPedido?.moneda?.takeIf { itemMonedas.isEmpty() } ?: resolvedMoneda,
      tasaAplicadaBs = pricingSettingsStore.settings.value.tasaBsPorUsd.takeIf { it > 0.0 }
        ?: existingPedido?.tasaAplicadaBs,
      items = allItems,
    )
  }

  fun saveCurrentOrder(estado: PedidoEstado, onSaved: (Pedido) -> Unit = {}) {
    val pedido = buildCurrentPedido(estado) ?: run {
      showMessage("Agrega al menos un producto al pedido")
      return
    }
    viewModelScope.launch {
      val savedId = repository.savePedido(pedido)
      val savedPedido = pedidos.value.firstOrNull { it.id == savedId } ?: pedido.copy(id = savedId)
      draftController.removeForProveedor(pedido.proveedorId)
      replaceOrderDraft(OrderDraftState(proveedorId = pedido.proveedorId), immediate = true)
      showMessage(
        when (estado) {
          PedidoEstado.BORRADOR -> "Borrador guardado en historial"
          PedidoEstado.ENVIADO -> "Pedido registrado como enviado"
          PedidoEstado.RECIBIDO -> "Pedido guardado"
        }
      )
      onSaved(savedPedido)
    }
  }

  fun loadPedidoIntoDraft(pedido: Pedido, asDuplicate: Boolean) {
    val provProducts = productos.value.filter { it.proveedorId == pedido.proveedorId }.associateBy { it.id }
    val nextDraft = draftController.draftFromPedido(pedido, provProducts, asDuplicate)
    replaceOrderDraft(nextDraft)
  }

  fun addPedidoPago(
    context: Context,
    pedidoId: Long,
    monto: Double,
    moneda: MonedaCatalogo,
    tasaBcv: Double?,
    metodo: String,
    referencia: String,
    notas: String,
    receiptUri: Uri?,
  ) {
    if (monto <= 0.0 || !monto.isFinite()) {
      showMessage("El monto del abono debe ser mayor que 0")
      return
    }
    viewModelScope.launch {
      var savedReceiptPath: String? = null
      if (receiptUri != null) {
        savedReceiptPath = withContext(Dispatchers.IO) {
          runCatching {
            val dir = File(context.filesDir, "payment_receipts").apply { mkdirs() }
            val out = File(dir, "pago_${pedidoId}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(receiptUri)?.use { input ->
              out.outputStream().use { output -> input.copyTo(output) }
            }
            if (out.exists() && out.length() > 0L) out.absolutePath else null
          }.getOrNull()
        }
      }
      repository.addPedidoPago(
        PedidoPago(
          pedidoId = pedidoId,
          monto = monto,
          moneda = moneda,
          tasaBcv = tasaBcv,
          metodo = metodo,
          referencia = referencia,
          comprobanteRuta = savedReceiptPath,
          notas = notas,
        )
      )
      showMessage("Abono registrado correctamente")
    }
  }

  fun deletePedidoPago(pagoId: Long) {
    viewModelScope.launch {
      repository.deletePedidoPago(pagoId)
      showMessage("Abono eliminado")
    }
  }

  fun lookupBarcode(code: String): BarcodeMatchResult {
    return BarcodeCatalogLookup.lookup(
      rawCode = code,
      productos = productos.value,
      proveedores = proveedoresResumen.value.map { it.proveedor },
      posProducts = isaacPosProductos.value,
    )
  }

  fun applyVoiceEntries(entries: List<VoiceParsedEntry>) {
    var added = 0
    for (entry in entries) {
      val prod = entry.matchedProduct
      if (prod != null) {
        if (entry.fraction != null) {
          setProductFraction(prod, entry.fraction)
          val res = OrderFractionCalculator.resolve(prod, entry.fraction)
          setProductQuantityAndPrice(prod, entry.quantity, res.estimatedPrice, res.unitLabel, savePriceToCatalog = false)
        } else {
          val cur = _orderDraft.value.quantitiesByProductId[prod.id] ?: 0.0
          setProductQuantityAndPrice(prod, cur + entry.quantity, prod.precio, prod.unidad, savePriceToCatalog = false)
        }
        added++
      } else {
        addManualItem(
          nombre = entry.searchText,
          cantidad = entry.quantity,
          unidad = entry.fraction?.defaultUnit ?: "u",
          precio = null,
        )
        added++
      }
    }
    showMessage("$added ítem(s) agregados desde el dictado por voz")
  }

  suspend fun auditInvoiceFromUri(uri: Uri): Result<InvoiceAuditResult> {
    return catalogImporter.auditInvoiceFromUri(uri, aiSettingsStore.settings.value)
  }

  fun exportOrderTabular(context: Context, pedido: Pedido, format: OrderTabularExporter.ExportFormat) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val oc = pedido.numeroOc.ifBlank { "OC-${pedido.id}" }
        val table = OrderTabularExporter.buildPurchaseOrderTable(pedido)
        val file = OrderTabularExporter.writeExportFile(context, oc, table, format)
        val opened = OrderTabularExporter.shareExportFile(context, file, format, oc)
        if (!opened) showMessage("No se encontró una app para compartir el archivo")
      }.onFailure { err ->
        showMessage("Error al exportar: ${err.localizedMessage ?: "desconocido"}")
      }
    }
  }

  fun exportPayablesTabular(context: Context, format: OrderTabularExporter.ExportFormat) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val table = OrderTabularExporter.buildPayablesTable(pedidos.value)
        val file = OrderTabularExporter.writeExportFile(context, "cuentas_por_pagar_isaac_orders", table, format)
        val opened = OrderTabularExporter.shareExportFile(context, file, format, "Cuentas por Pagar")
        if (!opened) showMessage("No se encontró una app para compartir el archivo")
      }.onFailure { err ->
        showMessage("Error al exportar: ${err.localizedMessage ?: "desconocido"}")
      }
    }
  }

  fun exportCostVariationsTabular(context: Context, format: OrderTabularExporter.ExportFormat) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val table = OrderTabularExporter.buildCostVariationsTable(pricingSummary.value.priceChanges)
        val file = OrderTabularExporter.writeExportFile(context, "variacion_costos_isaac_orders", table, format)
        val opened = OrderTabularExporter.shareExportFile(context, file, format, "Variación de Costos")
        if (!opened) showMessage("No se encontró una app para compartir el archivo")
      }.onFailure { err ->
        showMessage("Error al exportar: ${err.localizedMessage ?: "desconocido"}")
      }
    }
  }

  fun setRemindersEnabled(context: Context, enabled: Boolean, hourOfDay: Int = 8, minute: Int = 0) {
    reminderSettingsStore.save(enabled, hourOfDay, minute)
    if (enabled) {
      OrderReminderWorker.scheduleDaily(context, hourOfDay, minute)
      showMessage("Recordatorios diarios activados (${String.format(Locale.US, "%02d:%02d", hourOfDay, minute)})")
    } else {
      OrderReminderWorker.cancel(context)
      showMessage("Recordatorios diarios desactivados")
    }
  }

  fun sendTestReminder(context: Context) {
    val ok = OrderReminderWorker.showNotification(
      context = context,
      title = "Isaac Orders · Recordatorio de prueba",
      body = "Las alertas de días de pedido, pagos vencidos y agotados están activas.",
    )
    showMessage(if (ok) "Notificación de prueba enviada" else "Permite las notificaciones en Ajustes de Android")
  }

  fun updatePedidoEstado(pedidoId: Long, estado: PedidoEstado) {
    viewModelScope.launch {
      repository.updatePedidoEstado(pedidoId, estado)
      showMessage("Estado actualizado a ${estado.etiqueta}")
    }
  }

  fun updatePedidoPago(
    pedidoId: Long,
    estadoPago: EstadoPagoPedido,
    montoPagado: Double,
    fechaVencimiento: Long?,
  ) {
    viewModelScope.launch {
      repository.updatePedidoPago(
        pedidoId = pedidoId,
        estadoPago = estadoPago,
        montoPagado = montoPagado,
        fechaVencimiento = fechaVencimiento,
      )
      showMessage("Pago actualizado: ${estadoPago.etiqueta}")
    }
  }

  fun savePedidoRecepcion(
    pedidoId: Long,
    itemsRecepcion: List<RecepcionItemInput>,
    notasRecepcion: String,
    actualizarCatalogoCostos: Boolean,
    onSaved: () -> Unit = {},
  ) {
    viewModelScope.launch {
      val updatedCatalogCosts = repository.savePedidoRecepcion(
        pedidoId = pedidoId,
        itemsRecepcion = itemsRecepcion,
        notasRecepcion = notasRecepcion,
        actualizarCatalogoCostos = actualizarCatalogoCostos,
        pricingSettings = pricingSettingsStore.settings.value,
      )
      val msg = if (updatedCatalogCosts > 0) {
        "Entrega verificada · $updatedCatalogCosts costo(s) actualizados en catálogo"
      } else {
        "Entrega verificada y comparada con el pedido"
      }
      showMessage(msg)
      onSaved()
    }
  }

  fun exportAndSharePurchaseOrderPdf(
    context: Context,
    pedido: Pedido,
    currencySymbol: String,
  ) {
    viewModelScope.launch {
      runCatching {
        val proveedor = proveedoresResumen.value
          .firstOrNull { it.proveedor.id == pedido.proveedorId }
          ?.proveedor
        val file = PurchaseOrderPdfGenerator.generatePdf(
          context = context,
          pedido = pedido,
          proveedor = proveedor,
          businessProfile = businessProfileStore.profile.value,
          currencySymbol = currencySymbol,
          bcvRateBs = pricingSettingsStore.settings.value.tasaBsPorUsd,
        )
        val ocLabel = pedido.numeroOc.ifBlank { "OC-${pedido.id}" }
        val opened = PurchaseOrderPdfGenerator.sharePdf(context, file, ocLabel)
        if (!opened) {
          showMessage("No se encontró una app para compartir el PDF")
        }
      }.onFailure { err ->
        showMessage("No se pudo generar el PDF: ${err.localizedMessage ?: "error"}")
      }
    }
  }

  fun deletePedido(pedidoId: Long, onDeleted: () -> Unit = {}) {
    viewModelScope.launch {
      repository.deletePedido(pedidoId)
      showMessage("Pedido eliminado")
      onDeleted()
    }
  }

  companion object {
    private const val AUTO_SYNC_INTERVAL_MS = 15L * 60L * 1000L
    private const val FOREGROUND_SYNC_INTERVAL_MS = 5L * 60L * 1000L
    private const val BCV_AUTO_REFRESH_MS = 12L * 60L * 60L * 1000L

    fun factory(
      repository: PedidosRepository,
      backupManager: AppBackupManager,
      catalogImporter: CatalogImporter,
      productImageSearcher: ProductImageSearcher,
      aiSettingsStore: AiSettingsStore,
      geminiExtractor: GeminiCatalogExtractor,
      otaSettingsStore: OtaSettingsStore,
      otaUpdater: OtaUpdater,
      isaacPosSettingsStore: IsaacPosSettingsStore,
      isaacPosClient: IsaacPosClient,
      pricingSettingsStore: PricingSettingsStore,
      bcvRateClient: BcvRateClient,
      businessProfileStore: BusinessProfileStore,
      reminderSettingsStore: ReminderSettingsStore,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return AppViewModel(
            repository = repository,
            backupManager = backupManager,
            catalogImporter = catalogImporter,
            productImageSearcher = productImageSearcher,
            aiSettingsStore = aiSettingsStore,
            geminiExtractor = geminiExtractor,
            otaSettingsStore = otaSettingsStore,
            otaUpdater = otaUpdater,
            isaacPosSettingsStore = isaacPosSettingsStore,
            isaacPosClient = isaacPosClient,
            pricingSettingsStore = pricingSettingsStore,
            bcvRateClient = bcvRateClient,
            businessProfileStore = businessProfileStore,
            reminderSettingsStore = reminderSettingsStore,
          ) as T
        }
      }
  }
}
