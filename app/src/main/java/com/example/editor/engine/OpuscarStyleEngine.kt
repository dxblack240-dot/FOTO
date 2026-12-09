package com.example.editor.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.example.editor.model.OpuscarState
import com.example.editor.model.OpuscarStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lemo Opuscar visual styling engine.
 * Implements painting, printmaking, architectural sketch, cel/pixel anime,
 * stained glass, and vintage cinema shaders in pure Kotlin/Android Bitmap APIs
 * for deterministic results across live preview and full-resolution export.
 */
object OpuscarStyleEngine {

  private const val THUMB_SIZE = 112

  suspend fun generateOpuscarThumbnails(source: Bitmap): Map<OpuscarStyle, Bitmap> =
    withContext(Dispatchers.Default) {
      val minSide = min(source.width, source.height).coerceAtLeast(1)
      val left = (source.width - minSide) / 2
      val top = (source.height - minSide) / 2
      val baseThumb = Bitmap.createBitmap(THUMB_SIZE, THUMB_SIZE, Bitmap.Config.ARGB_8888)
      Canvas(baseThumb).drawBitmap(
        source,
        Rect(left, top, left + minSide, top + minSide),
        Rect(0, 0, THUMB_SIZE, THUMB_SIZE),
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
      )

      val result = LinkedHashMap<OpuscarStyle, Bitmap>(OpuscarStyle.entries.size)
      for (style in OpuscarStyle.entries) {
        result[style] =
          if (style == OpuscarStyle.NONE) {
            baseThumb
          } else {
            renderStyleInternal(baseThumb, OpuscarState(style = style, intensity = 1f, detail = 0.6f))
          }
      }
      result
    }

  suspend fun applyOpuscar(source: Bitmap, state: OpuscarState): Bitmap =
    withContext(Dispatchers.Default) {
      if (!state.isActive) return@withContext source
      renderStyleInternal(source, state)
    }

  private fun renderStyleInternal(source: Bitmap, state: OpuscarState): Bitmap {
    val detail = state.detail.coerceIn(0f, 1f)
    val intensity = state.intensity.coerceIn(0f, 1f)

    val stylized =
      when (state.style) {
        OpuscarStyle.NONE -> return source
        OpuscarStyle.WATERCOLOR -> applyWatercolor(source, detail)
        OpuscarStyle.OIL_IMPASTO -> applyOilImpasto(source, detail)
        OpuscarStyle.INK_WASH -> applyInkWash(source, detail)
        OpuscarStyle.UKIYOE -> applyUkiyoe(source, detail)
        OpuscarStyle.RISOGRAPH -> applyRisograph(source, detail)
        OpuscarStyle.WOODCUT -> applyWoodcut(source, detail)
        OpuscarStyle.CHALKBOARD -> applyChalkboard(source, detail)
        OpuscarStyle.BLUEPRINT -> applyBlueprint(source, detail)
        OpuscarStyle.CEL_ANIME -> applyCelAnime(source, detail)
        OpuscarStyle.PIXEL_RPG -> applyPixelRpg(source, detail)
        OpuscarStyle.STAINED_GLASS -> applyStainedGlass(source, detail)
        OpuscarStyle.NEWSREEL_1920 -> applyNewsreel1920(source, detail)
      }

    if (intensity >= 0.99f) return stylized
    return blendBitmaps(source, stylized, intensity)
  }

