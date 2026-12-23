package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Immutable
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options
import coil.size.pxOrElse

@Immutable
data class Base64ImagePayload(
  val cacheKey: String,
  val dataUri: String,
) {
  override fun equals(other: Any?): Boolean =
    this === other || (other is Base64ImagePayload && cacheKey == other.cacheKey)

  override fun hashCode(): Int = cacheKey.hashCode()
}

internal object Base64ImageByteCache {
  private val lru = LruCache<String, ByteArray>(48)

  fun getOrDecode(cacheKey: String, dataUri: String): ByteArray? {
    synchronized(lru) {
      lru.get(cacheKey)?.let { return it }
    }
    val commaIdx = dataUri.indexOf(',')
    if (commaIdx < 0) return null
    val bytes = runCatching { Base64.decode(dataUri.substring(commaIdx + 1), Base64.DEFAULT) }.getOrNull() ?: return null
    synchronized(lru) {
      lru.put(cacheKey, bytes)
    }
    return bytes
  }
}

private class Base64ImageFetcher(
  private val data: Base64ImagePayload,
  private val options: Options,
) : Fetcher {
  override suspend fun fetch(): FetchResult? {
    val bytes = Base64ImageByteCache.getOrDecode(data.cacheKey, data.dataUri) ?: return null
    if (bytes.isEmpty()) return null

    val reqWidth = options.size.width.pxOrElse { 480 }.coerceIn(48, 1280)
    val reqHeight = options.size.height.pxOrElse { 480 }.coerceIn(48, 1280)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

    var sampleSize = 1
    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
      val halfW = bounds.outWidth / 2
      val halfH = bounds.outHeight / 2
      while (halfW / sampleSize >= reqWidth && halfH / sampleSize >= reqHeight) {
        sampleSize *= 2
      }
    }

    val isPngOrWebp =
      data.dataUri.startsWith("data:image/png", ignoreCase = true) ||
        data.dataUri.startsWith("data:image/webp", ignoreCase = true)

    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = if (isPngOrWebp) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
      }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null

    return DrawableResult(
      drawable = BitmapDrawable(options.context.resources, bitmap),
      isSampled = sampleSize > 1,
      dataSource = DataSource.MEMORY,
    )
  }
}

private class Base64ImageFetcherFactory : Fetcher.Factory<Base64ImagePayload> {
  override fun create(data: Base64ImagePayload, options: Options, imageLoader: ImageLoader): Fetcher =
    Base64ImageFetcher(data, options)
}

class AjabBazaarApplication : Application(), ImageLoaderFactory {
  override fun newImageLoader(): ImageLoader =
    ImageLoader.Builder(this)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(0.28)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(cacheDir.resolve("coil_img_cache"))
          .maxSizeBytes(64L * 1024 * 1024)
          .build()
      }
      .components {
        add(Base64ImageFetcherFactory())
      }
      .allowRgb565(true)
      .allowHardware(true)
      .crossfade(false)
      .build()
}
