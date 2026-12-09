package com.example.editor.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.editor.model.BackgroundMode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

enum class SegmentationMethod(val label: String) {
  ML_KIT("ML Kit Neural"),
  EDGE_SALIENCY("Deteksi Tepi Lokal"),
}

data class SegmentationMask(
  val width: Int,
  val height: Int,
  val confidence: FloatArray,
  val method: SegmentationMethod,
)

object BackgroundRemover {

  suspend fun segmentSubject(bitmap: Bitmap): SegmentationMask =
    withContext(Dispatchers.Default) {
      val mlKitMask = tryMlKitSegmentation(bitmap)
      if (mlKitMask != null) {
        return@withContext mlKitMask
      }
      computeEdgeSaliencyMask(bitmap)
    }

  private suspend fun tryMlKitSegmentation(bitmap: Bitmap): SegmentationMask? {
    val options =
      SubjectSegmenterOptions.Builder()
        .enableForegroundConfidenceMask()
        .build()
    val segmenter = SubjectSegmentation.getClient(options)
    val inputImage = InputImage.fromBitmap(bitmap, 0)

    val buffer =
      suspendCancellableCoroutine<java.nio.FloatBuffer?> { cont ->
        segmenter.process(inputImage)
          .addOnSuccessListener { result ->
            if (cont.isActive) {
              cont.resume(result.foregroundConfidenceMask)
            }
          }
          .addOnFailureListener {
            if (cont.isActive) {
              cont.resume(null)
            }
          }
        cont.invokeOnCancellation {
          runCatching { segmenter.close() }
        }
      }

    runCatching { segmenter.close() }
    if (buffer == null) return null

    val w = bitmap.width
    val h = bitmap.height
    val count = w * h
    if (buffer.remaining() < count) return null

    val conf = FloatArray(count)
    buffer.get(conf, 0, count)

    var foregroundCount = 0
    for (i in 0 until count) {
      if (conf[i] > 0.5f) foregroundCount++
    }
    val ratio = foregroundCount.toFloat() / count.toFloat().coerceAtLeast(1f)
    // If ML Kit returned an empty or 100%-filled mask, allow saliency fallback if virtually empty
    if (ratio < 0.015f) return null

    return SegmentationMask(
      width = w,
      height = h,
      confidence = conf,
      method = SegmentationMethod.ML_KIT,
    )
  }

  /**
   * Fast pure-Kotlin border-chroma distance + center saliency soft matting fallback
   * for devices/emulators without Google Play Services ML Kit model availability.
   */
  private fun computeEdgeSaliencyMask(bitmap: Bitmap): SegmentationMask {
    val w = bitmap.width
    val h = bitmap.height
    val total = w * h
    val pixels = IntArray(total)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    // Sample border strips (top, bottom, left, right) to estimate dominant background color
    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    var borderSamples = 0L
    val stepX = max(1, w / 48)
    val stepY = max(1, h / 48)

    var x = 0
    while (x < w) {
      val topPx = pixels[x]
      val botPx = pixels[(h - 1) * w + x]
      sumR += ((topPx shr 16) and 0xFF) + ((botPx shr 16) and 0xFF)
      sumG += ((topPx shr 8) and 0xFF) + ((botPx shr 8) and 0xFF)
      sumB += (topPx and 0xFF) + (botPx and 0xFF)
      borderSamples += 2
      x += stepX
    }
    var y = 0
    while (y < h) {
      val leftPx = pixels[y * w]
      val rightPx = pixels[y * w + (w - 1)]
      sumR += ((leftPx shr 16) and 0xFF) + ((rightPx shr 16) and 0xFF)
      sumG += ((leftPx shr 8) and 0xFF) + ((rightPx shr 8) and 0xFF)
      sumB += (leftPx and 0xFF) + (rightPx and 0xFF)
      borderSamples += 2
      y += stepY
    }

    val bgR = (sumR / max(1L, borderSamples)).toFloat()
    val bgG = (sumG / max(1L, borderSamples)).toFloat()
    val bgB = (sumB / max(1L, borderSamples)).toFloat()

    // Also estimate secondary border variance
    val raw = FloatArray(total)
    val invHalfW = 2f / w.toFloat().coerceAtLeast(1f)
    val invHalfH = 2f / h.toFloat().coerceAtLeast(1f)
    val halfW = w * 0.5f
    val halfH = h * 0.5f

    for (py in 0 until h) {
      val dy = (py - halfH) * invHalfH
      val rowOffset = py * w
      for (px in 0 until w) {
        val dx = (px - halfW) * invHalfW
        val radialDistSq = dx * dx + dy * dy
        // Gentle center subject prior
        val spatialPrior = exp(-radialDistSq * 0.85f)

        val c = pixels[rowOffset + px]
        val r = ((c shr 16) and 0xFF).toFloat()
        val g = ((c shr 8) and 0xFF).toFloat()
        val b = (c and 0xFF).toFloat()

        val dr = r - bgR
        val dg = g - bgG
        val db = b - bgB
        val colorDist = sqrt(dr * dr + dg * dg + db * db) / 220f

        val score = (colorDist * 0.78f + spatialPrior * 0.36f - 0.14f).coerceIn(0f, 1f)
        raw[rowOffset + px] = score
      }
    }

    // 3x3 smoothing pass for clean matte transitions
    val smoothed = FloatArray(total)
    for (py in 0 until h) {
      val y0 = max(0, py - 1)
      val y1 = py
      val y2 = min(h - 1, py + 1)
      val rowOffset = py * w
      for (px in 0 until w) {
        val x0 = max(0, px - 1)
        val x1 = px
        val x2 = min(w - 1, px + 1)
        val sum =
          raw[y0 * w + x0] + raw[y0 * w + x1] + raw[y0 * w + x2] +
            raw[y1 * w + x0] + raw[y1 * w + x1] * 2f + raw[y1 * w + x2] +
            raw[y2 * w + x0] + raw[y2 * w + x1] + raw[y2 * w + x2]
        smoothed[rowOffset + px] = (sum / 10f).coerceIn(0f, 1f)
      }
    }

    return SegmentationMask(
      width = w,
      height = h,
      confidence = smoothed,
      method = SegmentationMethod.EDGE_SALIENCY,
    )
  }

