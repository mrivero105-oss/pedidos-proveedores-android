package com.pedidos.proveedores.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.domain.images.ProductImageCandidate
import com.pedidos.proveedores.domain.images.ProductImageSearcher
import kotlinx.coroutines.launch

/**
 * Diálogo visual para buscar y elegir la foto de un producto por su nombre (o código de barras),
 * con cuadrícula de resultados reales en vivo y opción rápida de galería local o quitar foto.
 */
@Composable
fun ProductImageSearchDialog(
  productName: String,
  barcode: String = "",
  currentImagePath: String? = null,
  onSearch: suspend (query: String, barcode: String, exactQuery: Boolean) -> List<ProductImageCandidate>,
  onLoadPreview: suspend (url: String) -> Bitmap?,
  onSelectCandidate: suspend (ProductImageCandidate) -> Result<Unit>,
  onPickLocalGalleryUri: ((Uri) -> Unit)? = null,
  onClearImage: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val initialQuery = remember(productName) {
    ProductImageSearcher.cleanProductQuery(productName).ifBlank { productName.trim() }
  }
  var queryText by remember(productName) { mutableStateOf(initialQuery) }
  var searchNonce by remember { mutableIntStateOf(0) }
  var isManualQuery by remember { mutableStateOf(false) }

  var isSearching by remember { mutableStateOf(true) }
  var candidates by remember { mutableStateOf<List<ProductImageCandidate>>(emptyList()) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  var savingUrl by remember { mutableStateOf<String?>(null) }

  val scope = rememberCoroutineScope()

  val galleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri ->
    if (uri != null && onPickLocalGalleryUri != null) {
      onPickLocalGalleryUri(uri)
      onDismiss()
    }
  }

  LaunchedEffect(searchNonce) {
    isSearching = true
    errorMsg = null
    val q = queryText.trim()
    val res = runCatching {
      onSearch(q, if (isManualQuery) "" else barcode, isManualQuery)
    }
    res.onSuccess { list ->
      candidates = list
      if (list.isEmpty()) {
        errorMsg = "No se encontraron fotos para \"$q\". Prueba acortando el nombre o quitando detalles."
      }
    }.onFailure { err ->
      candidates = emptyList()
      errorMsg = "Error al buscar imágenes: ${err.localizedMessage ?: "revisa tu conexión a internet"}"
    }
    isSearching = false
  }

  fun triggerManualSearch() {
    if (queryText.isBlank() || savingUrl != null) return
    isManualQuery = true
    searchNonce++
  }

  AlertDialog(
    onDismissRequest = { if (savingUrl == null) onDismiss() },
    title = {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            Icons.Rounded.ImageSearch,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text = "Buscar foto del producto",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        Text(
          text = productName,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        // Campo editable para refinar búsqueda por nombre
        OutlinedTextField(
          value = queryText,
          onValueChange = { queryText = it },
          label = { Text("Buscar por nombre") },
          singleLine = true,
          enabled = savingUrl == null,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { triggerManualSearch() }),
          trailingIcon = {
            IconButton(
              onClick = { triggerManualSearch() },
              enabled = !isSearching && savingUrl == null && queryText.isNotBlank(),
            ) {
              Icon(Icons.Rounded.Search, contentDescription = "Buscar")
            }
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        // Acciones complementarias: galería del teléfono o quitar imagen actual
        if (onPickLocalGalleryUri != null || (!currentImagePath.isNullOrBlank() && onClearImage != null)) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            if (onPickLocalGalleryUri != null) {
              OutlinedButton(
                onClick = { galleryLauncher.launch("image/*") },
                enabled = savingUrl == null,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Galería", style = MaterialTheme.typography.labelMedium)
              }
            }
            if (!currentImagePath.isNullOrBlank() && onClearImage != null) {
              OutlinedButton(
                onClick = {
                  onClearImage()
                  onDismiss()
                },
                enabled = savingUrl == null,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Quitar", style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }

        // Resultados en cuadrícula 3 columnas
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp, max = 340.dp),
          contentAlignment = Alignment.Center,
        ) {
          when {
            isSearching -> {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                Text(
                  text = "Buscando imágenes para \"${queryText.trim()}\"...",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            candidates.isEmpty() -> {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(12.dp),
              ) {
                Text(
                  text = errorMsg ?: "Sin resultados.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                  onClick = { searchNonce++ },
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Reintentar")
                }
              }
            }

            else -> {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = "Toca una imagen para agregarla al producto (${candidates.size})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (errorMsg != null) {
                  Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                  )
                }
                LazyVerticalGrid(
                  columns = GridCells.Fixed(3),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp),
                ) {
                  items(candidates, key = { it.fullImageUrl.ifBlank { it.thumbnailUrl } }) { candidate ->
                    CandidateImageTile(
                      candidate = candidate,
                      isSaving = savingUrl == candidate.fullImageUrl,
                      enabled = savingUrl == null,
                      onLoadPreview = onLoadPreview,
                      onClick = {
                        savingUrl = candidate.fullImageUrl
                        errorMsg = null
                        scope.launch {
                          val res = onSelectCandidate(candidate)
                          res.onSuccess {
                            savingUrl = null
                            onDismiss()
                          }.onFailure { err ->
                            savingUrl = null
                            errorMsg = err.localizedMessage ?: "No se pudo guardar esa foto; prueba con otra."
                          }
                        }
                      },
                    )
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        enabled = savingUrl == null,
      ) {
        Text("Cerrar")
      }
    },
  )
}

@Composable
private fun CandidateImageTile(
  candidate: ProductImageCandidate,
  isSaving: Boolean,
  enabled: Boolean,
  onLoadPreview: suspend (url: String) -> Bitmap?,
  onClick: () -> Unit,
) {
  var bitmap by remember(candidate.thumbnailUrl) { mutableStateOf<Bitmap?>(null) }
  var failed by remember(candidate.thumbnailUrl) { mutableStateOf(false) }

  LaunchedEffect(candidate.thumbnailUrl) {
    failed = false
    val loaded = onLoadPreview(candidate.thumbnailUrl)
      ?: if (candidate.fullImageUrl != candidate.thumbnailUrl) onLoadPreview(candidate.fullImageUrl) else null
    if (loaded != null) {
      bitmap = loaded
    } else {
      failed = true
    }
  }

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(
      width = if (isSaving) 2.dp else 1.dp,
      color = if (isSaving) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(enabled = enabled && !failed, onClick = onClick),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(1f)
          .background(Color.White),
        contentAlignment = Alignment.Center,
      ) {
        val bmp = bitmap
        when {
          bmp != null -> {
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = candidate.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)),
            )
          }
          failed -> {
            Icon(
              Icons.Rounded.BrokenImage,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(22.dp),
            )
          }
          else -> {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          }
        }

        // Badge pequeño de fuente (EAN / Web / OFF)
        Surface(
          color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f),
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(4.dp),
        ) {
          Text(
            text = candidate.source,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
          )
        }

        if (isSaving) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(
              color = Color.White,
              modifier = Modifier.size(22.dp),
              strokeWidth = 2.5.dp,
            )
          }
        }
      }
      Text(
        text = candidate.title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
      )
    }
  }
}
