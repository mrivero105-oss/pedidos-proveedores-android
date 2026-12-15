package com.pedidos.proveedores.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private object ThumbBitmapCache {
  // Caché acotado por memoria real (máx. 12 MB en KB) en lugar de cantidad fija de bitmaps
  private const val MAX_CACHE_KB = 12 * 1024
  private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.allocationByteCount / 1024).coerceAtLeast(1)
  }
  fun get(path: String): Bitmap? = cache.get(path)?.takeIf { !it.isRecycled }
  fun put(path: String, bmp: Bitmap) {
    cache.put(path, bmp)
  }

  fun decodeThumb(file: File, maxDimPx: Int = 256): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while ((bounds.outWidth / sample) > maxDimPx * 2 || (bounds.outHeight / sample) > maxDimPx * 2) {
      sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
      inSampleSize = sample
      inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeFile(file.absolutePath, opts)
  }
}

@Composable
fun ProductThumbnail(
  imagePath: String?,
  contentDescription: String,
  size: Dp = 52.dp,
  modifier: Modifier = Modifier,
) {
  var bitmap by remember(imagePath) {
    mutableStateOf(imagePath?.let { ThumbBitmapCache.get(it) })
  }

  LaunchedEffect(imagePath) {
    if (imagePath.isNullOrBlank()) {
      bitmap = null
      return@LaunchedEffect
    }
    val cached = ThumbBitmapCache.get(imagePath)
    if (cached != null) {
      bitmap = cached
      return@LaunchedEffect
    }
    val loaded = withContext(Dispatchers.IO) {
      runCatching {
        val file = File(imagePath)
        if (!file.exists()) return@runCatching null
        ThumbBitmapCache.decodeThumb(file)
      }.getOrNull()
    }
    if (loaded != null) {
      ThumbBitmapCache.put(imagePath, loaded)
      bitmap = loaded
    }
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(10.dp),
    modifier = modifier.size(size),
  ) {
    val bmp = bitmap
    if (bmp != null) {
      Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .clip(RoundedCornerShape(10.dp)),
      )
    } else {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.Rounded.Inventory2,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(size * 0.45f),
        )
      }
    }
  }
}