  private fun applyWatercolor(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val blurRadius = ((min(w, h) * (0.005f + 0.007f * (1f - detail))).roundToInt()).coerceIn(2, 14)
    val smoothed = ImageProcessor.fastStackBlur(source, blurRadius)

    val total = w * h
    val src = IntArray(total)
    val smooth = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    smoothed.getPixels(smooth, 0, w, 0, 0, w, h)

    val edges = computeSobelMagnitude(smooth, w, h)
    val levels = (7 + (detail * 6f).roundToInt()).coerceIn(6, 14)
    val out = IntArray(total)

    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        val idx = row + x
        val c = smooth[idx]
        val a = (src[idx] ushr 24) and 0xFF

        // Quantize gently & boost pigment saturation on warm paper
        val qR = quantizeChannel((c shr 16) and 0xFF, levels)
        val qG = quantizeChannel((c shr 8) and 0xFF, levels)
        val qB = quantizeChannel(c and 0xFF, levels)

        // Mix slightly with wet bright wash toward paper (#F8F4EC)
        val r = (qR * 0.86f + 248f * 0.14f)
        val g = (qG * 0.86f + 244f * 0.14f)
        val b = (qB * 0.86f + 236f * 0.14f)

        // Pigment pooling at edges + subtle paper tooth
        val edgeDarken = (edges[idx] / 255f) * (0.28f + detail * 0.28f)
        val paper = (((hash2d(x, y) and 0x1F) - 16) * 0.45f)
        val factor = (1f - edgeDarken).coerceIn(0.45f, 1f)

        val fr = (r * factor + paper).roundToInt().coerceIn(0, 255)
        val fg = (g * factor + paper).roundToInt().coerceIn(0, 255)
        val fb = (b * factor + paper).roundToInt().coerceIn(0, 255)
        out[idx] = (a shl 24) or (fr shl 16) or (fg shl 8) or fb
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyOilImpasto(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    // Run painterly Kuwahara-like clustering on max 680px buffer for snappy real-time feel
    val maxWork = 680
    val scale = max(w, h).toFloat() / maxWork.toFloat()
    val workBmp =
      if (scale > 1.05f) {
        val ww = (w / scale).roundToInt().coerceAtLeast(32)
        val wh = (h / scale).roundToInt().coerceAtLeast(32)
        Bitmap.createScaledBitmap(source, ww, wh, true)
      } else {
        source
      }

    val ww = workBmp.width
    val wh = workBmp.height
    val wTotal = ww * wh
    val wPix = IntArray(wTotal)
    workBmp.getPixels(wPix, 0, ww, 0, 0, ww, wh)

    val radius = (3 + ((1f - detail) * 3f).roundToInt()).coerceIn(2, 6)
    val luma = IntArray(wTotal)
    for (i in 0 until wTotal) {
      val c = wPix[i]
      luma[i] = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
    }

    val kuwahara = IntArray(wTotal)
    for (y in 0 until wh) {
      val row = y * ww
      for (x in 0 until ww) {
        var bestVar = Float.MAX_VALUE
        var bestR = (wPix[row + x] shr 16) and 0xFF
        var bestG = (wPix[row + x] shr 8) and 0xFF
        var bestB = wPix[row + x] and 0xFF

        // Evaluate 4 overlapping quadrants
        for (q in 0 until 4) {
          val x0 = if (q == 0 || q == 2) max(0, x - radius) else x
          val x1 = if (q == 0 || q == 2) x else min(ww - 1, x + radius)
          val y0 = if (q < 2) max(0, y - radius) else y
          val y1 = if (q < 2) y else min(wh - 1, y + radius)

          var sumR = 0
          var sumG = 0
          var sumB = 0
          var sumL = 0
          var sumL2 = 0
          var cnt = 0
          var sy = y0
          while (sy <= y1) {
            val sRow = sy * ww
            var sx = x0
            while (sx <= x1) {
              val idx = sRow + sx
              val c = wPix[idx]
              val l = luma[idx]
              sumR += (c shr 16) and 0xFF
              sumG += (c shr 8) and 0xFF
              sumB += c and 0xFF
              sumL += l
              sumL2 += l * l
              cnt++
              sx += 2
            }
            sy += 2
          }
          if (cnt > 0) {
            val meanL = sumL.toFloat() / cnt
            val variance = (sumL2.toFloat() / cnt) - (meanL * meanL)
            if (variance < bestVar) {
              bestVar = variance
              bestR = (sumR / cnt).coerceIn(0, 255)
              bestG = (sumG / cnt).coerceIn(0, 255)
              bestB = (sumB / cnt).coerceIn(0, 255)
            }
          }
        }

        // Boost richness slightly and preserve diagonal impasto relief
        val dx = max(0, x - 2)
        val dy = max(0, y - 2)
        val relief = ((luma[row + x] - luma[dy * ww + dx]) * (0.25f + detail * 0.45f)).roundToInt()
        val rOut = (bestR + relief).coerceIn(0, 255)
        val gOut = (bestG + relief).coerceIn(0, 255)
        val bOut = (bestB + relief).coerceIn(0, 255)
        kuwahara[row + x] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
      }
    }

    val paintedWork = Bitmap.createBitmap(ww, wh, Bitmap.Config.ARGB_8888).apply {
      setPixels(kuwahara, 0, ww, 0, 0, ww, wh)
    }
    val upscaled =
      if (ww != w || wh != h) {
        Bitmap.createScaledBitmap(paintedWork, w, h, true)
      } else {
        paintedWork
      }

    // Restore original alpha & weave subtle canvas texture
    val srcAlpha = IntArray(w * h)
    val resPix = IntArray(w * h)
    source.getPixels(srcAlpha, 0, w, 0, 0, w, h)
    upscaled.getPixels(resPix, 0, w, 0, 0, w, h)
    for (y in 0 until h) {
      val row = y * w
      val weaveY = if ((y % 4) == 0) 4 else -2
      for (x in 0 until w) {
        val idx = row + x
        val a = (srcAlpha[idx] ushr 24) and 0xFF
        val c = resPix[idx]
        val weave = weaveY + (if ((x % 4) == 0) 4 else -2)
        val r = (((c shr 16) and 0xFF) + weave).coerceIn(0, 255)
        val g = (((c shr 8) and 0xFF) + weave).coerceIn(0, 255)
        val b = ((c and 0xFF) + weave).coerceIn(0, 255)
        resPix[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(resPix, 0, w, 0, 0, w, h)
    }
  }

  private fun applyInkWash(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val blurR = ((min(w, h) * 0.005f).roundToInt()).coerceIn(2, 10)
    val soft = ImageProcessor.fastStackBlur(source, blurR)

    val total = w * h
    val src = IntArray(total)
    val wash = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    soft.getPixels(wash, 0, w, 0, 0, w, h)
    val edges = computeSobelMagnitude(wash, w, h)

    val out = IntArray(total)
    val edgeThreshold = (55f - detail * 30f).coerceIn(15f, 70f)

    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        val idx = row + x
        val a = (src[idx] ushr 24) and 0xFF
        val wc = wash[idx]
        val luma = (((wc shr 16) and 0xFF) * 77 + ((wc shr 8) and 0xFF) * 150 + (wc and 0xFF) * 29) shr 8
        // Push highlights toward rice paper & quantize ink washes into 6 smooth levels
        val curved = ((luma / 255f).let { t -> (t * 1.18f).coerceIn(0f, 1f) } * 255f).roundToInt()
        val inkTone = quantizeChannel(curved, 6)
        val edge = edges[idx]
        val inkStroke = if (edge > edgeThreshold) ((edge - edgeThreshold) * 1.7f).coerceIn(0f, 210f) else 0f
        val tone = (inkTone - inkStroke).coerceIn(18f, 246f)
        val grain = (((hash2d(x, y) and 0x0F) - 8) * 0.7f)

        // Warm Sumi-e rice paper tint (#F4EFE2)
        val r = (tone * 0.99f + grain).roundToInt().coerceIn(14, 246)
        val g = (tone * 0.96f + grain).roundToInt().coerceIn(14, 240)
        val b = (tone * 0.90f + grain).roundToInt().coerceIn(14, 228)
        out[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyUkiyoe(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val blurR = ((min(w, h) * 0.004f).roundToInt()).coerceIn(1, 8)
    val flat = ImageProcessor.fastStackBlur(source, blurR)

    val total = w * h
    val src = IntArray(total)
    val pix = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    flat.getPixels(pix, 0, w, 0, 0, w, h)
    val edges = computeSobelMagnitude(pix, w, h)
    val lineThresh = (68f - detail * 32f).coerceIn(24f, 80f)
    val out = IntArray(total)

    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        val idx = row + x
        val a = (src[idx] ushr 24) and 0xFF
        val c = pix[idx]
        var r = quantizeChannel((c shr 16) and 0xFF, 5)
        var g = quantizeChannel((c shr 8) and 0xFF, 5)
        var b = quantizeChannel(c and 0xFF, 5)

        // Warm Edo woodblock ink grading + Prussian indigo shadow tint
        val luma = (r * 77 + g * 150 + b * 29) shr 8
        if (luma < 85) {
          r = (r * 0.72f + 22f).roundToInt()
          g = (g * 0.80f + 34f).roundToInt()
          b = (b * 0.95f + 58f).roundToInt()
        } else if (luma > 180) {
          r = (r * 0.82f + 244f * 0.18f).roundToInt()
          g = (g * 0.82f + 233f * 0.18f).roundToInt()
          b = (b * 0.82f + 206f * 0.18f).roundToInt()
        }

        // Bold woodblock calligraphy keyline
        if (edges[idx] > lineThresh) {
          val ink = ((edges[idx] - lineThresh) / 95f).coerceIn(0f, 1f)
          r = (r * (1f - ink) + 26f * ink).roundToInt()
          g = (g * (1f - ink) + 23f * ink).roundToInt()
          b = (b * (1f - ink) + 24f * ink).roundToInt()
        }

        val paper = (((hash2d(x, y) and 0x0F) - 8) * 0.5f).roundToInt()
        out[idx] = (a shl 24) or
          ((r + paper).coerceIn(0, 255) shl 16) or
          ((g + paper).coerceIn(0, 255) shl 8) or
          (b + paper).coerceIn(0, 255)
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyRisograph(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val out = IntArray(total)

    val dotPeriod = max(4f, min(w, h) * (0.015f - detail * 0.008f)).coerceIn(3.5f, 14f)
    val shiftX = max(1, (dotPeriod * 0.35f).roundToInt())
    val shiftY = max(1, (dotPeriod * 0.25f).roundToInt())

    val cosA = 0.7071f // 45 deg
    val sinA = 0.7071f
    val cosB = 0.9659f // 15 deg
    val sinB = 0.2588f

    for (y in 0 until h) {
      val row = y * w
      val sy = (y - shiftY).coerceIn(0, h - 1)
      val sRow = sy * w
      for (x in 0 until w) {
        val idx = row + x
        val a = (src[idx] ushr 24) and 0xFF
        val c1 = src[idx]
        val sx = (x + shiftX).coerceIn(0, w - 1)
        val c2 = src[sRow + sx]

        val r1 = (c1 shr 16) and 0xFF
        val g1 = (c1 shr 8) and 0xFF
        val b1 = c1 and 0xFF

        // Ink 1 (Fluorescent Coral/Pink) tracks warm/magenta tone
        val warmth = (r1 * 0.65f + (255 - b1) * 0.35f) / 255f
        val u1 = (x * cosA - y * sinA) / dotPeriod
        val v1 = (x * sinA + y * cosA) / dotPeriod
        val fx1 = (u1 - kotlin.math.floor(u1)) - 0.5f
        val fy1 = (v1 - kotlin.math.floor(v1)) - 0.5f
        val d1 = sqrt(fx1 * fx1 + fy1 * fy1)
        val inkPink = if (d1 < (1f - warmth) * 0.68f) 0.78f else 0.14f * (1f - warmth)

        // Ink 2 (Riso Cobalt Blue) tracks cool shadows with slight misregistration
        val luma2 = ((((c2 shr 16) and 0xFF) * 77 + ((c2 shr 8) and 0xFF) * 150 + (c2 and 0xFF) * 29) shr 8) / 255f
        val u2 = (x * cosB - y * sinB) / dotPeriod
        val v2 = (x * sinB + y * cosB) / dotPeriod
        val fx2 = (u2 - kotlin.math.floor(u2)) - 0.5f
        val fy2 = (v2 - kotlin.math.floor(v2)) - 0.5f
        val d2 = sqrt(fx2 * fx2 + fy2 * fy2)
        val inkBlue = if (d2 < (1f - luma2) * 0.66f) 0.85f else 0.12f * (1f - luma2)

        // Multiply inks onto warm cream Riso paper (#FBF6EA)
        val pr = 251f * (1f - inkPink * 0.04f) * (1f - inkBlue * 0.90f)
        val pg = 246f * (1f - inkPink * 0.78f) * (1f - inkBlue * 0.64f)
        val pb = 234f * (1f - inkPink * 0.38f) * (1f - inkBlue * 0.18f)

        out[idx] = (a shl 24) or
          (pr.roundToInt().coerceIn(0, 255) shl 16) or
          (pg.roundToInt().coerceIn(0, 255) shl 8) or
          pb.roundToInt().coerceIn(0, 255)
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyWoodcut(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val edges = computeSobelMagnitude(src, w, h)
    val out = IntArray(total)
    val pitch = max(3, (min(w, h) * (0.010f - detail * 0.004f)).roundToInt())

    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        val idx = row + x
        val c = src[idx]
        val a = (c ushr 24) and 0xFF
        val luma = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8

        val hatch = ((x + y) % pitch) == 0
        val edge = edges[idx] > (72 - detail * 28).roundToInt()

        val isInk =
          edge ||
            luma < 68 ||
            (luma < 148 && hatch)

        if (isInk) {
          out[idx] = (a shl 24) or (25 shl 16) or (21 shl 8) or 19
        } else {
          // Aged woodblock parchment #F2E6CD
          val grain = (((hash2d(x, y) and 0x0F) - 8) * 0.6f).roundToInt()
          out[idx] = (a shl 24) or
            ((242 + grain).coerceIn(0, 255) shl 16) or
            ((230 + grain).coerceIn(0, 255) shl 8) or
            (205 + grain).coerceIn(0, 255)
        }
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyChalkboard(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val edges = computeSobelMagnitude(src, w, h)
    val out = IntArray(total)

    val edgeBoost = 1.1f + detail * 1.1f
    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        val idx = row + x
        val c = src[idx]
        val a = (c ushr 24) and 0xFF
        val sr = (c shr 16) and 0xFF
        val sg = (c shr 8) and 0xFF
        val sb = c and 0xFF

        val dust = (((hash2d(x, y) and 0x1F) - 16) * 0.45f)
        // Pastel chalk tint derived from source hue shifted bright
        val chalkR = (sr * 0.55f + 115f).coerceIn(130f, 255f)
        val chalkG = (sg * 0.55f + 115f).coerceIn(130f, 255f)
        val chalkB = (sb * 0.55f + 115f).coerceIn(130f, 255f)

        val luma = (sr * 77 + sg * 150 + sb * 29) shr 8
        val fillWeight = if (luma > 150) ((luma - 150) / 105f) * 0.28f else 0f
        val strokeWeight = ((edges[idx] * edgeBoost) / 255f).coerceIn(0f, 1f)
        val wChalk = max(strokeWeight, fillWeight).coerceIn(0f, 1f)

        // Slate green-charcoal board (#1A2320)
        val r = (26f * (1f - wChalk) + chalkR * wChalk + dust).roundToInt().coerceIn(0, 255)
        val g = (35f * (1f - wChalk) + chalkG * wChalk + dust).roundToInt().coerceIn(0, 255)
        val b = (32f * (1f - wChalk) + chalkB * wChalk + dust).roundToInt().coerceIn(0, 255)
        out[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyBlueprint(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val edges = computeSobelMagnitude(src, w, h)
    val out = IntArray(total)

    val gridStep = max(18, (min(w, h) * 0.06f).roundToInt())
    val edgeGain = 1.15f + detail * 1.15f

    for (y in 0 until h) {
      val row = y * w
      val isMajorGridY = (y % gridStep) == 0
      for (x in 0 until w) {
        val idx = row + x
        val c = src[idx]
        val a = (c ushr 24) and 0xFF
        val luma = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8

        val isGrid = isMajorGridY || (x % gridStep) == 0
        val lineStrength = ((edges[idx] * edgeGain) / 255f).coerceIn(0f, 1f)
        val tonalWash = (luma / 255f) * 0.34f
        val gridAlpha = if (isGrid) 0.16f else 0f
        val whiteMix = max(lineStrength, max(tonalWash, gridAlpha)).coerceIn(0f, 1f)

        // Prussian architectural blueprint blue (#0A3670) -> crisp cyan-white lines (#EFF8FF)
        val r = (10f * (1f - whiteMix) + 239f * whiteMix).roundToInt().coerceIn(0, 255)
        val g = (54f * (1f - whiteMix) + 248f * whiteMix).roundToInt().coerceIn(0, 255)
        val b = (112f * (1f - whiteMix) + 255f * whiteMix).roundToInt().coerceIn(0, 255)
        out[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyCelAnime(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val blurR = ((min(w, h) * 0.003f).roundToInt()).coerceIn(1, 6)
    val smooth = ImageProcessor.fastStackBlur(source, blurR)

    val total = w * h
    val src = IntArray(total)
    val pix = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    smooth.getPixels(pix, 0, w, 0, 0, w, h)
    val edges = computeSobelMagnitude(pix, w, h)

    val out = IntArray(total)
    val levels = (4 + (detail * 3f).roundToInt()).coerceIn(4, 7)
    val outlineThresh = (74f - detail * 30f).coerceIn(28f, 84f)

    for (i in 0 until total) {
      val a = (src[i] ushr 24) and 0xFF
      val c = pix[i]
      var r = quantizeChannel((c shr 16) and 0xFF, levels)
      var g = quantizeChannel((c shr 8) and 0xFF, levels)
      var b = quantizeChannel(c and 0xFF, levels)

      // Boost cel vibrancy around luminance
      val avg = (r + g + b) / 3f
      r = (avg + (r - avg) * 1.24f).roundToInt().coerceIn(0, 255)
      g = (avg + (g - avg) * 1.24f).roundToInt().coerceIn(0, 255)
      b = (avg + (b - avg) * 1.24f).roundToInt().coerceIn(0, 255)

      if (edges[i] > outlineThresh) {
        val ink = ((edges[i] - outlineThresh) / 65f).coerceIn(0f, 1f)
        r = (r * (1f - ink) + 22f * ink).roundToInt()
        g = (g * (1f - ink) + 18f * ink).roundToInt()
        b = (b * (1f - ink) + 28f * ink).roundToInt()
      }
      out[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyPixelRpg(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val block = max(3, (min(w, h) * (0.022f - detail * 0.013f)).roundToInt()).coerceIn(3, 44)
    val src = IntArray(w * h)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val out = IntArray(w * h)

    // 4x4 Bayer ordered dithering matrix
    val bayer = intArrayOf(
      0, 8, 2, 10,
      12, 4, 14, 6,
      3, 11, 1, 9,
      15, 7, 13, 5,
    )

    var by = 0
    var rowBlock = 0
    while (by < h) {
      val bh = min(block, h - by)
      var bx = 0
      var colBlock = 0
      while (bx < w) {
        val bw = min(block, w - bx)
        var sumA = 0
        var sumR = 0
        var sumG = 0
        var sumB = 0
        val count = bw * bh
        for (dy in 0 until bh) {
          val row = (by + dy) * w + bx
          for (dx in 0 until bw) {
            val c = src[row + dx]
            sumA += (c ushr 24) and 0xFF
            sumR += (c shr 16) and 0xFF
            sumG += (c shr 8) and 0xFF
            sumB += c and 0xFF
          }
        }
        val ditherOffset = (bayer[((rowBlock and 3) shl 2) or (colBlock and 3)] - 8) * 2.2f
        val avgA = (sumA / count).coerceIn(0, 255)
        val qr = quantizeChannel(((sumR / count) + ditherOffset).roundToInt().coerceIn(0, 255), 6)
        val qg = quantizeChannel(((sumG / count) + ditherOffset).roundToInt().coerceIn(0, 255), 6)
        val qb = quantizeChannel(((sumB / count) + ditherOffset).roundToInt().coerceIn(0, 255), 5)

        val blockColor = (avgA shl 24) or (qr shl 16) or (qg shl 8) or qb
        for (dy in 0 until bh) {
          val row = (by + dy) * w + bx
          for (dx in 0 until bw) {
            // Crisp dark grid hairline on right/bottom border of large pixel blocks
            val isGridEdge = block >= 6 && (dx == bw - 1 || dy == bh - 1)
            out[row + dx] =
              if (isGridEdge) {
                (avgA shl 24) or
                  (((qr * 0.86f).roundToInt()) shl 16) or
                  (((qg * 0.86f).roundToInt()) shl 8) or
                  (qb * 0.86f).roundToInt()
              } else {
                blockColor
              }
          }
        }
        bx += block
        colBlock++
      }
      by += block
      rowBlock++
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyStainedGlass(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)

    val cellSize = max(8, (min(w, h) * (0.048f - detail * 0.025f)).roundToInt())
    val cols = (w + cellSize - 1) / cellSize
    val rows = (h + cellSize - 1) / cellSize
    val cellCount = cols * rows

    val seedX = FloatArray(cellCount)
    val seedY = FloatArray(cellCount)
    for (cy in 0 until rows) {
      for (cx in 0 until cols) {
        val id = cy * cols + cx
        val hVal = hash2d(cx * 31 + 7, cy * 47 + 13)
        val jx = ((hVal and 0xFF) / 255f) * 0.72f + 0.14f
        val jy = (((hVal ushr 8) and 0xFF) / 255f) * 0.72f + 0.14f
        seedX[id] = (cx + jx) * cellSize
        seedY[id] = (cy + jy) * cellSize
      }
    }

    val ownerCell = IntArray(total)
    val edgeFlag = BooleanArray(total)
    val sumR = LongArray(cellCount)
    val sumG = LongArray(cellCount)
    val sumB = LongArray(cellCount)
    val cnt = IntArray(cellCount)

    val groutWidth = max(1.3f, cellSize * 0.11f)

    for (y in 0 until h) {
      val gy = min(rows - 1, y / cellSize)
      val row = y * w
      for (x in 0 until w) {
        val gx = min(cols - 1, x / cellSize)
        var bestId = gy * cols + gx
        var d1 = Float.MAX_VALUE
        var d2 = Float.MAX_VALUE

        val nyStart = max(0, gy - 1)
        val nyEnd = min(rows - 1, gy + 1)
        val nxStart = max(0, gx - 1)
        val nxEnd = min(cols - 1, gx + 1)

        for (ny in nyStart..nyEnd) {
          for (nx in nxStart..nxEnd) {
            val cid = ny * cols + nx
            val dx = x - seedX[cid]
            val dy = y - seedY[cid]
            val distSq = dx * dx + dy * dy
            if (distSq < d1) {
              d2 = d1
              d1 = distSq
              bestId = cid
            } else if (distSq < d2) {
              d2 = distSq
            }
          }
        }

        val idx = row + x
        ownerCell[idx] = bestId
        val borderGap = sqrt(d2) - sqrt(d1)
        edgeFlag[idx] = borderGap < groutWidth

        val c = src[idx]
        sumR[bestId] += (c shr 16) and 0xFF
        sumG[bestId] += (c shr 8) and 0xFF
        sumB[bestId] += c and 0xFF
        cnt[bestId]++
      }
    }

    val cellColor = IntArray(cellCount)
    for (id in 0 until cellCount) {
      val n = cnt[id].coerceAtLeast(1)
      var r = (sumR[id] / n).toFloat()
      var g = (sumG[id] / n).toFloat()
      var b = (sumB[id] / n).toFloat()
      // Jewel-tone stained glass saturation boost
      val avg = (r + g + b) / 3f
      r = (avg + (r - avg) * 1.32f).coerceIn(0f, 255f)
      g = (avg + (g - avg) * 1.32f).coerceIn(0f, 255f)
      b = (avg + (b - avg) * 1.32f).coerceIn(0f, 255f)
      cellColor[id] = (r.roundToInt() shl 16) or (g.roundToInt() shl 8) or b.roundToInt()
    }

    val out = IntArray(total)
    for (i in 0 until total) {
      val a = (src[i] ushr 24) and 0xFF
      if (edgeFlag[i]) {
        // Lead came frame (#17151C)
        out[i] = (a shl 24) or (23 shl 16) or (21 shl 8) or 28
      } else {
        out[i] = (a shl 24) or cellColor[ownerCell[i]]
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun applyNewsreel1920(source: Bitmap, detail: Float): Bitmap {
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val out = IntArray(total)

    val halfW = w / 2f
    val halfH = h / 2f
    val invMaxR = 1f / max(1f, sqrt(halfW * halfW + halfH * halfH))
    val scratchDensity = (0.015f + detail * 0.03f)

    // Precompute vertical celluloid scratch columns
    val scratchDelta = IntArray(w)
    for (x in 0 until w) {
      val colHash = hash2d(x, 1920)
      if ((colHash and 0xFF) < (scratchDensity * 255f).roundToInt()) {
        scratchDelta[x] = if ((colHash and 0x100) == 0) 48 else -46
      }
    }

    for (y in 0 until h) {
      val row = y * w
      val dy = (y - halfH) * invMaxR
      for (x in 0 until w) {
        val idx = row + x
        val c = src[idx]
        val a = (c ushr 24) and 0xFF
        val luma = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8

        // Silent-era orthochromatic contrast + lifted blacks
        val norm = luma / 255f
        val contrast = ((norm - 0.5f) * 1.28f + 0.5f).coerceIn(0.06f, 0.96f)
        val dx = (x - halfW) * invMaxR
        val radial = sqrt(dx * dx + dy * dy)
        val vig = (1f - (radial * radial * 0.52f)).coerceIn(0.42f, 1f)

        val grain = ((hash2d(x, y) and 0x1F) - 16) * (0.7f + detail * 0.7f)
        val scratch = scratchDelta[x]
        val base = contrast * 255f * vig + grain + scratch

        // Warm silver-nitrate sepia tint
        val r = (base * 1.04f).roundToInt().coerceIn(0, 255)
        val g = (base * 0.96f).roundToInt().coerceIn(0, 255)
        val b = (base * 0.80f).roundToInt().coerceIn(0, 255)
        out[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
      }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun blendBitmaps(base: Bitmap, stylized: Bitmap, alpha: Float): Bitmap {
    val w = base.width
    val h = base.height
    val total = w * h
    val aPix = IntArray(total)
    val bPix = IntArray(total)
    base.getPixels(aPix, 0, w, 0, 0, w, h)
    stylized.getPixels(bPix, 0, w, 0, 0, w, h)

    val t = alpha.coerceIn(0f, 1f)
    val inv = 1f - t
    val out = IntArray(total)
    for (i in 0 until total) {
      val ca = aPix[i]
      val cb = bPix[i]
      val alphaChannel = (ca ushr 24) and 0xFF
      val r = (((ca shr 16) and 0xFF) * inv + ((cb shr 16) and 0xFF) * t).roundToInt().coerceIn(0, 255)
      val g = (((ca shr 8) and 0xFF) * inv + ((cb shr 8) and 0xFF) * t).roundToInt().coerceIn(0, 255)
      val b = ((ca and 0xFF) * inv + (cb and 0xFF) * t).roundToInt().coerceIn(0, 255)
      out[i] = (alphaChannel shl 24) or (r shl 16) or (g shl 8) or b
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      setPixels(out, 0, w, 0, 0, w, h)
    }
  }

  private fun computeSobelMagnitude(pixels: IntArray, w: Int, h: Int): IntArray {
    val total = w * h
    val luma = IntArray(total)
    for (i in 0 until total) {
      val c = pixels[i]
      luma[i] = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
    }

    val mag = IntArray(total)
    for (y in 1 until h - 1) {
      val rowUp = (y - 1) * w
      val rowMid = y * w
      val rowDn = (y + 1) * w
      for (x in 1 until w - 1) {
        val tl = luma[rowUp + x - 1]
        val tc = luma[rowUp + x]
        val tr = luma[rowUp + x + 1]
        val ml = luma[rowMid + x - 1]
        val mr = luma[rowMid + x + 1]
        val bl = luma[rowDn + x - 1]
        val bc = luma[rowDn + x]
        val br = luma[rowDn + x + 1]

        val gx = -tl + tr - 2 * ml + 2 * mr - bl + br
        val gy = -tl - 2 * tc - tr + bl + 2 * bc + br
        val g = (abs(gx) + abs(gy)) shr 1
        mag[rowMid + x] = g.coerceIn(0, 255)
      }
    }
    return mag
  }

  private fun quantizeChannel(v: Int, levels: Int): Int {
    if (levels <= 1) return v
    val step = 255f / (levels - 1)
    return ((v / step).roundToInt() * step).roundToInt().coerceIn(0, 255)
  }

  private fun hash2d(x: Int, y: Int): Int {
    var h = x * 374761393 + y * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    return h xor (h ushr 16)
  }
}
