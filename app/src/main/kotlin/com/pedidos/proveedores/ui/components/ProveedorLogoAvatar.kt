package com.pedidos.proveedores.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pedidos.proveedores.ui.theme.providerAvatarColor
import com.pedidos.proveedores.ui.theme.providerInitials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private object ProviderLogoBitmapCache {
  // Caché acotado por memoria real (máx. 6 MB en KB) con subsampling inSampleSize
  private const val MAX_CACHE_KB = 6 * 1024
  private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.allocationByteCount / 1024).coerceAtLeast(1)
  }

  fun get(path: String): Bitmap? = cache.get(path)?.takeIf { !it.isRecycled }

  fun put(path: String, bitmap: Bitmap) {
    cache.put(path, bitmap)
  }

  fun decodeLogo(path: String, maxDimPx: Int = 256): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while ((bounds.outWidth / sample) > maxDimPx * 2 || (bounds.outHeight / sample) > maxDimPx * 2) {
      sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(path, opts)
  }
}

@Composable
fun ProveedorLogoAvatar(
  nombre: String,
  logoRuta: String?,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
  cornerRadius: Dp = 10.dp,
) {
  val cleanPath = logoRuta?.trim()?.takeIf { it.isNotBlank() }
  var loadedBitmap by remember(cleanPath) {
    mutableStateOf(cleanPath?.let { ProviderLogoBitmapCache.get(it) })
  }

  LaunchedEffect(cleanPath) {
    if (cleanPath == null) {
      loadedBitmap = null
      return@LaunchedEffect
    }
    val cached = ProviderLogoBitmapCache.get(cleanPath)
    if (cached != null) {
      loadedBitmap = cached
      return@LaunchedEffect
    }
    val decoded = withContext(Dispatchers.IO) {
      val f = File(cleanPath)
      if (!f.exists() || f.length() <= 0L) return@withContext null
      runCatching { ProviderLogoBitmapCache.decodeLogo(cleanPath) }.getOrNull()
    }
    if (decoded != null) {
      ProviderLogoBitmapCache.put(cleanPath, decoded)
    }
    loadedBitmap = decoded
  }

  val shape = RoundedCornerShape(cornerRadius)
  val bmp = loadedBitmap

  if (bmp != null && !bmp.isRecycled) {
    Surface(
      color = Color.White,
      shape = shape,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = modifier.size(size),
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .clip(shape)
          .background(Color.White)
          .padding(3.dp),
        contentAlignment = Alignment.Center,
      ) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = "Logo de $nombre",
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  } else {
    val avatarColor = remember(nombre) { providerAvatarColor(nombre) }
    val initials = remember(nombre) { providerInitials(nombre) }
    Surface(
      color = avatarColor.copy(alpha = 0.14f),
      shape = shape,
      border = BorderStroke(1.dp, avatarColor.copy(alpha = 0.28f)),
      modifier = modifier.size(size),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = initials,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = avatarColor,
        )
      }
    }
  }
}
