package com.example.editor.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.editor.model.ExportFormat
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaExporter {

  fun requiresSafDocumentOnThisDevice(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

  suspend fun saveToMediaStore(
    context: Context,
    bitmap: Bitmap,
    format: ExportFormat,
    displayName: String = "Lumina_${System.currentTimeMillis()}.${format.extension}",
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        val compressFormat =
          if (format == ExportFormat.PNG_LOSSLESS) {
            Bitmap.CompressFormat.PNG
          } else {
            Bitmap.CompressFormat.JPEG
          }

        val values =
          ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/LuminaPhoto",
              )
              put(MediaStore.Images.Media.IS_PENDING, 1)
            }
          }

        val collection =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
          } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
          }

        val uri =
          resolver.insert(collection, values)
            ?: error("Tidak dapat membuat entri MediaStore")

        try {
          resolver.openOutputStream(uri)?.use { out ->
            if (!bitmap.compress(compressFormat, format.quality, out)) {
              error("Gagal mengompres gambar")
            }
          } ?: error("Tidak dapat membuka OutputStream")

          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val complete = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, complete, null, null)
          }
          uri
        } catch (t: Throwable) {
          resolver.delete(uri, null, null)
          throw t
        }
      }
    }

  suspend fun writeToDocumentUri(
    context: Context,
    uri: Uri,
    bitmap: Bitmap,
    format: ExportFormat,
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val compressFormat =
          if (format == ExportFormat.PNG_LOSSLESS) {
            Bitmap.CompressFormat.PNG
          } else {
            Bitmap.CompressFormat.JPEG
          }
        context.contentResolver.openOutputStream(uri)?.use { out ->
          if (!bitmap.compress(compressFormat, format.quality, out)) {
            error("Gagal menyimpan gambar")
          }
        } ?: error("Gagal membuka lokasi tujuan")
        uri
      }
    }

  suspend fun createShareUri(
    context: Context,
    bitmap: Bitmap,
    format: ExportFormat,
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val exportDir = File(context.cacheDir, "shared_exports").apply { mkdirs() }
        // Clean old temp files
        exportDir.listFiles()?.forEach { file ->
          if (System.currentTimeMillis() - file.lastModified() > 3600_000L) {
            file.delete()
          }
        }
        val outFile = File(exportDir, "lumina_share_${System.currentTimeMillis()}.${format.extension}")
        val compressFormat =
          if (format == ExportFormat.PNG_LOSSLESS) {
            Bitmap.CompressFormat.PNG
          } else {
            Bitmap.CompressFormat.JPEG
          }
        FileOutputStream(outFile).use { out ->
          if (!bitmap.compress(compressFormat, format.quality, out)) {
            error("Gagal menyiapkan file untuk dibagikan")
          }
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      }
    }
}
