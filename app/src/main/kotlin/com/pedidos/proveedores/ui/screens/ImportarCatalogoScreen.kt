package com.pedidos.proveedores.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.domain.images.ProductImageCandidate
import com.pedidos.proveedores.domain.images.ProductImageSearcher
import com.pedidos.proveedores.domain.model.CatalogoFormato
import com.pedidos.proveedores.domain.model.ModoImportacionCatalogo
import com.pedidos.proveedores.domain.model.ModoIvaCatalogo
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.ProductoImportado
import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.ui.BatchImageSearchState
import com.pedidos.proveedores.ui.CatalogImportUiState
import com.pedidos.proveedores.ui.components.ProductImageSearchDialog
import com.pedidos.proveedores.ui.components.ProductThumbnail
import com.pedidos.proveedores.ui.components.ProductoFormDialog
import com.pedidos.proveedores.ui.components.ProveedorLogoAvatar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportarCatalogoScreen(
  state: CatalogImportUiState,
  aiConfigured: Boolean,
  globalRateBs: Double = 0.0,
  batchImageSearch: BatchImageSearchState = BatchImageSearchState(),
  onToggleItem: (Int) -> Unit,
  onSelectAll: (Boolean) -> Unit,
  onUpdateItem: (ProductoImportado) -> Unit,
  onSetImportMode: (ModoImportacionCatalogo) -> Unit,
  onSetPricingConfig: (MonedaCatalogo, Double?, ModoIvaCatalogo, Double) -> Unit = { _, _, _, _ -> },
  onOpenPdfPreview: (rutaLocal: String, titulo: String) -> Unit,
  onOpenImagesPreview: (rutas: List<String>, titulo: String) -> Unit,
  onOpenTextPreview: (rutaLocal: String, titulo: String) -> Unit = { _, _ -> },
  onExtractWithAi: () -> Unit,
  onOpenAiSettings: () -> Unit,
  onSearchProductImages: suspend (query: String, barcode: String, exactQuery: Boolean) -> List<ProductImageCandidate> = { _, _, _ -> emptyList() },
  onLoadImagePreview: suspend (url: String) -> Bitmap? = { null },
  onSelectCandidateForItem: suspend (tempId: Int, candidate: ProductImageCandidate) -> Result<Unit> = { _, _ -> Result.failure(UnsupportedOperationException()) },
  onPickGalleryPhotoForItem: (tempId: Int, uri: Uri) -> Unit = { _, _ -> },
  onClearImageForItem: (tempId: Int) -> Unit = {},
  onAutoFetchMissingImages: () -> Unit = {},
  onCancelBatchImageSearch: () -> Unit = {},
  onSetApplyLogo: (Boolean) -> Unit = {},
  onPickCustomLogo: (Uri) -> Unit = {},
  onClearDetectedLogo: () -> Unit = {},
  onConfirmImport: () -> Unit,
  onCancel: () -> Unit,
) {
  var editingItem by remember { mutableStateOf<ProductoImportado?>(null) }
  var searchingImageItem by remember { mutableStateOf<ProductoImportado?>(null) }
  var onlyWithoutCost by remember { mutableStateOf(false) }

  val customLogoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri ->
    if (uri != null) onPickCustomLogo(uri)
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
        title = { Text("Importar catálogo", fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onCancel) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Cancelar")
          }
        },
      )
    },
    bottomBar = {
      if (state is CatalogImportUiState.Ready) {
        val selectedCount = state.resultado.productos.count { it.seleccionado }
        val isConsultable = state.resultado.formato == CatalogoFormato.PDF ||
          state.resultado.formato == CatalogoFormato.IMAGEN ||
          state.resultado.formato == CatalogoFormato.TEXTO
        val canSave = selectedCount > 0 || isConsultable
        Surface(
          tonalElevation = 3.dp,
          shadowElevation = 6.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onCancel,
              enabled = !state.guardando,
              modifier = Modifier.weight(0.36f),
            ) {
              Text("Cancelar")
            }
            Button(
              onClick = onConfirmImport,
              enabled = canSave && !state.guardando,
              modifier = Modifier.weight(0.64f),
            ) {
              if (state.guardando) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              } else {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                  when {
                    selectedCount > 0 && state.modoImportacion == ModoImportacionCatalogo.ACTUALIZAR_Y_AGREGAR ->
                      "Guardar / Actualizar ($selectedCount)"
                    selectedCount > 0 -> "Reemplazar ($selectedCount)"
                    state.resultado.formato == CatalogoFormato.IMAGEN -> "Guardar foto"
                    state.resultado.formato == CatalogoFormato.TEXTO -> "Guardar texto"
                    else -> "Guardar PDF"
                  }
                )
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    when (state) {
      CatalogImportUiState.Idle, is CatalogImportUiState.Loading -> {
        val loading = state as? CatalogImportUiState.Loading
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CircularProgressIndicator()
            Text(
              loading?.statusText ?: "Analizando catálogo...",
              style = MaterialTheme.typography.titleMedium,
            )
            if (loading != null && loading.totalPages > 0) {
              LinearProgressIndicator(
                progress = { (loading.currentPage.toFloat() / loading.totalPages).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(0.75f),
              )
            }
            Text(
              "Extrayendo presentaciones, bultos, códigos y miniaturas",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      is CatalogImportUiState.Error -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
              Icons.Rounded.WarningAmber,
              contentDescription = null,
              modifier = Modifier.size(48.dp),
              tint = MaterialTheme.colorScheme.error,
            )
            Text("No se pudo leer el archivo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(state.mensaje, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onCancel) { Text("Volver") }
          }
        }
      }

      is CatalogImportUiState.Ready -> {
        val resultado = state.resultado
        val allSelected = resultado.productos.isNotEmpty() && resultado.productos.all { it.seleccionado }
        val supportsAi = resultado.formato == CatalogoFormato.PDF ||
          resultado.formato == CatalogoFormato.IMAGEN ||
          resultado.formato == CatalogoFormato.TEXTO

        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(horizontal = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp),
        ) {
          item {
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = resultado.nombreArchivo,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${resultado.formato.etiqueta} · ${resultado.metodoExtraccion} · ${resultado.productos.size} prod.",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!resultado.logoCandidatoRuta.isNullOrBlank()) {
                  Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      ProveedorLogoAvatar(
                        nombre = resultado.nombreArchivo,
                        logoRuta = resultado.logoCandidatoRuta,
                        size = 48.dp,
                        cornerRadius = 10.dp,
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "Logo detectado en el catálogo",
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = FontWeight.Bold,
                        )
                        Text(
                          text = if (state.aplicarLogoProveedor) "Se asignará al proveedor al guardar"
                          else "No se aplicará al proveedor",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                          TextButton(
                            onClick = { customLogoPicker.launch("image/*") },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                          ) {
                            Text("Cambiar", style = MaterialTheme.typography.labelSmall)
                          }
                          TextButton(
                            onClick = onClearDetectedLogo,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                          ) {
                            Text("Quitar", style = MaterialTheme.typography.labelSmall)
                          }
                        }
                      }
                      Checkbox(
                        checked = state.aplicarLogoProveedor,
                        onCheckedChange = onSetApplyLogo,
                      )
                    }
                  }
                }

                if (supportsAi) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                      onClick = {
                        when (resultado.formato) {
                          CatalogoFormato.PDF -> onOpenPdfPreview(resultado.rutaLocal, resultado.nombreArchivo)
                          CatalogoFormato.IMAGEN -> {
                            val paths = resultado.rutasImagenesFuente.ifEmpty { listOf(resultado.rutaLocal) }
                            onOpenImagesPreview(paths, resultado.nombreArchivo)
                          }
                          CatalogoFormato.TEXTO -> onOpenTextPreview(resultado.rutaLocal, resultado.nombreArchivo)
                          CatalogoFormato.XLSX, CatalogoFormato.CSV -> Unit
                        }
                      },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(
                        when (resultado.formato) {
                          CatalogoFormato.PDF -> Icons.Rounded.PictureAsPdf
                          CatalogoFormato.TEXTO -> Icons.AutoMirrored.Rounded.Chat
                          else -> Icons.Rounded.Image
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(Modifier.width(5.dp))
                      Text(
                        when (resultado.formato) {
                          CatalogoFormato.PDF -> "Ver PDF"
                          CatalogoFormato.TEXTO -> "Ver texto"
                          else -> "Ver foto(s)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                      )
                    }
                    FilledTonalButton(
                      onClick = {
                        if (aiConfigured) onExtractWithAi() else onOpenAiSettings()
                      },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(5.dp))
                      Text(
                        when {
                          !aiConfigured -> "Activar IA"
                          resultado.formato == CatalogoFormato.TEXTO -> "Mejorar con IA"
                          else -> "Leer con IA"
                        },
                        style = MaterialTheme.typography.labelMedium,
                      )
                    }
                  }
                }

                if (resultado.productos.isNotEmpty()) {
                  HorizontalDivider()
                  Text(
                    text = "Cómo guardar esta lista",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    FilterChip(
                      selected = state.modoImportacion == ModoImportacionCatalogo.ACTUALIZAR_Y_AGREGAR,
                      onClick = { onSetImportMode(ModoImportacionCatalogo.ACTUALIZAR_Y_AGREGAR) },
                      label = { Text("Actualizar precios y nuevos") },
                    )
                    FilterChip(
                      selected = state.modoImportacion == ModoImportacionCatalogo.REEMPLAZAR_TODO,
                      onClick = { onSetImportMode(ModoImportacionCatalogo.REEMPLAZAR_TODO) },
                      label = { Text("Reemplazar todo") },
                    )
                  }
                  Text(
                    text = state.modoImportacion.descripcion,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )

                  HorizontalDivider()

                  // Moneda e IVA del catálogo
                  var tasaFijaText by remember(state.resultado.rutaLocal, state.moneda) {
                    mutableStateOf(state.tasaFijaBs?.let { "%.2f".format(Locale.US, it) }.orEmpty())
                  }
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    MonedaCatalogo.entries.forEach { monedaOpt ->
                      FilterChip(
                        selected = state.moneda == monedaOpt,
                        onClick = {
                          onSetPricingConfig(
                            monedaOpt,
                            if (monedaOpt == MonedaCatalogo.VES) PriceParser.parse(tasaFijaText)?.takeIf { it > 0.0 } else null,
                            state.modoIva,
                            state.porcentajeIva,
                          )
                        },
                        label = { Text(monedaOpt.etiqueta) },
                      )
                    }
                    ModoIvaCatalogo.entries.forEach { modo ->
                      FilterChip(
                        selected = state.modoIva == modo,
                        onClick = {
                          onSetPricingConfig(
                            state.moneda,
                            state.tasaFijaBs,
                            modo,
                            state.porcentajeIva,
                          )
                        },
                        label = { Text(modo.etiquetaCorta) },
                      )
                    }
                  }
                  if (state.moneda == MonedaCatalogo.VES) {
                    OutlinedTextField(
                      value = tasaFijaText,
                      onValueChange = { txt ->
                        tasaFijaText = txt
                        onSetPricingConfig(
                          MonedaCatalogo.VES,
                          PriceParser.parse(txt)?.takeIf { it > 0.0 },
                          state.modoIva,
                          state.porcentajeIva,
                        )
                      },
                      label = { Text("Tasa fija Bs/USD (opcional)") },
                      placeholder = {
                        Text(
                          if (globalRateBs > 0.0) "Vacío = tasa actual (${"%.2f".format(Locale.US, globalRateBs)})"
                          else "Vacío = usar tasa BCV global"
                        )
                      },
                      singleLine = true,
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                }
              }
            }
          }

          if (resultado.advertencia != null) {
            item {
              Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  Icon(
                    Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  )
                  Spacer(Modifier.width(10.dp))
                  Text(
                    text = resultado.advertencia,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                  )
                }
              }
            }
          }

          if (resultado.productos.isNotEmpty()) {
            val missingPhotoCount = resultado.productos.count {
              it.seleccionado && ProductImageSearcher.needsIndividualPhoto(it.imagenRuta)
            }
            val withCostCount = resultado.productos.count { it.precio != null }
            val withoutCostCount = resultado.productos.size - withCostCount
            val displayedProducts = if (onlyWithoutCost && withoutCostCount > 0) {
              resultado.productos.filter { it.precio == null }
            } else {
              resultado.productos
            }
            val isBatchHere = batchImageSearch.isRunning && batchImageSearch.forImportPreview

            item {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      "Revisa productos, costos y fotos",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = "$withCostCount con costo · $withoutCostCount sin costo",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (withoutCostCount > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                      fontWeight = FontWeight.Medium,
                    )
                  }
                  TextButton(onClick = { onSelectAll(!allSelected) }) {
                    Text(if (allSelected) "Desmarcar todos" else "Marcar todos")
                  }
                }
                if (withoutCostCount > 0) {
                  FilterChip(
                    selected = onlyWithoutCost,
                    onClick = { onlyWithoutCost = !onlyWithoutCost },
                    label = { Text("Ver solo sin costo ($withoutCostCount)") },
                  )
                }

                if (isBatchHere) {
                  Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                      verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                      ) {
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = "Buscando fotos (${batchImageSearch.processed}/${batchImageSearch.total}) · ${batchImageSearch.found} encontradas",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                          )
                          Text(
                            text = batchImageSearch.currentProductName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        TextButton(onClick = onCancelBatchImageSearch) {
                          Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                          Spacer(Modifier.width(4.dp))
                          Text("Detener")
                        }
                      }
                      LinearProgressIndicator(
                        progress = {
                          if (batchImageSearch.total > 0) {
                            (batchImageSearch.processed.toFloat() / batchImageSearch.total).coerceIn(0f, 1f)
                          } else 0f
                        },
                        modifier = Modifier.fillMaxWidth(),
                      )
                    }
                  }
                } else if (missingPhotoCount > 0) {
                  FilledTonalButton(
                    onClick = onAutoFetchMissingImages,
                    enabled = !state.guardando,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                      text = "Buscar fotos por nombre automáticamente ($missingPhotoCount sin foto)",
                      style = MaterialTheme.typography.labelLarge,
                    )
                  }
                }
              }
            }

            items(displayedProducts, key = { it.tempId }) { item ->
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Checkbox(
                    checked = item.seleccionado,
                    onCheckedChange = { onToggleItem(item.tempId) },
                  )
                  // Slot interactivo de imagen: toca para buscar/cambiar foto por nombre
                  Box(
                    modifier = Modifier
                      .size(48.dp)
                      .clickable(enabled = !state.guardando) { searchingImageItem = item },
                    contentAlignment = Alignment.Center,
                  ) {
                    if (!item.imagenRuta.isNullOrBlank()) {
                      ProductThumbnail(
                        imagePath = item.imagenRuta,
                        contentDescription = item.nombre,
                        size = 46.dp,
                      )
                      Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        modifier = Modifier
                          .align(Alignment.BottomEnd)
                          .size(18.dp),
                      ) {
                        Box(contentAlignment = Alignment.Center) {
                          Icon(
                            Icons.Rounded.ImageSearch,
                            contentDescription = "Cambiar foto",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(11.dp),
                          )
                        }
                      }
                    } else {
                      Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.size(46.dp),
                      ) {
                        Column(
                          horizontalAlignment = Alignment.CenterHorizontally,
                          verticalArrangement = Arrangement.Center,
                        ) {
                          Icon(
                            Icons.Rounded.ImageSearch,
                            contentDescription = "Buscar foto por nombre",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                          )
                          Text(
                            text = "Foto",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                          )
                        }
                      }
                    }
                  }
                  Spacer(Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.nombre,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Medium,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildList {
                      if (item.categoria.isNotBlank()) add(item.categoria)
                      add(item.unidad)
                      item.paginaPdf?.let {
                        add(if (resultado.formato == CatalogoFormato.IMAGEN) "Foto $it" else "Pág. $it")
                      }
                    }.joinToString(" · ")
                    Text(
                      text = meta,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (item.codigo.isNotBlank()) {
                      Text(
                        text = "Cód: ${item.codigo}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    if (item.precio != null) {
                      Text(
                        text = "Costo: ${PriceParser.formatCurrency(item.precio, state.moneda.simbolo)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                      )
                    } else {
                      Text(
                        text = "Sin costo · Toca para asignar",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.clickable { editingItem = item },
                      )
                    }
                  }
                  IconButton(onClick = { editingItem = item }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar fila")
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  editingItem?.let { item ->
    ProductoFormDialog(
      title = "Ajustar producto",
      initialCodigo = item.codigo,
      initialNombre = item.nombre,
      initialUnidad = item.unidad,
      initialPrecio = item.precio,
      initialCategoria = item.categoria,
      initialImagePath = item.imagenRuta,
      allowPhotoPicker = true,
      onSearchWebImage = { currentName, currentCode ->
        val updated = item.copy(nombre = currentName.ifBlank { item.nombre }, codigo = currentCode)
        editingItem = null
        searchingImageItem = updated
      },
      onDismiss = { editingItem = null },
      onSave = { codigo, nombre, unidad, precio, categoria, photoUri ->
        editingItem = null
        onUpdateItem(
          item.copy(
            codigo = codigo,
            nombre = nombre,
            unidad = unidad,
            precio = precio,
            categoria = categoria,
          )
        )
        if (photoUri != null) {
          onPickGalleryPhotoForItem(item.tempId, photoUri)
        }
      },
    )
  }

  searchingImageItem?.let { item ->
    ProductImageSearchDialog(
      productName = item.nombre,
      barcode = item.codigo,
      currentImagePath = item.imagenRuta,
      onSearch = onSearchProductImages,
      onLoadPreview = onLoadImagePreview,
      onSelectCandidate = { candidate -> onSelectCandidateForItem(item.tempId, candidate) },
      onPickLocalGalleryUri = { uri -> onPickGalleryPhotoForItem(item.tempId, uri) },
      onClearImage = { onClearImageForItem(item.tempId) },
      onDismiss = { searchingImageItem = null },
    )
  }
}
