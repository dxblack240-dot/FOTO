package com.example.video.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VideoMeta(
  val durationMs: Long,
  val width: Int,
  val height: Int,
  val displayLabel: String,
)

object VideoAssetHelper {

  private const val SAMPLE_FILE_NAME = "lumina_studio_sample_v1.mp4"

  /**
   * Generates a crisp 5-second 640x360 H.264 MP4 sample clip in internal storage on first open
   * so users can immediately test playback, trimming, and Lemo Opuscar video styling.
   */
  suspend fun ensureSampleVideoFile(context: Context): File? =
    withContext(Dispatchers.IO) {
      val dir = File(context.filesDir, "sample_videos").apply { mkdirs() }
      val target = File(dir, SAMPLE_FILE_NAME)
      if (target.exists() && target.length() > 8_192L) {
        return@withContext target
      }
      val temp = File(dir, "$SAMPLE_FILE_NAME.tmp").apply { if (exists()) delete() }
      val created =
        runCatching {
          encodeProceduralSampleMp4(temp)
          temp.renameTo(target)
        }.getOrElse {
          temp.delete()
          false
        }
      if (created && target.exists()) target else null
    }

  private fun encodeProceduralSampleMp4(outFile: File) {
    val width = 640
    val height = 360
    val fps = 24
    val totalFrames = fps * 5 // 5 seconds
    val bitRate = 1_600_000

    val format =
      MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
        setInteger(
          MediaFormat.KEY_COLOR_FORMAT,
          MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
        )
        setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
      }

    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val inputSurface = encoder.createInputSurface()
    encoder.start()

    val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var trackIndex = -1
    var muxerStarted = false
    var encodedFrameIndex = 0L
    val frameDurationUs = 1_000_000L / fps
    val bufferInfo = MediaCodec.BufferInfo()

