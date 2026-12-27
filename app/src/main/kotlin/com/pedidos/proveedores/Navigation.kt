package com.pedidos.proveedores

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.pedidos.proveedores.data.local.AppThemeMode
import com.pedidos.proveedores.domain.barcode.BarcodeMatchResult
import com.pedidos.proveedores.domain.export.OrderTabularExporter
import com.pedidos.proveedores.domain.model.Pedido
import com.pedidos.proveedores.domain.model.PedidoEstado
import com.pedidos.proveedores.domain.parser.PendingSharedPayload
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.domain.parser.SharedInboxStaging
import com.pedidos.proveedores.domain.whatsapp.WhatsAppOrderFormatter
import com.pedidos.proveedores.domain.whatsapp.WhatsAppSender
import com.pedidos.proveedores.ui.AppViewModel
import com.pedidos.proveedores.ui.IsaacPosSyncUiState
import com.pedidos.proveedores.ui.OtaUiState
import com.pedidos.proveedores.ui.components.AiSettingsDialog
import com.pedidos.proveedores.ui.components.BackupRestoreDialog
import com.pedidos.proveedores.ui.components.BarcodeScannerDialog
import com.pedidos.proveedores.ui.components.BusinessProfileDialog
import com.pedidos.proveedores.ui.components.IndustrialBottomNavBar
import com.pedidos.proveedores.ui.components.OtaUpdateDialog
import com.pedidos.proveedores.ui.components.SharedProviderPickerDialog
import com.pedidos.proveedores.ui.components.VoiceOrderDialog
import com.pedidos.proveedores.ui.components.WhatsAppPreviewDialog
import com.pedidos.proveedores.ui.screens.AjustesScreen
import com.pedidos.proveedores.ui.screens.AlertasStockScreen
import com.pedidos.proveedores.ui.screens.ConciliarCatalogoScreen
import com.pedidos.proveedores.ui.screens.HistorialPedidosScreen
import com.pedidos.proveedores.ui.screens.ImportarCatalogoScreen
import com.pedidos.proveedores.ui.screens.IsaacPosSyncScreen
import com.pedidos.proveedores.ui.screens.NuevoPedidoScreen
import com.pedidos.proveedores.ui.screens.PedidoDetalleScreen
import com.pedidos.proveedores.ui.screens.PreciosInteligenciaScreen
import com.pedidos.proveedores.ui.screens.ProveedorDetalleScreen
import com.pedidos.proveedores.ui.screens.ProveedoresScreen
import com.pedidos.proveedores.ui.screens.RecepcionPedidoScreen
import com.pedidos.proveedores.ui.screens.VisorImagenScreen
import com.pedidos.proveedores.ui.screens.VisorPdfScreen
import com.pedidos.proveedores.ui.screens.VisorTextoScreen

private const val TAB_RESUMEN = 0
private const val TAB_PEDIR = 1
private const val TAB_PEDIDOS = 2
private const val TAB_COMPRAS = 3
private const val TAB_AJUSTES = 4