  /**
   * Composites foreground subject over transparent, solid studio color, bokeh blur,
   * or a custom background bitmap (e.g. motion-blurred background).
   */
  suspend fun compositeWithMask(
    source: Bitmap,
    mask: SegmentationMask,
    mode: BackgroundMode,
    sensitivity: Float,
    feather: Float,
    blurRadius: Int = 16,
    invertMask: Boolean = false,
    customBackground: Bitmap? = null,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      val w = source.width
      val h = source.height
      val total = w * h
      val fgPixels = IntArray(total)
      source.getPixels(fgPixels, 0, w, 0, 0, w, h)

      val bgBitmap: Bitmap? =
        when {
          customBackground != null -> customBackground
          mode == BackgroundMode.BOKEH_BLUR -> ImageProcessor.fastStackBlur(source, blurRadius.coerceIn(1, 25))
          else -> null
        }
      val bgPixels: IntArray? =
        bgBitmap?.let { bmp ->
          IntArray(total).also { arr ->
            if (bmp.width == w && bmp.height == h) {
              bmp.getPixels(arr, 0, w, 0, 0, w, h)
            } else {
              val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
              scaled.getPixels(arr, 0, w, 0, 0, w, h)
              if (scaled != bmp) scaled.recycle()
            }
          }
        }

      val solidBgColor =
        when (mode) {
          BackgroundMode.SOLID_WHITE -> Color.WHITE
          BackgroundMode.SOLID_OBSIDIAN -> 0xFF111318.toInt()
          BackgroundMode.SOLID_AMBER -> 0xFFF59E0B.toInt()
          BackgroundMode.SOLID_TEAL -> 0xFF0F766E.toInt()
          else -> Color.TRANSPARENT
        }
      val solidR = (solidBgColor shr 16) and 0xFF
      val solidG = (solidBgColor shr 8) and 0xFF
      val solidB = solidBgColor and 0xFF

      val threshold = (1f - sensitivity).coerceIn(0.12f, 0.88f)
      val halfBand = (0.04f + feather * 0.24f).coerceIn(0.03f, 0.30f)
      val low = (threshold - halfBand).coerceIn(0f, 0.95f)
      val high = (threshold + halfBand).coerceIn(low + 0.02f, 1f)
      val invSpan = 1f / (high - low)

      val maskW = mask.width
      val maskH = mask.height
      val maskConf = mask.confidence
      val sameSize = (maskW == w && maskH == h)

      val outPixels = IntArray(total)
      for (py in 0 until h) {
        val rowOut = py * w
        val maskRow = if (sameSize) rowOut else ((py * maskH) / h) * maskW
        for (px in 0 until w) {
          val idx = rowOut + px
          val mIdx = if (sameSize) idx else maskRow + ((px * maskW) / w)
          var conf = maskConf[mIdx]
          if (invertMask) conf = 1f - conf

          val alphaF =
            when {
              conf <= low -> 0f
              conf >= high -> 1f
              else -> {
                val t = (conf - low) * invSpan
                // Smoothstep for clean anti-aliased cutout edges
                t * t * (3f - 2f * t)
              }
            }

          val fg = fgPixels[idx]
          val fgA = (fg ushr 24) and 0xFF
          val fgR = (fg shr 16) and 0xFF
          val fgG = (fg shr 8) and 0xFF
          val fgB = fg and 0xFF

          if (mode == BackgroundMode.TRANSPARENT && customBackground == null) {
            val outA = (fgA * alphaF).roundToInt().coerceIn(0, 255)
            outPixels[idx] = (outA shl 24) or (fgR shl 16) or (fgG shl 8) or fgB
          } else {
            val bgPx = bgPixels?.get(idx) ?: solidBgColor
            val bgR = if (bgPixels != null) (bgPx shr 16) and 0xFF else solidR
            val bgG = if (bgPixels != null) (bgPx shr 8) and 0xFF else solidG
            val bgB = if (bgPixels != null) bgPx and 0xFF else solidB

            val invA = 1f - alphaF
            val outR = (fgR * alphaF + bgR * invA).roundToInt().coerceIn(0, 255)
            val outG = (fgG * alphaF + bgG * invA).roundToInt().coerceIn(0, 255)
            val outB = (fgB * alphaF + bgB * invA).roundToInt().coerceIn(0, 255)
            outPixels[idx] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
          }
        }
      }

      val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      out.setPixels(outPixels, 0, w, 0, 0, w, h)
      out
    }
}
