package com.example.editor.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.example.editor.model.BackgroundMode
import com.example.editor.model.CustomStickerItem
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CustomStickerStore {

  private const val STICKER_DIR = "custom_stickers"
  private const val MAX_STICKER_EDGE = 512

  private val bitmapCache =
    object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
      override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

  suspend fun listSavedStickers(context: Context): List<CustomStickerItem> =
    withContext(Dispatchers.IO) {
      val dir = File(context.filesDir, STICKER_DIR)
      if (!dir.exists()) return@withContext emptyList()
      dir.listFiles { file ->
        file.isFile && file.name.endsWith(".png", ignoreCase = true)
      }
        ?.sortedByDescending { it.lastModified() }
        ?.map { file ->
          CustomStickerItem(
            id = file.nameWithoutExtension,
            filePath = file.absolutePath,
            isCutout = file.name.contains("_cut", ignoreCase = true),
          )
        }
        ?: emptyList()
    }

  suspend fun loadBitmapMap(items: List<CustomStickerItem>): Map<String, Bitmap> =
    withContext(Dispatchers.IO) {
      val result = LinkedHashMap<String, Bitmap>(items.size)
      for (item in items) {
        val bmp = getOrDecodeBitmap(item.filePath)
        if (bmp != null) {
          result[item.filePath] = bmp
        }
      }
      result
    }

  suspend fun getOrDecodeBitmap(filePath: String): Bitmap? =
    withContext(Dispatchers.IO) {
      bitmapCache.get(filePath)?.takeIf { !it.isRecycled }?.let { return@withContext it }
      val file = File(filePath)
      if (!file.exists()) return@withContext null
      val decoded =
        BitmapFactory.decodeFile(
          filePath,
          BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
        ) ?: return@withContext null
      bitmapCache.put(filePath, decoded)
      decoded
    }

  suspend fun importStickerFromUri(
    context: Context,
    uri: Uri,
    autoRemoveBackground: Boolean,
  ): CustomStickerItem? =
    withContext(Dispatchers.IO) {
      val decoded = ImageProcessor.decodeUriBitmap(context, uri, MAX_STICKER_EDGE)
        ?: return@withContext null

      val finalBitmap =
        if (autoRemoveBackground) {
          val mask = BackgroundRemover.segmentSubject(decoded)
          val cutout =
            BackgroundRemover.compositeWithMask(
              source = decoded,
              mask = mask,
              mode = BackgroundMode.TRANSPARENT,
              sensitivity = 0.54f,
              feather = 0.32f,
            )
          if (cutout != decoded) decoded.recycle()
          trimTransparentPadding(cutout)
        } else {
          decoded
        }

      val dir = File(context.filesDir, STICKER_DIR).apply { mkdirs() }
      val suffix = if (autoRemoveBackground) "_cut" else ""
      val target = File(dir, "stk_${System.currentTimeMillis()}$suffix.png")
      FileOutputStream(target).use { out ->
        finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      }
      bitmapCache.put(target.absolutePath, finalBitmap)
      CustomStickerItem(
        id = target.nameWithoutExtension,
        filePath = target.absolutePath,
        isCutout = autoRemoveBackground,
      )
    }

  suspend fun deleteSticker(item: CustomStickerItem): Boolean =
    withContext(Dispatchers.IO) {
      bitmapCache.remove(item.filePath)
      val file = File(item.filePath)
      !file.exists() || file.delete()
    }

  private fun trimTransparentPadding(source: Bitmap): Bitmap {
    val w = source.width
    val h = source.height
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)

    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1

    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        val alpha = (pixels[row + x] ushr 24) and 0xFF
        if (alpha > 14) {
          if (x < minX) minX = x
          if (x > maxX) maxX = x
          if (y < minY) minY = y
          if (y > maxY) maxY = y
        }
      }
    }

    if (maxX < minX || maxY < minY) return source
    val pad = (max(w, h) * 0.03f).roundToInt().coerceAtLeast(4)
    val left = (minX - pad).coerceAtLeast(0)
    val top = (minY - pad).coerceAtLeast(0)
    val right = (maxX + pad).coerceAtMost(w - 1)
    val bottom = (maxY + pad).coerceAtMost(h - 1)
    val cropW = (right - left + 1).coerceAtLeast(1)
    val cropH = (bottom - top + 1).coerceAtLeast(1)
    if (cropW >= w - 4 && cropH >= h - 4) return source

    val trimmed = Bitmap.createBitmap(source, left, top, cropW, cropH)
    if (trimmed != source) source.recycle()
    return trimmed
  }
}
