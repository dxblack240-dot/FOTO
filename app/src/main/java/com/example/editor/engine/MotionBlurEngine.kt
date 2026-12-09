package com.example.editor.engine

import android.graphics.Bitmap
import com.example.editor.model.MotionBlurMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MotionBlurEngine {

  suspend fun applyMotionBlur(
    source: Bitmap,
    mode: MotionBlurMode,
    intensity: Float,
    angleDegrees: Float,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      if (intensity <= 0.5f) return@withContext source
      when (mode) {
        MotionBlurMode.LINEAR -> applyLinearMotionBlur(source, intensity, angleDegrees)
        MotionBlurMode.RADIAL_ZOOM -> applyRadialZoomBlur(source, intensity)
      }
    }

  private fun applyLinearMotionBlur(
    source: Bitmap,
    intensity: Float,
    angleDegrees: Float,
  ): Bitmap {
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val dst = IntArray(total)

    val scaleFactor = max(w, h).toFloat() / 1000f
    val maxTravelPx = (intensity / 100f) * 44f * scaleFactor
    if (maxTravelPx < 0.75f) return source

    val rad = angleDegrees * (PI.toFloat() / 180f)
    val dirX = cos(rad)
    val dirY = sin(rad)

    val halfSamples = ((intensity / 100f) * 12f).roundToInt().coerceIn(4, 14)
    val sampleCount = halfSamples * 2 + 1
    val step = maxTravelPx / halfSamples.toFloat()

    // Precompute sample offsets and triangular weights outside pixel loop (zero allocations in inner loop)
    val offsetX = IntArray(sampleCount)
    val offsetY = IntArray(sampleCount)
    val weights = FloatArray(sampleCount)
    var weightSum = 0f
    for (s in -halfSamples..halfSamples) {
      val idx = s + halfSamples
      val dist = s * step
      offsetX[idx] = (dirX * dist).roundToInt()
      offsetY[idx] = (dirY * dist).roundToInt()
      val wgt = 1f - (kotlin.math.abs(s).toFloat() / (halfSamples + 1f)) * 0.55f
      weights[idx] = wgt
      weightSum += wgt
    }
    val invWeightSum = 1f / weightSum

    val wm = w - 1
    val hm = h - 1

    for (py in 0 until h) {
      val rowOut = py * w
      for (px in 0 until w) {
        var accA = 0f
        var accR = 0f
        var accG = 0f
        var accB = 0f
        for (i in 0 until sampleCount) {
          val sx = (px + offsetX[i]).coerceIn(0, wm)
          val sy = (py + offsetY[i]).coerceIn(0, hm)
          val c = src[sy * w + sx]
          val wgt = weights[i]
          accA += ((c ushr 24) and 0xFF) * wgt
          accR += ((c shr 16) and 0xFF) * wgt
          accG += ((c shr 8) and 0xFF) * wgt
          accB += (c and 0xFF) * wgt
        }
        val a = (accA * invWeightSum).roundToInt().coerceIn(0, 255)
        val r = (accR * invWeightSum).roundToInt().coerceIn(0, 255)
        val g = (accG * invWeightSum).roundToInt().coerceIn(0, 255)
        val b = (accB * invWeightSum).roundToInt().coerceIn(0, 255)
        dst[rowOut + px] = (a shl 24) or (r shl 16) or (g shl 8) or b
      }
    }

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(dst, 0, w, 0, 0, w, h)
    return out
  }

  private fun applyRadialZoomBlur(
    source: Bitmap,
    intensity: Float,
  ): Bitmap {
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val dst = IntArray(total)

    val cx = w * 0.5f
    val cy = h * 0.5f
    val samples = ((intensity / 100f) * 14f).roundToInt().coerceIn(5, 16)
    val maxZoomFactor = (intensity / 100f) * 0.20f
    val wm = w - 1
    val hm = h - 1
    val invSamples = 1f / samples.toFloat()

    for (py in 0 until h) {
      val dy = py - cy
      val rowOut = py * w
      for (px in 0 until w) {
        val dx = px - cx
        var accA = 0
        var accR = 0
        var accG = 0
        var accB = 0
        for (i in 0 until samples) {
          val scale = 1f - maxZoomFactor * (i.toFloat() * invSamples)
          val sx = (cx + dx * scale).roundToInt().coerceIn(0, wm)
          val sy = (cy + dy * scale).roundToInt().coerceIn(0, hm)
          val c = src[sy * w + sx]
          accA += (c ushr 24) and 0xFF
          accR += (c shr 16) and 0xFF
          accG += (c shr 8) and 0xFF
          accB += c and 0xFF
        }
        val a = (accA * invSamples).roundToInt().coerceIn(0, 255)
        val r = (accR * invSamples).roundToInt().coerceIn(0, 255)
        val g = (accG * invSamples).roundToInt().coerceIn(0, 255)
        val b = (accB * invSamples).roundToInt().coerceIn(0, 255)
        dst[rowOut + px] = (a shl 24) or (r shl 16) or (g shl 8) or b
      }
    }

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(dst, 0, w, 0, 0, w, h)
    return out
  }
}