    fun drainEncoder(endOfStream: Boolean) {
      if (endOfStream) {
        encoder.signalEndOfInputStream()
      }
      while (true) {
        val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
        when {
          outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
            if (!endOfStream) break
          }
          outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            if (!muxerStarted) {
              trackIndex = muxer.addTrack(encoder.outputFormat)
              muxer.start()
              muxerStarted = true
            }
          }
          outIndex >= 0 -> {
            val encodedData = encoder.getOutputBuffer(outIndex)
            if (encodedData != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
              if (bufferInfo.size > 0 && muxerStarted) {
                encodedData.position(bufferInfo.offset)
                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                val fixedInfo =
                  MediaCodec.BufferInfo().apply {
                    set(
                      bufferInfo.offset,
                      bufferInfo.size,
                      encodedFrameIndex * frameDurationUs,
                      bufferInfo.flags,
                    )
                  }
                encodedFrameIndex++
                muxer.writeSampleData(trackIndex, encodedData, fixedInfo)
              }
            }
            encoder.releaseOutputBuffer(outIndex, false)
            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              break
            }
          }
        }
      }
    }

    try {
      for (frame in 0 until totalFrames) {
        drainEncoder(endOfStream = false)
        val canvas = inputSurface.lockCanvas(null)
        try {
          drawScenicCinemaFrame(canvas, width.toFloat(), height.toFloat(), frame.toFloat() / totalFrames)
        } finally {
          inputSurface.unlockCanvasAndPost(canvas)
        }
      }
      drainEncoder(endOfStream = true)
    } finally {
      runCatching { encoder.stop() }
      runCatching { encoder.release() }
      runCatching { inputSurface.release() }
      if (muxerStarted) {
        runCatching { muxer.stop() }
      }
      runCatching { muxer.release() }
    }
  }

  private fun drawScenicCinemaFrame(canvas: Canvas, w: Float, h: Float, t: Float) {
    val phase = t * 2f * PI.toFloat()

    // Sky gradient shifting smoothly from twilight teal to golden amber
    val skyPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            0f,
            0f,
            0f,
            h * 0.72f,
            intArrayOf(
              Color.rgb(16, 28, 54),
              Color.rgb(
                (70 + 60 * sin(phase)).toInt().coerceIn(20, 180),
                62,
                (118 + 30 * cos(phase)).toInt().coerceIn(50, 180),
              ),
              Color.rgb(245, 158, 66),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(0f, 0f, w, h, skyPaint)

    // Drifting glowing sun / moon disc
    val sunX = w * (0.24f + 0.52f * t)
    val sunY = h * (0.34f - 0.10f * sin(t * PI.toFloat()))
    val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 220, 140) }
    canvas.drawCircle(sunX, sunY, 64f, sunPaint)
    sunPaint.color = Color.rgb(255, 214, 110)
    canvas.drawCircle(sunX, sunY, 34f, sunPaint)

    // Distant ridge silhouette
    val farMountain =
      Path().apply {
        moveTo(0f, h * 0.72f)
        lineTo(w * 0.18f, h * 0.48f)
        lineTo(w * 0.38f, h * 0.62f)
        lineTo(w * 0.60f, h * 0.42f)
        lineTo(w * 0.82f, h * 0.58f)
        lineTo(w, h * 0.47f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
      }
    canvas.drawPath(farMountain, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(34, 42, 68) })

    // Foreground ridge with parallax drift
    val shift = -w * 0.08f * t
    val nearMountain =
      Path().apply {
        moveTo(shift - 40f, h * 0.82f)
        lineTo(shift + w * 0.25f, h * 0.58f)
        lineTo(shift + w * 0.52f, h * 0.74f)
        lineTo(shift + w * 0.78f, h * 0.54f)
        lineTo(shift + w * 1.15f, h * 0.78f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
      }
    canvas.drawPath(nearMountain, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(17, 22, 34) })

    // Reflective water horizon + animated neon shimmer ripples
    val waterPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            0f,
            h * 0.72f,
            0f,
            h,
            Color.rgb(22, 36, 58),
            Color.rgb(10, 14, 24),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(0f, h * 0.74f, w, h, waterPaint)

    val ripplePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
      }
    for (i in 0..7) {
      val ry = h * (0.77f + i * 0.028f)
      val rw = 36f + i * 16f
      val rx = sunX + sin(phase + i * 0.8f) * 18f
      ripplePaint.color =
        if (i % 2 == 0) Color.argb(180, 245, 165, 65) else Color.argb(150, 45, 212, 191)
      canvas.drawLine(rx - rw / 2f, ry, rx + rw / 2f, ry, ripplePaint)
    }
  }

  suspend fun readVideoMetadata(context: Context, uri: Uri, label: String): VideoMeta =
    withContext(Dispatchers.IO) {
      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(context, uri)
        val durationMs =
          retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val rawW =
          retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
        val rawH =
          retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
        val rot =
          retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val (w, h) = if (rot == 90 || rot == 270) rawH to rawW else rawW to rawH
        VideoMeta(
          durationMs = durationMs.coerceAtLeast(0L),
          width = w.coerceAtLeast(1),
          height = h.coerceAtLeast(1),
          displayLabel = label,
        )
      } catch (_: Exception) {
        VideoMeta(durationMs = 0L, width = 1280, height = 720, displayLabel = label)
      } finally {
        runCatching { retriever.release() }
      }
    }

  suspend fun extractTimelineThumbnails(
    context: Context,
    uri: Uri,
    durationMs: Long,
    count: Int = 8,
  ): List<Bitmap> =
    withContext(Dispatchers.IO) {
      if (durationMs <= 0L) return@withContext emptyList()
      val retriever = MediaMetadataRetriever()
      val frames = ArrayList<Bitmap>(count)
      try {
        retriever.setDataSource(context, uri)
        val stepUs = (durationMs * 1000L) / max(1, count)
        for (i in 0 until count) {
          val timeUs = (i * stepUs + stepUs / 2L).coerceIn(0L, durationMs * 1000L)
          val frame =
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
              ?: retriever.getFrameAtTime(timeUs)
          if (frame != null) {
            frames.add(scaleToThumbnail(frame, 120, 80))
          }
        }
      } catch (_: Exception) {
      } finally {
        runCatching { retriever.release() }
      }
      frames
    }

  suspend fun extractSampleFrameForPreview(context: Context, uri: Uri, durationMs: Long): Bitmap? =
    withContext(Dispatchers.IO) {
      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(context, uri)
        val midUs = (durationMs.coerceAtLeast(1000L) * 500L)
        retriever.getFrameAtTime(midUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          ?: retriever.getFrameAtTime(0L)
      } catch (_: Exception) {
        null
      } finally {
        runCatching { retriever.release() }
      }
    }

  private fun scaleToThumbnail(src: Bitmap, maxW: Int, maxH: Int): Bitmap {
    val scale = min(maxW.toFloat() / src.width.coerceAtLeast(1), maxH.toFloat() / src.height.coerceAtLeast(1))
    val tw = (src.width * scale).toInt().coerceAtLeast(24)
    val th = (src.height * scale).toInt().coerceAtLeast(24)
    return Bitmap.createScaledBitmap(src, tw, th, true)
  }

  suspend fun saveVideoToMediaStore(
    context: Context,
    sourceFile: File,
    displayName: String = "LuminaVideo_${System.currentTimeMillis()}.mp4",
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        val values =
          ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              put(
                MediaStore.Video.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/LuminaStudio",
              )
              put(MediaStore.Video.Media.IS_PENDING, 1)
            }
          }
        val collection =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
          } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
          }
        val uri = resolver.insert(collection, values) ?: error("Gagal membuat entri video di Galeri")
        try {
          resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(sourceFile).use { input ->
              input.copyTo(out)
            }
          } ?: error("Tidak dapat menulis file video")
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
          }
          uri
        } catch (t: Throwable) {
          resolver.delete(uri, null, null)
          throw t
        }
      }
    }

  suspend fun writeVideoToDocumentUri(
    context: Context,
    destUri: Uri,
    sourceFile: File,
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        context.contentResolver.openOutputStream(destUri)?.use { out ->
          FileInputStream(sourceFile).use { input ->
            input.copyTo(out)
          }
        } ?: error("Tidak dapat membuka lokasi tujuan video")
        destUri
      }
    }

  suspend fun createVideoShareUri(context: Context, sourceFile: File): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val exportDir = File(context.cacheDir, "shared_exports").apply { mkdirs() }
        val target = File(exportDir, "lumina_video_${System.currentTimeMillis()}.mp4")
        sourceFile.copyTo(target, overwrite = true)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
      }
    }
}