@Composable
fun MainNavigation(
  viewModel: AppViewModel,
  themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  onCycleTheme: () -> Unit = {},
  pendingSharedPayload: PendingSharedPayload? = null,
  onConsumeSharedPayload: () -> Unit = {},
) {
  val context = LocalContext.current
  val backStack = rememberNavBackStack(HomeRoute)
  var selectedTab by rememberSaveable { mutableIntStateOf(TAB_RESUMEN) }

  val proveedores by viewModel.proveedoresResumen.collectAsStateWithLifecycle()
  val productos by viewModel.productos.collectAsStateWithLifecycle()
  val catalogos by viewModel.catalogos.collectAsStateWithLifecycle()
  val pedidos by viewModel.pedidos.collectAsStateWithLifecycle()
  val importState by viewModel.importState.collectAsStateWithLifecycle()
  val orderDraft by viewModel.orderDraft.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
  val aiSettings by viewModel.aiSettings.collectAsStateWithLifecycle()
  val aiTestRunning by viewModel.aiTestRunning.collectAsStateWithLifecycle()
  val aiTestFeedback by viewModel.aiTestFeedback.collectAsStateWithLifecycle()
  val otaSettings by viewModel.otaSettings.collectAsStateWithLifecycle()
  val otaState by viewModel.otaState.collectAsStateWithLifecycle()
  val isaacPosSettings by viewModel.isaacPosSettings.collectAsStateWithLifecycle()
  val isaacPosState by viewModel.isaacPosState.collectAsStateWithLifecycle()
  val isaacPosProductos by viewModel.isaacPosProductos.collectAsStateWithLifecycle()
  val pricingSettings by viewModel.pricingSettings.collectAsStateWithLifecycle()
  val pricingSummary by viewModel.pricingSummary.collectAsStateWithLifecycle()
  val bcvRefreshing by viewModel.bcvRefreshing.collectAsStateWithLifecycle()
  val batchImageSearch by viewModel.batchImageSearch.collectAsStateWithLifecycle()
  val backupRunning by viewModel.backupRunning.collectAsStateWithLifecycle()
  val backupStatusMessage by viewModel.backupStatusMessage.collectAsStateWithLifecycle()
  val businessProfile by viewModel.businessProfile.collectAsStateWithLifecycle()
  val extractingProviderLogo by viewModel.extractingProviderLogo.collectAsStateWithLifecycle()
  val reminderSettings by viewModel.reminderSettings.collectAsStateWithLifecycle()
  val syncHeartbeat by viewModel.syncHeartbeat.collectAsStateWithLifecycle()
  val draftCountsByProveedor by viewModel.draftCountsByProveedor.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current

  // Auto-sincronización silenciosa con Isaac POS cada vez que vuelves a la app (si pasaron >= 5 min)
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.syncIsaacPosIfStale()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val posMinStockById = remember(isaacPosProductos) {
    isaacPosProductos.associate { it.productoId to it.stockMinimo }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  var whatsAppDialogPedido by remember { mutableStateOf<Pair<Pedido, Boolean>?>(null) }
  var showAiSettingsDialog by remember { mutableStateOf(false) }
  var showOtaDialog by remember { mutableStateOf(false) }
  var showBackupDialog by remember { mutableStateOf(false) }
  var showBusinessProfileDialog by remember { mutableStateOf(false) }
  var showBarcodeScanner by remember { mutableStateOf(false) }
  var barcodeResultDialog by remember { mutableStateOf<BarcodeMatchResult?>(null) }
  var showVoiceOrderDialog by remember { mutableStateOf(false) }
  var openPendingPaymentsTrigger by remember { mutableIntStateOf(0) }

  fun currencySymbolForPedido(pedido: Pedido): String = pedido.simboloMoneda

  val otaAvailableTag = when (val s = otaState) {
    is OtaUiState.UpdateAvailable -> s.release.tagName
    is OtaUiState.ReadyToInstall -> s.release.tagName
    else -> null
  }

  LaunchedEffect(snackbarMessage) {
    snackbarMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      viewModel.clearMessage()
    }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { outerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(outerPadding),
    ) {
      NavDisplay(
        backStack = backStack,
        onBack = {
          if (backStack.lastOrNull() is ImportarCatalogoRoute) {
            viewModel.cancelCatalogImport()
          }
          backStack.removeLastOrNull()
        },
        entryProvider = entryProvider {
          entry<HomeRoute> {
            val totalOutOfStock = remember(proveedores) { proveedores.sumOf { it.productosAgotados } }
            val totalCriticalAlerts = remember(proveedores) {
              proveedores.sumOf { it.productosAgotados + it.productosPorAgotarse }
            }
            val overdueCount = remember(proveedores) {
              proveedores.count { it.tienePagosVencidos }
            }
            val hasPosError = isaacPosState is IsaacPosSyncUiState.Error ||
              (syncHeartbeat?.status?.equals("error", ignoreCase = true) == true)
            val settingsNeedsAttention = hasPosError || otaAvailableTag != null || !aiSettings.isConfigured

            Column(modifier = Modifier.fillMaxSize()) {
              Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                  TAB_RESUMEN -> ProveedoresScreen(
                    proveedores = proveedores,
                    aiConfigured = aiSettings.isConfigured,
                    isaacPosSyncedCount = isaacPosProductos.size,
                    isaacPosLastSyncMillis = isaacPosSettings.lastSyncMillis,
                    isaacPosSyncError = (isaacPosState as? IsaacPosSyncUiState.Error)?.message,
                    otaAvailableTag = otaAvailableTag,
                    themeMode = themeMode,
                    remindersEnabled = reminderSettings.enabled,
                    onToggleReminders = { enabled ->
                      viewModel.setRemindersEnabled(context, enabled, reminderSettings.hourOfDay, reminderSettings.minute)
                    },
                    onSendTestReminder = { viewModel.sendTestReminder(context) },
                    onOpenBarcodeScanner = { showBarcodeScanner = true },
                    onCycleTheme = onCycleTheme,
                    onOpenAiSettings = {
                      viewModel.resetAiTestFeedback()
                      showAiSettingsDialog = true
                    },
                    onOpenBusinessProfile = { showBusinessProfileDialog = true },
                    onOpenOtaDialog = { showOtaDialog = true },
                    onOpenBackupDialog = {
                      viewModel.resetBackupFeedback()
                      showBackupDialog = true
                    },
                    onOpenIsaacPos = { backStack.add(IsaacPosSyncRoute) },
                    onOpenStockAlerts = { onlyOut -> backStack.add(AlertasStockRoute(onlyOutOfStock = onlyOut)) },
                    onOpenPendingPayments = {
                      openPendingPaymentsTrigger++
                      selectedTab = TAB_PEDIDOS
                    },
                    onSearchProductsFts = { q -> viewModel.searchProductsFts(query = q, proveedorId = null, limit = 20) },
                    onSaveProveedor = { prov ->
                      viewModel.saveProveedor(prov) { newId ->
                        if (prov.id == 0L) {
                          backStack.add(ProveedorDetalleRoute(newId))
                        }
                      }
                    },
                    onOpenProveedor = { id -> backStack.add(ProveedorDetalleRoute(id)) },
                    onStartOrder = { id ->
                      viewModel.startOrderForProveedor(id)
                      selectedTab = TAB_PEDIR
                    },
                    onPrefillProviderAlerts = { id ->
                      viewModel.prefillStockAlertsForProveedor(proveedorId = id, onlyOutOfStock = false)
                      selectedTab = TAB_PEDIR
                    },
                    modifier = Modifier.fillMaxSize(),
                  )

                  TAB_PEDIR -> {
                    val previewPedido = remember(orderDraft, proveedores, productos) {
                      viewModel.buildCurrentPedido(PedidoEstado.BORRADOR)
                    }
                    NuevoPedidoScreen(
                      proveedores = proveedores,
                      allProductos = productos,
                      allCatalogos = catalogos,
                      draft = orderDraft,
                      currentPedidoPreview = previewPedido,
                      lowStockThreshold = isaacPosSettings.lowStockThreshold,
                      posMinStockById = posMinStockById,
                      draftCountsByProveedor = draftCountsByProveedor,
                      onSelectProveedor = { viewModel.startOrderForProveedor(it) },
                      onOpenBarcodeScanner = { showBarcodeScanner = true },
                      onOpenVoiceOrder = { showVoiceOrderDialog = true },
                      onIncrementProduct = { viewModel.incrementProduct(it) },
                      onDecrementProduct = { viewModel.decrementProduct(it) },
                      onSelectProductFraction = { prod, fraction ->
                        viewModel.setProductFraction(prod, fraction)
                      },
                      onSetProductQuantityAndPrice = { prod, qty, price, customUnit, saveToCatalog ->
                        viewModel.setProductQuantityAndPrice(prod, qty, price, customUnit, saveToCatalog)
                      },
                      onAddManualItem = { n, c, u, p -> viewModel.addManualItem(n, c, u, p) },
                      onRemoveManualItem = { viewModel.removeManualItem(it) },
                      onNotesChange = { viewModel.setOrderNotes(it) },
                      onClearDraft = { viewModel.clearOrderDraft() },
                      onOpenProveedorCatalog = { id -> backStack.add(ProveedorDetalleRoute(id)) },
                      onOpenPdf = { ruta, titulo -> backStack.add(VisorPdfRoute(ruta, titulo)) },
                      onSaveDraft = {
                        viewModel.saveCurrentOrder(PedidoEstado.BORRADOR) {
                          selectedTab = TAB_PEDIDOS
                        }
                      },
                      onOpenWhatsAppPreview = {
                        val pedido = viewModel.buildCurrentPedido(PedidoEstado.ENVIADO)
                        if (pedido != null) {
                          whatsAppDialogPedido = pedido to true
                        } else {
                          viewModel.showMessage("Agrega al menos un producto al pedido")
                        }
                      },
                      onGoToProveedores = { selectedTab = TAB_RESUMEN },
                      onPrefillLowStock = { viewModel.prefillLowStockForCurrentProveedor(onlyOutOfStock = false) },
                      onPrefillOutOfStock = { viewModel.prefillLowStockForCurrentProveedor(onlyOutOfStock = true) },
                      onPrefillHabitual = { viewModel.prefillHabitualOrderForCurrentProveedor() },
                      onSearchProductsFts = { q, provId -> viewModel.searchProductsFts(query = q, proveedorId = provId, limit = 120) },
                      modifier = Modifier.fillMaxSize(),
                    )
                  }

                  TAB_PEDIDOS -> HistorialPedidosScreen(
                    pedidos = pedidos,
                    openPendingPaymentsTrigger = openPendingPaymentsTrigger,
                    onOpenBusinessProfile = { showBusinessProfileDialog = true },
                    onExportPayables = { isXlsx ->
                      val fmt = if (isXlsx) OrderTabularExporter.ExportFormat.XLSX else OrderTabularExporter.ExportFormat.CSV
                      viewModel.exportPayablesTabular(context, fmt)
                    },
                    onOpenPedido = { id -> backStack.add(PedidoDetalleRoute(id)) },
                    modifier = Modifier.fillMaxSize(),
                  )

                  TAB_COMPRAS -> PreciosInteligenciaScreen(
                    summary = pricingSummary,
                    pricingSettings = pricingSettings,
                    lowStockThreshold = isaacPosSettings.lowStockThreshold,
                    bcvRefreshing = bcvRefreshing,
                    onFetchBcvRate = { viewModel.fetchOfficialBcvRate(silent = false) },
                    onSavePricingSettings = { rate, src, iva, minSave ->
                      viewModel.savePricingSettings(rate, src, iva, minSave)
                    },
                    onUpdateMinSavingsPercent = { viewModel.updateMinOptimalSavingsPercent(it) },
                    onUpdateProductPackTax = { prodId, units, gravado ->
                      viewModel.updateProductoPricingOverrides(prodId, units, gravado)
                    },
                    onCreateOptimalDrafts = { plan ->
                      viewModel.createDraftOrdersFromOptimalPlan(plan) { created ->
                        if (created > 0) {
                          selectedTab = TAB_PEDIDOS
                        }
                      }
                    },
                    onExportCostVariations = { isXlsx ->
                      val fmt = if (isXlsx) OrderTabularExporter.ExportFormat.XLSX else OrderTabularExporter.ExportFormat.CSV
                      viewModel.exportCostVariationsTabular(context, fmt)
                    },
                    modifier = Modifier.fillMaxSize(),
                  )

                  TAB_AJUSTES -> {
                    LaunchedEffect(Unit) { viewModel.refreshSyncHeartbeat() }
                    AjustesScreen(
                      isaacPosSyncedCount = isaacPosProductos.size,
                      isaacPosLastSyncMillis = isaacPosSettings.lastSyncMillis,
                      isaacPosSyncError = (isaacPosState as? IsaacPosSyncUiState.Error)?.message,
                      syncHeartbeat = syncHeartbeat,
                      criticalAlertsCount = totalCriticalAlerts,
                      outOfStockCount = totalOutOfStock,
                      aiConfigured = aiSettings.isConfigured,
                      businessProfileConfigured = businessProfile.isConfigured,
                      businessName = businessProfile.nombreNegocio,
                      remindersEnabled = reminderSettings.enabled,
                      themeMode = themeMode,
                      otaAvailableTag = otaAvailableTag,
                      onOpenIsaacPos = { backStack.add(IsaacPosSyncRoute) },
                      onOpenStockAlerts = { onlyOut -> backStack.add(AlertasStockRoute(onlyOutOfStock = onlyOut)) },
                      onOpenAiSettings = {
                        viewModel.resetAiTestFeedback()
                        showAiSettingsDialog = true
                      },
                      onOpenBusinessProfile = { showBusinessProfileDialog = true },
                      onToggleReminders = { enabled ->
                        viewModel.setRemindersEnabled(context, enabled, reminderSettings.hourOfDay, reminderSettings.minute)
                      },
                      onSendTestReminder = { viewModel.sendTestReminder(context) },
                      onOpenBackup = {
                        viewModel.resetBackupFeedback()
                        showBackupDialog = true
                      },
                      onCycleTheme = onCycleTheme,
                      onOpenOta = { showOtaDialog = true },
                      modifier = Modifier.fillMaxSize(),
                    )
                  }
                }
              }

              IndustrialBottomNavBar(
                selectedTab = selectedTab,
                orderBadgeCount = orderDraft.itemCount,
                criticalAlertsCount = totalCriticalAlerts,
                overduePaymentsCount = overdueCount,
                settingsAttention = settingsNeedsAttention,
                onSelectTab = { selectedTab = it },
              )
            }
          }

          entry<ProveedorDetalleRoute> { route ->
            val proveedor = proveedores.firstOrNull { it.proveedor.id == route.proveedorId }?.proveedor
            val provCatalogs = catalogos.filter { it.proveedorId == route.proveedorId }
            val provProducts = productos.filter { it.proveedorId == route.proveedorId }

            ProveedorDetalleScreen(
              proveedor = proveedor,
              catalogos = provCatalogs,
              productos = provProducts,
              onBack = { backStack.removeLastOrNull() },
              onUpdateProveedor = { viewModel.saveProveedor(it) },
              onDeleteProveedor = {
                viewModel.deleteProveedor(route.proveedorId) {
                  backStack.removeLastOrNull()
                }
              },
              onPickCatalogFile = { uri ->
                viewModel.startCatalogImport(route.proveedorId, uri)
                backStack.add(ImportarCatalogoRoute(route.proveedorId))
              },
              onPickCatalogImages = { uris ->
                viewModel.startImagesImport(route.proveedorId, uris)
                backStack.add(ImportarCatalogoRoute(route.proveedorId))
              },
              onPickCatalogText = { rawText ->
                viewModel.startPlainTextImport(route.proveedorId, rawText)
                backStack.add(ImportarCatalogoRoute(route.proveedorId))
              },
              onOpenPdf = { ruta, titulo -> backStack.add(VisorPdfRoute(ruta, titulo)) },
              onOpenImages = { rutas, titulo -> backStack.add(VisorImagenRoute(rutas, titulo)) },
              onOpenText = { ruta, titulo -> backStack.add(VisorTextoRoute(ruta, titulo)) },
              onDeleteCatalogo = { catId, delProds -> viewModel.deleteCatalogo(catId, delProds) },
              onUpdateCatalogoPricing = { catId, moneda, tasaFija, modoIva, ivaPct ->
                viewModel.updateCatalogPricingConfig(catId, moneda, tasaFija, modoIva, ivaPct)
              },
              globalRateBs = pricingSettings.tasaBsPorUsd,
              lowStockThreshold = isaacPosSettings.lowStockThreshold,
              posMinStockById = posMinStockById,
              batchImageSearch = batchImageSearch,
              onSaveProducto = { prod, photoUri -> viewModel.saveProducto(prod, photoUri) },
              onDeleteProducto = { viewModel.deleteProducto(it) },
              onSearchProductImages = { q, code, exact -> viewModel.searchProductImageCandidates(q, code, exact) },
              onLoadImagePreview = { url -> viewModel.loadProductImagePreview(url) },
              onSelectCandidateForProduct = { prod, cand -> viewModel.assignWebImageToSavedProduct(prod, cand) },
              onClearImageForProduct = { prod -> viewModel.clearImageFromSavedProduct(prod) },
              onAutoFetchMissingImages = { viewModel.autoFetchMissingImagesForProveedor(route.proveedorId) },
              onCancelBatchImageSearch = { viewModel.cancelBatchImageSearch() },
              onSearchProductsFts = { q -> viewModel.searchProductsFts(query = q, proveedorId = route.proveedorId, limit = 120) },
              extractingLogo = extractingProviderLogo,
              onExtractLogoFromCatalog = { viewModel.extractLogoFromLatestCatalog(route.proveedorId) },
              onPickLogoFromGallery = { uri -> viewModel.updateProveedorLogoFromUri(route.proveedorId, uri) },
              onClearLogo = { viewModel.clearProveedorLogo(route.proveedorId) },
              onStartOrder = {
                viewModel.startOrderForProveedor(route.proveedorId)
                selectedTab = TAB_PEDIR
                while (backStack.size > 1) {
                  backStack.removeLastOrNull()
                }
              },
              onOpenConciliar = { backStack.add(ConciliarCatalogoRoute(route.proveedorId)) },
            )
          }

          entry<ImportarCatalogoRoute> { route ->
            ImportarCatalogoScreen(
              state = importState,
              aiConfigured = aiSettings.isConfigured,
              globalRateBs = pricingSettings.tasaBsPorUsd,
              batchImageSearch = batchImageSearch,
              onToggleItem = { viewModel.toggleImportedItem(it) },
              onSelectAll = { viewModel.selectAllImported(it) },
              onUpdateItem = { viewModel.updateImportedItem(it) },
              onSetImportMode = { viewModel.setImportMode(it) },
              onSetPricingConfig = { moneda, tasaFija, modoIva, ivaPct ->
                viewModel.setImportPricingConfig(moneda, tasaFija, modoIva, ivaPct)
              },
              onOpenPdfPreview = { ruta, titulo -> backStack.add(VisorPdfRoute(ruta, titulo)) },
              onOpenImagesPreview = { rutas, titulo -> backStack.add(VisorImagenRoute(rutas, titulo)) },
              onOpenTextPreview = { ruta, titulo -> backStack.add(VisorTextoRoute(ruta, titulo)) },
              onExtractWithAi = { viewModel.reExtractCurrentWithGemini() },
              onOpenAiSettings = {
                viewModel.resetAiTestFeedback()
                showAiSettingsDialog = true
              },
              onSearchProductImages = { q, code, exact -> viewModel.searchProductImageCandidates(q, code, exact) },
              onLoadImagePreview = { url -> viewModel.loadProductImagePreview(url) },
              onSelectCandidateForItem = { tempId, cand -> viewModel.assignWebImageToImportedItem(tempId, cand) },
              onPickGalleryPhotoForItem = { tempId, uri -> viewModel.assignLocalPhotoToImportedItem(tempId, uri) },
              onClearImageForItem = { tempId -> viewModel.clearImageFromImportedItem(tempId) },
              onAutoFetchMissingImages = { viewModel.autoFetchMissingImagesForImport() },
              onCancelBatchImageSearch = { viewModel.cancelBatchImageSearch() },
              onSetApplyLogo = { viewModel.setApplyDetectedLogo(it) },
              onPickCustomLogo = { uri -> viewModel.replaceImportedLogoFromGallery(uri) },
              onClearDetectedLogo = { viewModel.clearImportedLogo() },
              onConfirmImport = {
                viewModel.confirmCatalogImport { saveRes ->
                  backStack.removeLastOrNull()
                  if (saveRes.unlinkedCount > 0 && isaacPosProductos.isNotEmpty()) {
                    backStack.add(ConciliarCatalogoRoute(route.proveedorId))
                  }
                }
              },
              onCancel = {
                viewModel.cancelCatalogImport()
                backStack.removeLastOrNull()
              },
            )
          }

          entry<ConciliarCatalogoRoute> { route ->
            val proveedor = proveedores.firstOrNull { it.proveedor.id == route.proveedorId }?.proveedor
            val provCatalogs = catalogos.filter { it.proveedorId == route.proveedorId }
            val provProducts = productos.filter { it.proveedorId == route.proveedorId }

            ConciliarCatalogoScreen(
              proveedor = proveedor,
              catalogos = provCatalogs,
              providerProducts = provProducts,
              allPosProducts = isaacPosProductos,
              lowStockThreshold = isaacPosSettings.lowStockThreshold,
              onBack = { backStack.removeLastOrNull() },
              onOpenIsaacPosSync = { backStack.add(IsaacPosSyncRoute) },
              onApproveLinks = { links -> viewModel.reconcileCatalogLinks(route.proveedorId, links) },
              onUnlinkProduct = { localId -> viewModel.unlinkCatalogProductFromPos(localId) },
              onAddPosOnlyToProvider = { pos -> viewModel.assignIsaacPosProductsToProveedor(route.proveedorId, listOf(pos)) },
              onStartOrderWithLowStock = {
                viewModel.startOrderForProveedor(route.proveedorId)
                viewModel.prefillLowStockForCurrentProveedor()
                selectedTab = TAB_PEDIR
                while (backStack.size > 1) {
                  backStack.removeLastOrNull()
                }
              },
            )
          }

          entry<VisorPdfRoute> { route ->
            VisorPdfScreen(
              rutaLocal = route.rutaLocal,
              titulo = route.titulo,
              onBack = { backStack.removeLastOrNull() },
            )
          }

          entry<VisorImagenRoute> { route ->
            VisorImagenScreen(
              rutas = route.rutas,
              titulo = route.titulo,
              onBack = { backStack.removeLastOrNull() },
            )
          }

          entry<VisorTextoRoute> { route ->
            VisorTextoScreen(
              rutaLocal = route.rutaLocal,
              titulo = route.titulo,
              onCopyText = { txt ->
                WhatsAppSender.copyToClipboard(context, txt)
                viewModel.showMessage("Texto copiado al portapapeles")
              },
              onBack = { backStack.removeLastOrNull() },
            )
          }

          entry<IsaacPosSyncRoute> {
            LaunchedEffect(Unit) { viewModel.refreshSyncHeartbeat() }
            IsaacPosSyncScreen(
              settings = isaacPosSettings,
              syncState = isaacPosState,
              posProducts = isaacPosProductos,
              localProveedores = proveedores,
              localProductos = productos,
              syncHeartbeat = syncHeartbeat,
              onBack = { backStack.removeLastOrNull() },
              onSaveSettings = { url, key, low -> viewModel.saveIsaacPosSettings(url, key, low) },
              onTestConnection = { url, key -> viewModel.testIsaacPosConnection(url, key) },
              onSignInAuth = { url, key, email, pass -> viewModel.signInIsaacPosAuth(url, key, email, pass) },
              onSignOutAuth = { viewModel.signOutIsaacPosAuth() },
              onSyncNow = { viewModel.syncIsaacPosNow() },
              onSyncLocalAssignmentsToServer = { viewModel.syncLocalAssignmentsToServer() },
              onAssignToProveedor = { provId, items, syncRemote ->
                viewModel.assignIsaacPosProductsToProveedor(provId, items, syncToServer = syncRemote)
              },
              onCreateProveedorAndAssign = { prov, items, syncRemote ->
                viewModel.createProveedorAndAssignIsaacPos(prov, items, syncToServer = syncRemote)
              },
            )
          }

          entry<AlertasStockRoute> { route ->
            AlertasStockScreen(
              proveedores = proveedores,
              productos = productos,
              posProducts = isaacPosProductos,
              settings = isaacPosSettings,
              syncState = isaacPosState,
              initialOnlyOutOfStock = route.onlyOutOfStock,
              onBack = { backStack.removeLastOrNull() },
              onSyncNow = { viewModel.syncIsaacPosNow(silent = false) },
              onOpenIsaacPosConfig = { backStack.add(IsaacPosSyncRoute) },
              onOrderProviderAlerts = { provId, onlyOut ->
                viewModel.prefillStockAlertsForProveedor(provId, onlyOutOfStock = onlyOut)
                selectedTab = TAB_PEDIR
                while (backStack.size > 1) {
                  backStack.removeLastOrNull()
                }
              },
              onAddSingleProductToOrder = { prod ->
                viewModel.incrementProduct(prod)
                viewModel.showMessage("Agregado \"${prod.nombre}\" al pedido")
              },
            )
          }

          entry<PedidoDetalleRoute> { route ->
            val pedido = pedidos.firstOrNull { it.id == route.pedidoId }
            PedidoDetalleScreen(
              pedido = pedido,
              businessProfileConfigured = businessProfile.isConfigured,
              currentBcvRateBs = pricingSettings.tasaBsPorUsd,
              onBack = { backStack.removeLastOrNull() },
              onUpdateEstado = { estado -> viewModel.updatePedidoEstado(route.pedidoId, estado) },
              onUpdatePago = { estadoPago, montoPagado, fechaVenc ->
                viewModel.updatePedidoPago(route.pedidoId, estadoPago, montoPagado, fechaVenc)
              },
              onAddAbono = { monto, moneda, tasa, metodo, ref, notas, uri ->
                viewModel.addPedidoPago(context, route.pedidoId, monto, moneda, tasa, metodo, ref, notas, uri)
              },
              onDeleteAbono = { pagoId -> viewModel.deletePedidoPago(pagoId) },
              onOpenBusinessProfile = { showBusinessProfileDialog = true },
              onSharePurchaseOrderPdf = { p ->
                viewModel.exportAndSharePurchaseOrderPdf(
                  context = context,
                  pedido = p,
                  currencySymbol = currencySymbolForPedido(p),
                )
              },
              onExportTabular = { p, isXlsx ->
                val fmt = if (isXlsx) OrderTabularExporter.ExportFormat.XLSX else OrderTabularExporter.ExportFormat.CSV
                viewModel.exportOrderTabular(context, p, fmt)
              },
              onSendDiscrepancyClaim = { p ->
                val msg = WhatsAppOrderFormatter.formatDeliveryDiscrepancyClaim(
                  pedido = p,
                  currencySymbol = currencySymbolForPedido(p),
                  businessProfile = businessProfile,
                )
                val launched = WhatsAppSender.sendMessage(context, p.proveedorTelefono, msg)
                if (!launched) {
                  WhatsAppSender.copyToClipboard(context, msg)
                  viewModel.showMessage("Reclamo copiado al portapapeles")
                }
              },
              onOpenRecepcion = { backStack.add(RecepcionPedidoRoute(route.pedidoId)) },
              onOpenWhatsAppPreview = { p -> whatsAppDialogPedido = p to false },
              onCopyOrderText = { p ->
                val text = WhatsAppOrderFormatter.format(p, p.incluirPrecios, currencySymbolForPedido(p), businessProfile)
                WhatsAppSender.copyToClipboard(context, text)
                viewModel.showMessage("Pedido copiado al portapapeles")
              },
              onEditDraft = { p ->
                viewModel.loadPedidoIntoDraft(p, asDuplicate = false)
                selectedTab = TAB_PEDIR
                while (backStack.size > 1) {
                  backStack.removeLastOrNull()
                }
              },
              onDuplicateOrder = { p ->
                viewModel.loadPedidoIntoDraft(p, asDuplicate = true)
                selectedTab = TAB_PEDIR
                while (backStack.size > 1) {
                  backStack.removeLastOrNull()
                }
                viewModel.showMessage("Pedido duplicado en borrador")
              },
              onDelete = {
                viewModel.deletePedido(route.pedidoId) {
                  backStack.removeLastOrNull()
                }
              },
            )
          }

          entry<RecepcionPedidoRoute> { route ->
            val pedido = pedidos.firstOrNull { it.id == route.pedidoId }
            RecepcionPedidoScreen(
              pedido = pedido,
              currencySymbol = pedido?.let { currencySymbolForPedido(it) } ?: "$",
              onAuditInvoiceUri = { uri -> viewModel.auditInvoiceFromUri(uri) },
              onSendDiscrepancyClaim = { draftPedido ->
                val msg = WhatsAppOrderFormatter.formatDeliveryDiscrepancyClaim(
                  pedido = draftPedido,
                  currencySymbol = currencySymbolForPedido(draftPedido),
                  businessProfile = businessProfile,
                )
                val launched = WhatsAppSender.sendMessage(context, draftPedido.proveedorTelefono, msg)
                if (!launched) {
                  WhatsAppSender.copyToClipboard(context, msg)
                  viewModel.showMessage("Reclamo copiado al portapapeles")
                }
              },
              onBack = { backStack.removeLastOrNull() },
              onSaveRecepcion = { itemsRecepcion, notasRecepcion, actualizarCatalogo ->
                viewModel.savePedidoRecepcion(
                  pedidoId = route.pedidoId,
                  itemsRecepcion = itemsRecepcion,
                  notasRecepcion = notasRecepcion,
                  actualizarCatalogoCostos = actualizarCatalogo,
                ) {
                  backStack.removeLastOrNull()
                }
              },
            )
          }
        },
      )
    }
  }

  if (showAiSettingsDialog) {
    AiSettingsDialog(
      currentSettings = aiSettings,
      testingConnection = aiTestRunning,
      testFeedback = aiTestFeedback,
      onTestConnection = { key, model -> viewModel.testGeminiConnection(key, model) },
      onSave = { key, model -> viewModel.saveAiSettings(key, model) },
      onClearKey = { viewModel.clearAiApiKey() },
      onDismiss = { showAiSettingsDialog = false },
    )
  }

  if (showOtaDialog) {
    OtaUpdateDialog(
      otaSettings = otaSettings,
      otaState = otaState,
      onSaveSettings = { slug, auto -> viewModel.saveOtaSettings(slug, auto) },
      onCheckNow = { slug -> viewModel.checkForOtaUpdate(repoSlugOverride = slug, silent = false) },
      onDownloadAndInstall = { viewModel.downloadAndInstallOta() },
      onInstallDownloaded = { viewModel.installDownloadedOta() },
      onDismiss = { showOtaDialog = false },
    )
  }

  if (showBackupDialog) {
    BackupRestoreDialog(
      isRunning = backupRunning,
      statusMessage = backupStatusMessage,
      onExportBackup = { uri -> viewModel.exportFullBackup(uri) },
      onRestoreBackup = { uri -> viewModel.restoreFullBackup(uri) },
      onDismiss = { showBackupDialog = false },
    )
  }

  if (showBusinessProfileDialog) {
    BusinessProfileDialog(
      initial = businessProfile,
      onSave = { nombre, rif, dir, tel ->
        viewModel.saveBusinessProfile(nombre, rif, dir, tel)
        showBusinessProfileDialog = false
      },
      onDismiss = { showBusinessProfileDialog = false },
    )
  }

  pendingSharedPayload?.let { payload ->
    fun launchPayloadForProvider(provId: Long) {
      onConsumeSharedPayload()
      when (payload) {
        is PendingSharedPayload.SingleFile -> viewModel.startCatalogImport(provId, payload.stagedUri)
        is PendingSharedPayload.MultipleImages -> viewModel.startImagesImport(provId, payload.stagedUris)
        is PendingSharedPayload.PlainText -> viewModel.startPlainTextImport(provId, payload.text, payload.subject)
      }
      if (backStack.lastOrNull() != ProveedorDetalleRoute(provId)) {
        backStack.add(ProveedorDetalleRoute(provId))
      }
      backStack.add(ImportarCatalogoRoute(provId))
    }

    SharedProviderPickerDialog(
      payload = payload,
      proveedores = proveedores,
      onSelectProveedor = { provId -> launchPayloadForProvider(provId) },
      onCreateProveedorAndImport = { newProv ->
        viewModel.saveProveedor(newProv) { newId ->
          launchPayloadForProvider(newId)
        }
      },
      onDismiss = {
        SharedInboxStaging.cleanupPayload(payload)
        onConsumeSharedPayload()
      },
    )
  }

  whatsAppDialogPedido?.let { (pedido, isFromDraft) ->
    WhatsAppPreviewDialog(
      pedido = pedido,
      currencySymbol = currencySymbolForPedido(pedido),
      onDismiss = { whatsAppDialogPedido = null },
      onCopy = { msg ->
        WhatsAppSender.copyToClipboard(context, msg)
        viewModel.showMessage("Mensaje copiado al portapapeles")
      },
      onSendWhatsApp = { msg, incluirPrecios ->
        whatsAppDialogPedido = null
        if (isFromDraft) {
          viewModel.setOrderIncludePrices(incluirPrecios)
          viewModel.saveCurrentOrder(PedidoEstado.ENVIADO) { saved ->
            val finalMsg = WhatsAppOrderFormatter.format(
              pedido = saved.copy(incluirPrecios = incluirPrecios),
              currencySymbol = currencySymbolForPedido(saved),
              businessProfile = businessProfile,
            )
            val launched = WhatsAppSender.sendMessage(context, saved.proveedorTelefono, finalMsg)
            if (!launched) {
              WhatsAppSender.copyToClipboard(context, finalMsg)
              viewModel.showMessage("No se encontró app para compartir; el texto se copió al portapapeles")
            }
          }
        } else {
          if (pedido.estado == PedidoEstado.BORRADOR) {
            viewModel.updatePedidoEstado(pedido.id, PedidoEstado.ENVIADO)
          }
          val launched = WhatsAppSender.sendMessage(context, pedido.proveedorTelefono, msg)
          if (!launched) {
            WhatsAppSender.copyToClipboard(context, msg)
            viewModel.showMessage("No se encontró app para compartir; el texto se copió al portapapeles")
          }
        }
      },
    )
  }

  if (showBarcodeScanner) {
    BarcodeScannerDialog(
      onBarcodeDetected = { code ->
        showBarcodeScanner = false
        barcodeResultDialog = viewModel.lookupBarcode(code)
      },
      onDismiss = { showBarcodeScanner = false },
    )
  }

  barcodeResultDialog?.let { match ->
    AlertDialog(
      onDismissRequest = { barcodeResultDialog = null },
      title = { Text("Código ${match.normalizedCode}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          match.posProduct?.let { pos ->
            Text(
              text = "Isaac POS: ${pos.nombre} · Stock: ${PriceParser.formatQuantity(pos.stockActual)}",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
            )
          }
          if (match.localProducts.isEmpty()) {
            Text(
              text = if (match.posProduct != null) "Este producto aún no está en ningún catálogo local."
              else "No se encontró ningún producto con ese código.",
              style = MaterialTheme.typography.bodySmall,
            )
          } else {
            Text("Proveedores (menor costo primero):", style = MaterialTheme.typography.labelMedium)
            match.localProducts.forEach { (prod, prov) ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(prov?.nombre ?: "Proveedor #${prod.proveedorId}", fontWeight = FontWeight.SemiBold)
                    Text(
                      "${prod.nombre} · ${prod.unidad}${prod.precio?.let { " · ${PriceParser.formatCurrency(it)}" } ?: ""}",
                      style = MaterialTheme.typography.bodySmall,
                    )
                  }
                  TextButton(
                    onClick = {
                      barcodeResultDialog = null
                      viewModel.incrementProduct(prod)
                      selectedTab = TAB_PEDIR
                      while (backStack.size > 1) backStack.removeLastOrNull()
                      viewModel.showMessage("Agregado \"${prod.nombre}\" al pedido")
                    },
                  ) { Text("+ Pedir") }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(onClick = { barcodeResultDialog = null }) { Text("Cerrar") }
      },
    )
  }

  if (showVoiceOrderDialog) {
    val activeProvId = orderDraft.proveedorId ?: proveedores.firstOrNull()?.proveedor?.id
    val provProds = remember(productos, activeProvId) {
      if (activeProvId != null) productos.filter { it.proveedorId == activeProvId } else productos
    }
    VoiceOrderDialog(
      catalogProducts = provProds,
      onApplyEntries = { entries ->
        showVoiceOrderDialog = false
        viewModel.applyVoiceEntries(entries)
      },
      onDismiss = { showVoiceOrderDialog = false },
    )
  }
}
