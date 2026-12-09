package com.example.editor.engine

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.example.editor.model.BackgroundMode
import com.example.editor.model.HslColorBand
import com.example.editor.model.HslState
import com.example.editor.model.MirrorMode
import com.example.editor.model.PolishArtEffect
import com.example.editor.model.SplashTargetColor
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PolishEffectsEngine {

  suspend fun applyHsl(source: Bitmap, hsl: HslState): Bitmap =
    withContext(Dispatchers.Default) {
      if (!hsl.isActive) return@withContext source
      val activeBands =
        HslColorBand.entries.mapNotNull { band ->
          val adj = hsl.bandOf(band)
          if (adj.isDefault) null else band to adj
        }
      if (activeBands.isEmpty()) return@withContext source

      val w = source.width
      val h = source.height
      val total = w * h
      val pixels = IntArray(total)
      source.getPixels(pixels, 0, w, 0, 0, w, h)

      for (i in 0 until total) {
        val c = pixels[i]
        val a = (c ushr 24) and 0xFF
        if (a == 0) continue

        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        if (delta < 0.015f) continue

        var hue =
          when {
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
          }
        if (hue < 0f) hue += 360f

        var lum = (maxC + minC) * 0.5f
        var sat =
          if (delta == 0f) 0f
          else delta / (1f - abs(2f * lum - 1f)).coerceAtLeast(0.001f)

        val chromaGate = (sat / 0.14f).coerceIn(0f, 1f)
        if (chromaGate <= 0.01f) continue

        var dHue = 0f
        var dSat = 0f
        var dLum = 0f

        for (bIdx in activeBands.indices) {
          val (band, adj) = activeBands[bIdx]
          val rawDist = abs(hue - band.centerHue)
          val dist = min(rawDist, 360f - rawDist)
          if (dist < 46f) {
            val t = 1f - dist / 46f
            val weight = t * t * (3f - 2f * t) * chromaGate
            dHue += adj.hueShift * weight
            dSat += (adj.saturationShift / 100f) * weight
            dLum += (adj.luminanceShift / 100f) * 0.35f * weight
          }
        }

        if (dHue == 0f && dSat == 0f && dLum == 0f) continue

        hue = ((hue + dHue) % 360f + 360f) % 360f
        sat =
          if (dSat >= 0f) {
            (sat + (1f - sat) * dSat).coerceIn(0f, 1f)
          } else {
            (sat * (1f + dSat)).coerceIn(0f, 1f)
          }
        lum = (lum + dLum).coerceIn(0f, 1f)

        val cVal = (1f - abs(2f * lum - 1f)) * sat
        val xVal = cVal * (1f - abs(((hue / 60f) % 2f) - 1f))
        val mVal = lum - cVal * 0.5f

        val (rr, gg, bb) =
          when {
            hue < 60f -> Triple(cVal, xVal, 0f)
            hue < 120f -> Triple(xVal, cVal, 0f)
            hue < 180f -> Triple(0f, cVal, xVal)
            hue < 240f -> Triple(0f, xVal, cVal)
            hue < 300f -> Triple(xVal, 0f, cVal)
            else -> Triple(cVal, 0f, xVal)
          }

        val outR = ((rr + mVal) * 255f).roundToInt().coerceIn(0, 255)
        val outG = ((gg + mVal) * 255f).roundToInt().coerceIn(0, 255)
        val outB = ((bb + mVal) * 255f).roundToInt().coerceIn(0, 255)
        pixels[i] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
      }

      val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      out.setPixels(pixels, 0, w, 0, 0, w, h)
      out
    }

  suspend fun applyMirror(source: Bitmap, mode: MirrorMode): Bitmap =
    withContext(Dispatchers.Default) {
      if (mode == MirrorMode.NONE) return@withContext source
      val w = source.width
      val h = source.height
      val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(out)
      val halfW = w / 2
      val halfH = h / 2

      when (mode) {
        MirrorMode.NONE -> canvas.drawBitmap(source, 0f, 0f, null)
        MirrorMode.HORIZONTAL -> {
          canvas.drawBitmap(source, Rect(0, 0, halfW, h), Rect(0, 0, halfW, h), null)
          val m = Matrix().apply {
            postScale(-1f, 1f)
            postTranslate(w.toFloat(), 0f)
          }
          canvas.save()
          canvas.clipRect(halfW, 0, w, h)
          canvas.drawBitmap(source, m, null)
          canvas.restore()
        }
        MirrorMode.VERTICAL -> {
          canvas.drawBitmap(source, Rect(0, 0, w, halfH), Rect(0, 0, w, halfH), null)
          val m = Matrix().apply {
            postScale(1f, -1f)
            postTranslate(0f, h.toFloat())
          }
          canvas.save()
          canvas.clipRect(0, halfH, w, h)
          canvas.drawBitmap(source, m, null)
          canvas.restore()
        }
        MirrorMode.QUAD -> {
          // Top-left quadrant
          canvas.drawBitmap(source, Rect(0, 0, halfW, halfH), Rect(0, 0, halfW, halfH), null)
          // Top-right mirrored horizontally
          val mH = Matrix().apply {
            postScale(-1f, 1f)
            postTranslate(w.toFloat(), 0f)
          }
          canvas.save()
          canvas.clipRect(halfW, 0, w, halfH)
          canvas.drawBitmap(source, mH, null)
          canvas.restore()

          // Mirror top half vertically to bottom half
          val topHalf = Bitmap.createBitmap(out, 0, 0, w, halfH.coerceAtLeast(1))
          val mV = Matrix().apply {
            postScale(1f, -1f)
            postTranslate(0f, h.toFloat())
          }
          canvas.save()
          canvas.clipRect(0, halfH, w, h)
          canvas.drawBitmap(topHalf, mV, null)
          canvas.restore()
          topHalf.recycle()
        }
      }
      out
    }

  suspend fun applyColorSplash(
    source: Bitmap,
    target: SplashTargetColor,
    tolerance: Float,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      if (target == SplashTargetColor.NONE || target.centerHue < 0f) return@withContext source
      val w = source.width
      val h = source.height
      val total = w * h
      val pixels = IntArray(total)
      source.getPixels(pixels, 0, w, 0, 0, w, h)

      val maxDist = 20f + tolerance.coerceIn(0f, 1f) * 44f
      val softEdge = maxDist * 0.42f
      val centerHue = target.centerHue

      for (i in 0 until total) {
        val c = pixels[i]
        val a = (c ushr 24) and 0xFF
        if (a == 0) continue

        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val gray = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)

        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val delta = maxC - minC

        val sat = if (maxC > 0f) delta / maxC else 0f
        if (delta < 0.03f || sat < 0.12f) {
          pixels[i] = (a shl 24) or (gray shl 16) or (gray shl 8) or gray
          continue
        }

        var hue =
          when {
            maxC == rf -> 60f * (((gf - bf) / delta) % 6f)
            maxC == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
          }
        if (hue < 0f) hue += 360f

        val rawDist = abs(hue - centerHue)
        val dist = min(rawDist, 360f - rawDist)
        val hueKeep =
          when {
            dist <= maxDist - softEdge -> 1f
            dist >= maxDist -> 0f
            else -> ((maxDist - dist) / softEdge).coerceIn(0f, 1f)
          }
        val satKeep = ((sat - 0.12f) / 0.18f).coerceIn(0f, 1f)
        val keep = (hueKeep * satKeep).coerceIn(0f, 1f)

        val outR = (gray + (r - gray) * keep).roundToInt().coerceIn(0, 255)
        val outG = (gray + (g - gray) * keep).roundToInt().coerceIn(0, 255)
        val outB = (gray + (b - gray) * keep).roundToInt().coerceIn(0, 255)
        pixels[i] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
      }

      val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      out.setPixels(pixels, 0, w, 0, 0, w, h)
      out
    }

  suspend fun applyMosaic(source: Bitmap, intensity: Float): Bitmap =
    withContext(Dispatchers.Default) {
      if (intensity <= 1f) return@withContext source
      val w = source.width
      val h = source.height
      val minDim = min(w, h).toFloat()
      val block = ((minDim * 0.008f) + (intensity / 100f) * (minDim * 0.045f)).roundToInt().coerceIn(4, 96)
      val smallW = (w / block).coerceAtLeast(1)
      val smallH = (h / block).coerceAtLeast(1)
      val downscaled = Bitmap.createScaledBitmap(source, smallW, smallH, true)
      val pixelated = Bitmap.createScaledBitmap(downscaled, w, h, false)
      if (downscaled != pixelated && downscaled != source) downscaled.recycle()
      pixelated
    }

  suspend fun applyArtEffect(
    source: Bitmap,
    effect: PolishArtEffect,
    intensity: Float,
    accentColorArgb: Long,
    mask: SegmentationMask?,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      if (effect == PolishArtEffect.NONE || intensity <= 0.02f) return@withContext source
      when (effect) {
        PolishArtEffect.NONE -> source
        PolishArtEffect.GLITCH_RGB -> applyGlitchRgb(source, intensity)
        PolishArtEffect.LIGHT_LEAK -> applyLightLeak(source, intensity, accentColorArgb)
        PolishArtEffect.NEON_HALO -> applyNeonHalo(source, intensity, accentColorArgb, mask)
        PolishArtEffect.DRIP_ART -> applyDripArt(source, intensity, accentColorArgb, mask)
      }
    }

  private fun applyGlitchRgb(source: Bitmap, intensity: Float): Bitmap {
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val dst = IntArray(total)

    val shift = (min(w, h) * 0.024f * intensity).roundToInt().coerceAtLeast(2)

    for (py in 0 until h) {
      val rowOffset = py * w
      // Periodic horizontal slice displacement for authentic digital glitch
      val band = py / max(1, h / 18)
      val sliceShift =
        if (band % 5 == 2) {
          ((sin(band * 2.3f) * shift * 1.4f)).roundToInt()
        } else {
          0
        }
      val scanlineDarken = if (py % 4 == 0) (1f - 0.14f * intensity) else 1f

      for (px in 0 until w) {
        val baseX = (px + sliceShift).coerceIn(0, w - 1)
        val rX = (baseX + shift).coerceIn(0, w - 1)
        val bX = (baseX - shift).coerceIn(0, w - 1)

        val cCenter = src[rowOffset + baseX]
        val cRed = src[rowOffset + rX]
        val cBlue = src[rowOffset + bX]

        val a = (cCenter ushr 24) and 0xFF
        val r = (((cRed shr 16) and 0xFF) * scanlineDarken).roundToInt().coerceIn(0, 255)
        val g = (((cCenter shr 8) and 0xFF) * scanlineDarken).roundToInt().coerceIn(0, 255)
        val b = ((cBlue and 0xFF) * scanlineDarken).roundToInt().coerceIn(0, 255)

        dst[rowOffset + px] = (a shl 24) or (r shl 16) or (g shl 8) or b
      }
    }

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(dst, 0, w, 0, 0, w, h)
    return out
  }

  private fun applyLightLeak(source: Bitmap, intensity: Float, accentColorArgb: Long): Bitmap {
    val w = source.width
    val h = source.height
    val out = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)
    val alphaMain = (intensity * 195f).roundToInt().coerceIn(20, 220)
    val accent = accentColorArgb.toInt()
    val accentR = (accent shr 16) and 0xFF
    val accentG = (accent shr 8) and 0xFF
    val accentB = accent and 0xFF

    val screenPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
      }

    // Warm sun-flare bloom from top-left
    screenPaint.shader =
      RadialGradient(
        w * 0.14f,
        h * 0.18f,
        max(w, h) * 0.72f,
        intArrayOf(
          Color.argb(alphaMain, 255, 168, 56),
          Color.argb((alphaMain * 0.55f).roundToInt(), 255, 92, 68),
          Color.TRANSPARENT,
        ),
        floatArrayOf(0f, 0.45f, 1f),
        Shader.TileMode.CLAMP,
      )
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), screenPaint)

    // Secondary accent streak along right edge
    screenPaint.shader =
      LinearGradient(
        w * 0.55f,
        h * 0.25f,
        w.toFloat(),
        h * 0.9f,
        intArrayOf(
          Color.TRANSPARENT,
          Color.argb((alphaMain * 0.72f).roundToInt(), accentR, accentG, accentB),
          Color.argb((alphaMain * 0.4f).roundToInt(), 255, 220, 140),
        ),
        floatArrayOf(0f, 0.68f, 1f),
        Shader.TileMode.CLAMP,
      )
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), screenPaint)
    return out
  }

  private suspend fun applyNeonHalo(
    source: Bitmap,
    intensity: Float,
    accentColorArgb: Long,
    mask: SegmentationMask?,
  ): Bitmap {
    val w = source.width
    val h = source.height
    val minDim = min(w, h).toFloat()
    val out = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)

    val accent = accentColorArgb.toInt()
    val r = (accent shr 16) and 0xFF
    val g = (accent shr 8) and 0xFF
    val b = accent and 0xFF
    val glowAlpha = (intensity * 230f).roundToInt().coerceIn(30, 240)

    val cx = w * 0.5f
    val cy = h * 0.46f
    val rx = w * 0.32f
    val ry = h * 0.34f

    val glowPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(glowAlpha, r, g, b)
        strokeWidth = max(10f, minDim * 0.036f)
        maskFilter = BlurMaskFilter(max(8f, minDim * 0.03f), BlurMaskFilter.Blur.NORMAL)
      }
    val corePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.argb((glowAlpha * 0.95f).roundToInt(), 255, 255, 255)
        strokeWidth = max(3f, minDim * 0.01f)
      }

    // Dual diagonal neon spiral rings (inspired by Polish Neon Wings/Spiral)
    canvas.save()
    canvas.rotate(-14f, cx, cy)
    val oval1 = RectF(cx - rx, cy - ry * 0.55f, cx + rx, cy + ry * 0.55f)
    canvas.drawOval(oval1, glowPaint)
    canvas.drawOval(oval1, corePaint)
    canvas.restore()

    canvas.save()
    canvas.rotate(18f, cx, cy)
    val oval2 = RectF(cx - rx * 0.88f, cy - ry * 0.42f, cx + rx * 0.88f, cy + ry * 0.42f)
    canvas.drawOval(oval2, glowPaint)
    canvas.drawOval(oval2, corePaint)
    canvas.restore()

    // Composite segmented subject back IN FRONT of the rear half of the neon rings!
    if (mask != null) {
      val subjectCutout =
        BackgroundRemover.compositeWithMask(
          source = source,
          mask = mask,
          mode = BackgroundMode.TRANSPARENT,
          sensitivity = 0.54f,
          feather = 0.32f,
        )
      // Draw only the upper/subject body cleanly so neon spiral wraps around them
      canvas.drawBitmap(subjectCutout, 0f, 0f, null)
      subjectCutout.recycle()
    }
    return out
  }

  private suspend fun applyDripArt(
    source: Bitmap,
    intensity: Float,
    accentColorArgb: Long,
    mask: SegmentationMask?,
  ): Bitmap {
    val w = source.width
    val h = source.height
    val out = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)

    val accent = accentColorArgb.toInt()
    val r = (accent shr 16) and 0xFF
    val g = (accent shr 8) and 0xFF
    val b = accent and 0xFF
    val alpha = (150 + intensity * 95f).roundToInt().coerceIn(80, 245)

    // Draw vibrant vertical melting paint drip curtains from the top edge
    val dripPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader =
          LinearGradient(
            0f,
            0f,
            0f,
            h * 0.52f,
            intArrayOf(
              Color.argb(alpha, r, g, b),
              Color.argb((alpha * 0.88f).roundToInt(), (r + 40).coerceAtMost(255), (g + 20).coerceAtMost(255), (b + 40).coerceAtMost(255)),
            ),
            null,
            Shader.TileMode.CLAMP,
          )
      }

    val dripPath = Path()
    val cols = 11
    val stepX = w.toFloat() / cols.toFloat()
    val maxDrop = h * (0.16f + intensity * 0.30f)

    dripPath.moveTo(0f, 0f)
    dripPath.lineTo(w.toFloat(), 0f)
    dripPath.lineTo(w.toFloat(), h * 0.05f)

    for (i in cols downTo 1) {
      val xRight = i * stepX
      val xMid = (i - 0.5f) * stepX
      val xLeft = (i - 1) * stepX
      val dropLen = maxDrop * (0.38f + 0.62f * abs(sin(i * 1.45f)))
      val valleyY = h * 0.04f + dropLen * 0.22f
      val tipY = h * 0.06f + dropLen

      dripPath.cubicTo(
        xRight - stepX * 0.12f,
        valleyY,
        xMid + stepX * 0.18f,
        tipY,
        xMid,
        tipY,
      )
      dripPath.cubicTo(
        xMid - stepX * 0.18f,
        tipY,
        xLeft + stepX * 0.12f,
        valleyY,
        xLeft,
        valleyY,
      )
    }
    dripPath.close()

    if (mask != null) {
      // Backdrop tint + drips behind segmented subject
      val backdropPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.argb((intensity * 130f).roundToInt(), (r * 0.25f).roundToInt(), (g * 0.25f).roundToInt(), (b * 0.25f).roundToInt())
        }
      canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), backdropPaint)
      canvas.drawPath(dripPath, dripPaint)

      val subjectCutout =
        BackgroundRemover.compositeWithMask(
          source = source,
          mask = mask,
          mode = BackgroundMode.TRANSPARENT,
          sensitivity = 0.52f,
          feather = 0.32f,
        )
      canvas.drawBitmap(subjectCutout, 0f, 0f, null)
      subjectCutout.recycle()
    } else {
      canvas.drawPath(dripPath, dripPaint)
    }

    return out
  }
}
