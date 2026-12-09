package com.example.editor.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.core.content.res.ResourcesCompat
import com.example.editor.model.Adjustments
import com.example.editor.model.BackgroundMode
import com.example.editor.model.DrawStroke
import com.example.editor.model.EditorSnapshot
import com.example.editor.model.FrameState
import com.example.editor.model.PhotoFilter
import com.example.editor.model.PhotoFrameStyle
import com.example.editor.model.PolishArtEffect
import com.example.editor.model.TextBoxStyle
import com.example.editor.model.TransformState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ImageProcessor {

  private const val PREVIEW_MAX_EDGE = 1600
  private const val EXPORT_MAX_EDGE = 3840
  private const val THUMB_SIZE = 120

  suspend fun decodeSampleBitmap(
    context: Context,
    @DrawableRes resId: Int,
    maxEdge: Int = PREVIEW_MAX_EDGE,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeResource(context.resources, resId, bounds)
      val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
      val opts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      val decoded = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return@withContext null
      scaleDownIfNeeded(decoded, maxEdge)
    }

  suspend fun decodeUriBitmap(
    context: Context,
    uri: Uri,
    maxEdge: Int = PREVIEW_MAX_EDGE,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      val resolver = context.contentResolver
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
      }
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

      val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
      val opts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      val decoded =
        resolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, opts)
        } ?: return@withContext null

      val orientation =
        resolver.openInputStream(uri)?.use { exifStream ->
          runCatching {
            ExifInterface(exifStream).getAttributeInt(
              ExifInterface.TAG_ORIENTATION,
              ExifInterface.ORIENTATION_NORMAL,
            )
          }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

      val oriented = applyExifOrientation(decoded, orientation)
      scaleDownIfNeeded(oriented, maxEdge)
    }

  suspend fun decodeFullResForExport(
    context: Context,
    uri: Uri?,
    @DrawableRes sampleResId: Int?,
  ): Bitmap? =
    when {
      uri != null -> decodeUriBitmap(context, uri, EXPORT_MAX_EDGE)
      sampleResId != null -> decodeSampleBitmap(context, sampleResId, EXPORT_MAX_EDGE)
      else -> null
    }

  suspend fun generateFilterThumbnails(source: Bitmap): Map<PhotoFilter, Bitmap> =
    withContext(Dispatchers.Default) {
      val minSide = min(source.width, source.height).coerceAtLeast(1)
      val srcLeft = (source.width - minSide) / 2
      val srcTop = (source.height - minSide) / 2
      val baseThumb = Bitmap.createBitmap(THUMB_SIZE, THUMB_SIZE, Bitmap.Config.ARGB_8888)
      val baseCanvas = Canvas(baseThumb)
      baseCanvas.drawBitmap(
        source,
        Rect(srcLeft, srcTop, srcLeft + minSide, srcTop + minSide),
        Rect(0, 0, THUMB_SIZE, THUMB_SIZE),
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
      )

      val result = LinkedHashMap<PhotoFilter, Bitmap>(PhotoFilter.entries.size)
      for (filter in PhotoFilter.entries) {
        if (filter == PhotoFilter.ORIGINAL) {
          result[filter] = baseThumb
        } else {
          val filtered = Bitmap.createBitmap(THUMB_SIZE, THUMB_SIZE, Bitmap.Config.ARGB_8888)
          val canvas = Canvas(filtered)
          val paint =
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
              colorFilter =
                ColorMatrixColorFilter(
                  ColorMatrixBuilder.buildAndroidColorMatrix(
                    filter = filter,
                    adjustments = Adjustments(),
                  )
                )
            }
          canvas.drawBitmap(baseThumb, 0f, 0f, paint)
          result[filter] = filtered
        }
      }
      result
    }

  suspend fun computeAutoEnhance(bitmap: Bitmap): Adjustments =
    withContext(Dispatchers.Default) {
      val w = bitmap.width
      val h = bitmap.height
      val total = w * h
      val pixels = IntArray(total)
      bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

      val lumaHist = IntArray(256)
      var sumR = 0L
      var sumG = 0L
      var sumB = 0L
      var satSum = 0f
      var sampleCount = 0

      val step = max(1, total / 16000)
      var idx = 0
      while (idx < total) {
        val c = pixels[idx]
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val luma = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
        lumaHist[luma]++
        sumR += r
        sumG += g
        sumB += b
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        if (maxC > 0) {
          satSum += (maxC - minC).toFloat() / maxC.toFloat()
        }
        sampleCount++
        idx += step
      }

      if (sampleCount == 0) return@withContext Adjustments()

      var p05 = 0
      var p50 = 128
      var p95 = 255
      var acc = 0
      val t05 = (sampleCount * 0.05f).roundToInt()
      val t50 = (sampleCount * 0.50f).roundToInt()
      val t95 = (sampleCount * 0.95f).roundToInt()
      var found05 = false
      var found50 = false
      for (i in 0..255) {
        acc += lumaHist[i]
        if (!found05 && acc >= t05) {
          p05 = i
          found05 = true
        }
        if (!found50 && acc >= t50) {
          p50 = i
          found50 = true
        }
        if (acc >= t95) {
          p95 = i
          break
        }
      }

      val dynamicRange = (p95 - p05).coerceAtLeast(1)
      val contrastBoost = ((195f - dynamicRange) * 0.28f).coerceIn(4f, 34f)
      val brightnessAdjust = ((124f - p50) * 0.36f).coerceIn(-24f, 28f)
      val avgSat = satSum / sampleCount.toFloat()
      val saturationBoost = ((0.42f - avgSat) * 45f).coerceIn(4f, 22f)
      val avgR = sumR.toFloat() / sampleCount
      val avgB = sumB.toFloat() / sampleCount
      val warmthAdjust = ((avgB - avgR) * 0.14f).coerceIn(-12f, 14f)

      Adjustments(
        brightness = brightnessAdjust.roundToInt().toFloat(),
        contrast = contrastBoost.roundToInt().toFloat(),
        saturation = saturationBoost.roundToInt().toFloat(),
        warmth = warmthAdjust.roundToInt().toFloat(),
        sharpen = 16f,
      )
    }

  suspend fun applyTransform(
    source: Bitmap,
    transform: TransformState,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      val turns = ((transform.rotationQuarterTurns % 4) + 4) % 4
      val oriented =
        if (turns == 0 && !transform.flipHorizontal && !transform.flipVertical) {
          source
        } else {
          val matrix = Matrix().apply {
            if (turns != 0) postRotate(turns * 90f)
            if (transform.flipHorizontal || transform.flipVertical) {
              postScale(
                if (transform.flipHorizontal) -1f else 1f,
                if (transform.flipVertical) -1f else 1f,
              )
            }
          }
          Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }

      val crop = transform.cropRect
      if (crop.isFull) return@withContext oriented

      val x = (crop.left * oriented.width).roundToInt().coerceIn(0, oriented.width - 1)
      val y = (crop.top * oriented.height).roundToInt().coerceIn(0, oriented.height - 1)
      val w = (crop.width * oriented.width).roundToInt().coerceIn(1, oriented.width - x)
      val h = (crop.height * oriented.height).roundToInt().coerceIn(1, oriented.height - y)
      Bitmap.createBitmap(oriented, x, y, w, h)
    }

  suspend fun processPixelEffects(
    base: Bitmap,
    snapshot: EditorSnapshot,
    cachedMask: SegmentationMask?,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      var current = base

      val needsMask =
        snapshot.backgroundCutout.isActive ||
          (snapshot.motionBlur.isActive && snapshot.motionBlur.backgroundOnly) ||
          (snapshot.polishEffects.isArtActive && snapshot.polishEffects.needsSegmentationMask)

      val mask =
        if (needsMask) {
          cachedMask ?: BackgroundRemover.segmentSubject(base)
        } else {
          null
        }

      // 1. Motion Blur (either whole image or background-only using mask)
      if (snapshot.motionBlur.isActive) {
        val blurredBg =
          MotionBlurEngine.applyMotionBlur(
            source = current,
            mode = snapshot.motionBlur.mode,
            intensity = snapshot.motionBlur.intensity,
            angleDegrees = snapshot.motionBlur.angleDegrees,
          )
        current =
          if (snapshot.motionBlur.backgroundOnly && mask != null) {
            BackgroundRemover.compositeWithMask(
              source = current,
              mask = mask,
              mode = BackgroundMode.BOKEH_BLUR,
              sensitivity = snapshot.backgroundCutout.sensitivity,
              feather = snapshot.backgroundCutout.feather,
              blurRadius = snapshot.backgroundCutout.blurRadius.roundToInt(),
              invertMask = snapshot.backgroundCutout.invertMask,
              customBackground = blurredBg,
            )
          } else {
            blurredBg
          }
      }

      // 2. Background Removal / Blur Replacement
      if (snapshot.backgroundCutout.isActive && mask != null) {
        val alreadyMotionComposited =
          snapshot.motionBlur.isActive &&
            snapshot.motionBlur.backgroundOnly &&
            snapshot.backgroundCutout.mode == BackgroundMode.BOKEH_BLUR
        if (!alreadyMotionComposited) {
          current =
            BackgroundRemover.compositeWithMask(
              source = current,
              mask = mask,
              mode = snapshot.backgroundCutout.mode,
              sensitivity = snapshot.backgroundCutout.sensitivity,
              feather = snapshot.backgroundCutout.feather,
              blurRadius = snapshot.backgroundCutout.blurRadius.roundToInt(),
              invertMask = snapshot.backgroundCutout.invertMask,
            )
        }
      }

      // 3. Polish Neon Halo / Drip (subject-aware art effects)
      if (snapshot.polishEffects.isArtActive && snapshot.polishEffects.needsSegmentationMask) {
        current =
          PolishEffectsEngine.applyArtEffect(
            source = current,
            effect = snapshot.polishEffects.artEffect,
            intensity = snapshot.polishEffects.artIntensity,
            accentColorArgb = snapshot.polishEffects.artAccentColorArgb,
            mask = mask,
          )
      }

      // 4. HSL Per-Color Tuning
      if (snapshot.hsl.isActive) {
        current = PolishEffectsEngine.applyHsl(current, snapshot.hsl)
      }

      // 5. Color Splash
      if (snapshot.polishEffects.isSplashActive) {
        current =
          PolishEffectsEngine.applyColorSplash(
            source = current,
            target = snapshot.polishEffects.splashTarget,
            tolerance = snapshot.polishEffects.splashTolerance,
          )
      }

      // 6. Optical Art Effects (Glitch RGB / Light Leak)
      if (snapshot.polishEffects.isArtActive && !snapshot.polishEffects.needsSegmentationMask) {
        current =
          PolishEffectsEngine.applyArtEffect(
            source = current,
            effect = snapshot.polishEffects.artEffect,
            intensity = snapshot.polishEffects.artIntensity,
            accentColorArgb = snapshot.polishEffects.artAccentColorArgb,
            mask = null,
          )
      }

      // 7. Mirror Effect
      if (snapshot.polishEffects.isMirrorActive) {
        current = PolishEffectsEngine.applyMirror(current, snapshot.polishEffects.mirrorMode)
      }

      // 8. Lemo Opuscar Artistic Style Engine
      if (snapshot.opuscar.isActive) {
        current = OpuscarStyleEngine.applyOpuscar(current, snapshot.opuscar)
      }

      // 9. Mosaic Pixelation
      if (snapshot.polishEffects.isMosaicActive) {
        current = PolishEffectsEngine.applyMosaic(current, snapshot.polishEffects.mosaicIntensity)
      }

      // 9. Sharpen
      if (snapshot.adjustments.sharpen > 0.5f) {
        current = applySharpen(current, snapshot.adjustments.sharpen)
      }

      // 10. Standard Blur
      if (snapshot.adjustments.blur > 0.5f) {
        current = fastStackBlur(current, snapshot.adjustments.blur.roundToInt().coerceIn(1, 25))
      }

      // 11. Film Grain
      if (snapshot.adjustments.grain > 0.5f) {
        current = applyFilmGrain(current, snapshot.adjustments.grain)
      }

      current
    }

  suspend fun renderEditedBitmap(
    context: Context,
    source: Bitmap,
    snapshot: EditorSnapshot,
  ): Bitmap =
    withContext(Dispatchers.Default) {
      val transformed = applyTransform(source, snapshot.transform)
      val workingBase = processPixelEffects(transformed, snapshot, cachedMask = null)

      val imgW = workingBase.width
      val imgH = workingBase.height
      val contentBitmap = Bitmap.createBitmap(imgW, imgH, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(contentBitmap)

      // 1. Base photo with ColorMatrix (filter + intensity + adjustments)
      val basePaint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
          colorFilter =
            ColorMatrixColorFilter(
              ColorMatrixBuilder.buildAndroidColorMatrix(
                filter = snapshot.filter,
                adjustments = snapshot.adjustments,
                filterIntensity = snapshot.filterIntensity,
              )
            )
        }
      canvas.drawBitmap(workingBase, 0f, 0f, basePaint)

      // 2. Vignette radial darkening
      if (snapshot.adjustments.vignette > 0f) {
        val strength = (snapshot.adjustments.vignette / 100f).coerceIn(0f, 1f)
        val cx = imgW / 2f
        val cy = imgH / 2f
        val radius = max(imgW, imgH) * 0.72f
        val edgeAlpha = (strength * 205).roundToInt().coerceIn(0, 220)
        val vignettePaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
              RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(edgeAlpha, 0, 0, 0)),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
              )
          }
        canvas.drawRect(0f, 0f, imgW.toFloat(), imgH.toFloat(), vignettePaint)
      }

      // 3. Freehand strokes on isolated layer
      if (snapshot.strokes.isNotEmpty()) {
        val strokeLayer = Bitmap.createBitmap(imgW, imgH, Bitmap.Config.ARGB_8888)
        val strokeCanvas = Canvas(strokeLayer)
        val minDim = min(imgW, imgH).toFloat()
        for (stroke in snapshot.strokes) {
          drawStrokeOnCanvas(strokeCanvas, stroke, imgW.toFloat(), imgH.toFloat(), minDim)
        }
        canvas.drawBitmap(strokeLayer, 0f, 0f, null)
        strokeLayer.recycle()
      }

      // 4. Stickers / Studio stamps
      val minDim = min(imgW, imgH).toFloat()
      val typefaceCache = HashMap<Int, Typeface>()
      fun fontForRes(resId: Int): Typeface =
        typefaceCache.getOrPut(resId) {
          runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        }

      for (sticker in snapshot.stickerOverlays) {
        val cx = sticker.x * imgW
        val cy = sticker.y * imgH
        val alphaInt = (sticker.opacity.coerceIn(0.2f, 1f) * 255).roundToInt()

        canvas.save()
        canvas.translate(cx, cy)
        if (sticker.rotationDeg != 0f) {
          canvas.rotate(sticker.rotationDeg)
        }
        if (sticker.flipHorizontal) {
          canvas.scale(-1f, 1f)
        }

        val customPath = sticker.customImagePath
        if (customPath != null) {
          val customBmp = CustomStickerStore.getOrDecodeBitmap(customPath)
          if (customBmp != null) {
            val targetMax = minDim * 0.24f * sticker.scale
            val fitScale = targetMax / max(customBmp.width, customBmp.height).coerceAtLeast(1).toFloat()
            val drawW = customBmp.width * fitScale
            val drawH = customBmp.height * fitScale
            val bmpPaint =
              Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = alphaInt
              }
            canvas.drawBitmap(
              customBmp,
              null,
              RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f),
              bmpPaint,
            )
          }
          canvas.restore()
          continue
        }

        val textSize = minDim * 0.07f * sticker.scale
        val isBadge = sticker.symbol.length > 1
        val paint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sticker.colorArgb.toInt()
            alpha = alphaInt
            this.textSize = if (isBadge) textSize * 0.52f else textSize
            textAlign = Paint.Align.CENTER
            typeface =
              if (isBadge) {
                Typeface.create(fontForRes(com.example.R.font.jetbrains_mono), Typeface.BOLD)
              } else {
                fontForRes(com.example.R.font.plus_jakarta_sans)
              }
          }
        if (isBadge) {
          val bounds = Rect()
          paint.getTextBounds(sticker.symbol, 0, sticker.symbol.length, bounds)
          val padX = textSize * 0.28f
          val padY = textSize * 0.18f
          val boxRect =
            RectF(
              -bounds.width() / 2f - padX,
              -bounds.height() / 2f - padY,
              bounds.width() / 2f + padX,
              bounds.height() / 2f + padY,
            )
          val bgPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
              color = Color.argb((alphaInt * 0.75f).roundToInt(), 14, 16, 21)
              style = Paint.Style.FILL
            }
          val borderPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
              color = sticker.colorArgb.toInt()
              alpha = alphaInt
              style = Paint.Style.STROKE
              strokeWidth = max(2f, minDim * 0.004f)
            }
          val radius = textSize * 0.22f
          canvas.drawRoundRect(boxRect, radius, radius, bgPaint)
          canvas.drawRoundRect(boxRect, radius, radius, borderPaint)
        }
        val fm = paint.fontMetrics
        val baselineY = -(fm.ascent + fm.descent) / 2f
        canvas.drawText(sticker.symbol, 0f, baselineY, paint)
        canvas.restore()
      }

      // 5. Text overlays with custom Google Font, BoxStyle, rotation, and opacity
      for (overlay in snapshot.textOverlays) {
        val cx = overlay.x * imgW
        val cy = overlay.y * imgH
        val fontSize = minDim * 0.068f * overlay.scale
        val alphaInt = (overlay.opacity.coerceIn(0.2f, 1f) * 255).roundToInt()
        val tf = Typeface.create(fontForRes(overlay.fontStyle.fontResId), Typeface.BOLD)

        val textPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = overlay.colorArgb.toInt()
            alpha = alphaInt
            textSize = fontSize
            textAlign = Paint.Align.CENTER
            typeface = tf
            letterSpacing = overlay.fontStyle.letterSpacingEm
            if (overlay.boxStyle == TextBoxStyle.SHADOW) {
              setShadowLayer(fontSize * 0.16f, 0f, fontSize * 0.07f, Color.argb((alphaInt * 0.78f).roundToInt(), 0, 0, 0))
            }
          }

        val textBounds = Rect()
        textPaint.getTextBounds(overlay.text, 0, overlay.text.length, textBounds)
        val fm = textPaint.fontMetrics
        val baselineY = cy - (fm.ascent + fm.descent) / 2f

        canvas.save()
        if (overlay.rotationDeg != 0f) {
          canvas.rotate(overlay.rotationDeg, cx, cy)
        }

        when (overlay.boxStyle) {
          TextBoxStyle.PILL -> {
            val padX = fontSize * 0.45f
            val padY = fontSize * 0.28f
            val rect =
              RectF(
                cx - textBounds.width() / 2f - padX,
                cy - textBounds.height() / 2f - padY,
                cx + textBounds.width() / 2f + padX,
                cy + textBounds.height() / 2f + padY,
              )
            val pillPaint =
              Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alphaInt * 0.76f).roundToInt(), 16, 18, 24)
              }
            canvas.drawRoundRect(rect, fontSize * 0.46f, fontSize * 0.46f, pillPaint)
          }
          TextBoxStyle.CARD -> {
            val padX = fontSize * 0.48f
            val padY = fontSize * 0.30f
            val rect =
              RectF(
                cx - textBounds.width() / 2f - padX,
                cy - textBounds.height() / 2f - padY,
                cx + textBounds.width() / 2f + padX,
                cy + textBounds.height() / 2f + padY,
              )
            val cardPaint =
              Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alphaInt * 0.45f).roundToInt(), 245, 158, 11)
              }
            val borderPaint =
              Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alphaInt, 245, 158, 11)
                style = Paint.Style.STROKE
                strokeWidth = max(2f, fontSize * 0.06f)
              }
            canvas.drawRoundRect(rect, fontSize * 0.22f, fontSize * 0.22f, cardPaint)
            canvas.drawRoundRect(rect, fontSize * 0.22f, fontSize * 0.22f, borderPaint)
          }
          TextBoxStyle.OUTLINE -> {
            val strokePaint =
              Paint(textPaint).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeWidth = max(3f, fontSize * 0.14f)
                color = Color.argb(alphaInt, 12, 14, 19)
              }
            canvas.drawText(overlay.text, cx, baselineY, strokePaint)
          }
          TextBoxStyle.SHADOW -> Unit
        }

        canvas.drawText(overlay.text, cx, baselineY, textPaint)
        canvas.restore()
      }

      // 6. Optional Studio Frame around the exported composition
      if (snapshot.frame.isActive) {
        return@withContext applyFrameToBitmap(contentBitmap, snapshot.frame)
      }

      contentBitmap
    }

  private fun applyFrameToBitmap(source: Bitmap, frame: FrameState): Bitmap {
    val w = source.width
    val h = source.height
    val minDim = min(w, h).toFloat()
    val border = (minDim * (0.025f + frame.thickness * 0.065f)).roundToInt().coerceAtLeast(12)
    val bottomExtra =
      if (frame.style == PhotoFrameStyle.POLAROID) {
        (border * 2.4f).roundToInt()
      } else {
        border
      }

    val outW = w + border * 2
    val outH = h + border + bottomExtra
    val framed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(framed)

    val bgColor =
      when (frame.style) {
        PhotoFrameStyle.MINIMAL_WHITE, PhotoFrameStyle.POLAROID -> Color.rgb(248, 247, 244)
        PhotoFrameStyle.OBSIDIAN, PhotoFrameStyle.FILM_35MM, PhotoFrameStyle.GOLD_LINE ->
          Color.rgb(14, 16, 21)
        PhotoFrameStyle.NONE -> Color.TRANSPARENT
      }
    canvas.drawColor(bgColor)
    canvas.drawBitmap(source, border.toFloat(), border.toFloat(), null)

    when (frame.style) {
      PhotoFrameStyle.GOLD_LINE -> {
        val linePaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 158, 11)
            style = Paint.Style.STROKE
            strokeWidth = max(3f, border * 0.10f)
          }
        val inset = border * 0.45f
        canvas.drawRect(inset, inset, outW - inset, outH - inset, linePaint)
      }
      PhotoFrameStyle.FILM_35MM -> {
        val holePaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 38, 48)
          }
        val holeW = border * 0.52f
        val holeH = border * 0.34f
        val step = holeW * 1.75f
        var x = border * 0.7f
        while (x < outW - border * 0.7f) {
          canvas.drawRoundRect(
            RectF(x, border * 0.28f, x + holeW, border * 0.28f + holeH),
            holeH * 0.25f,
            holeH * 0.25f,
            holePaint,
          )
          canvas.drawRoundRect(
            RectF(x, outH - border * 0.28f - holeH, x + holeW, outH - border * 0.28f),
            holeH * 0.25f,
            holeH * 0.25f,
            holePaint,
          )
          x += step
        }
      }
      else -> Unit
    }

    return framed
  }

  private fun applySharpen(source: Bitmap, amount: Float): Bitmap {
    val strength = (amount / 100f) * 1.35f
    if (strength <= 0.01f) return source
    val w = source.width
    val h = source.height
    val total = w * h
    val src = IntArray(total)
    source.getPixels(src, 0, w, 0, 0, w, h)
    val dst = IntArray(total)

    val centerW = 1f + 4f * strength
    val sideW = -strength

    for (py in 0 until h) {
      val yUp = max(0, py - 1)
      val yDn = min(h - 1, py + 1)
      val row = py * w
      for (px in 0 until w) {
        val xLt = max(0, px - 1)
        val xRt = min(w - 1, px + 1)
        val c = src[row + px]
        val up = src[yUp * w + px]
        val dn = src[yDn * w + px]
        val lt = src[row + xLt]
        val rt = src[row + xRt]

        val a = (c ushr 24) and 0xFF
        val r =
          (((c shr 16) and 0xFF) * centerW +
            (((up shr 16) and 0xFF) + ((dn shr 16) and 0xFF) + ((lt shr 16) and 0xFF) + ((rt shr 16) and 0xFF)) * sideW)
            .roundToInt()
            .coerceIn(0, 255)
        val g =
          (((c shr 8) and 0xFF) * centerW +
            (((up shr 8) and 0xFF) + ((dn shr 8) and 0xFF) + ((lt shr 8) and 0xFF) + ((rt shr 8) and 0xFF)) * sideW)
            .roundToInt()
            .coerceIn(0, 255)
        val b =
          ((c and 0xFF) * centerW +
            ((up and 0xFF) + (dn and 0xFF) + (lt and 0xFF) + (rt and 0xFF)) * sideW)
            .roundToInt()
            .coerceIn(0, 255)

        dst[row + px] = (a shl 24) or (r shl 16) or (g shl 8) or b
      }
    }

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(dst, 0, w, 0, 0, w, h)
    return out
  }

  private fun applyFilmGrain(source: Bitmap, amount: Float): Bitmap {
    val maxNoise = ((amount / 100f) * 34f).roundToInt()
    if (maxNoise < 1) return source
    val w = source.width
    val h = source.height
    val total = w * h
    val pixels = IntArray(total)
    source.getPixels(pixels, 0, w, 0, 0, w, h)

    val span = maxNoise * 2 + 1
    for (i in 0 until total) {
      val c = pixels[i]
      // Fast deterministic hash for crisp organic film grain
      var hash = i * 747796405 + 289133645
      hash = ((hash ushr ((hash ushr 28) + 4)) xor hash) * 277803737
      hash = (hash ushr 22) xor hash
      val noise = (abs(hash) % span) - maxNoise

      val a = (c ushr 24) and 0xFF
      val r = (((c shr 16) and 0xFF) + noise).coerceIn(0, 255)
      val g = (((c shr 8) and 0xFF) + noise).coerceIn(0, 255)
      val b = ((c and 0xFF) + noise).coerceIn(0, 255)
      pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
  }

  private fun drawStrokeOnCanvas(
    canvas: Canvas,
    stroke: DrawStroke,
    width: Float,
    height: Float,
    minDim: Float,
  ) {
    if (stroke.points.isEmpty()) return
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = (stroke.strokeWidthFraction * minDim).coerceAtLeast(2f)
        if (stroke.isEraser) {
          xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        } else {
          color = stroke.colorArgb.toInt()
        }
      }

    if (stroke.points.size == 1) {
      val pt = stroke.points.first()
      paint.style = Paint.Style.FILL
      canvas.drawCircle(pt.x * width, pt.y * height, paint.strokeWidth / 2f, paint)
      return
    }

    val path = Path()
    val first = stroke.points.first()
    var prevX = first.x * width
    var prevY = first.y * height
    path.moveTo(prevX, prevY)
    for (i in 1 until stroke.points.size) {
      val pt = stroke.points[i]
      val cx = pt.x * width
      val cy = pt.y * height
      val midX = (prevX + cx) / 2f
      val midY = (prevY + cy) / 2f
      path.quadTo(prevX, prevY, midX, midY)
      prevX = cx
      prevY = cy
    }
    path.lineTo(prevX, prevY)
    canvas.drawPath(path, paint)
  }

  /** Fast pure-Kotlin StackBlur algorithm (works identically on API 24+ for preview & export). */
  fun fastStackBlur(source: Bitmap, radius: Int): Bitmap {
    if (radius < 1) return source
    val bitmap = source.copy(Bitmap.Config.ARGB_8888, true)
    val w = bitmap.width
    val h = bitmap.height
    val pix = IntArray(w * h)
    bitmap.getPixels(pix, 0, w, 0, 0, w, h)

    val wm = w - 1
    val hm = h - 1
    val wh = w * h
    val div = radius + radius + 1

    val r = IntArray(wh)
    val g = IntArray(wh)
    val b = IntArray(wh)
    var rsum: Int
    var gsum: Int
    var bsum: Int
    var x: Int
    var y: Int
    var i: Int
    var p: Int
    var yp: Int
    var yi: Int
    var yw: Int
    val vmin = IntArray(max(w, h))

    var divsum = (div + 1) shr 1
    divsum *= divsum
    val dv = IntArray(256 * divsum)
    i = 0
    while (i < 256 * divsum) {
      dv[i] = i / divsum
      i++
    }

    yi = 0
    yw = 0

    val stack = Array(div) { IntArray(3) }
    var stackpointer: Int
    var stackstart: Int
    var sir: IntArray
    var rbs: Int
    val r1 = radius + 1
    var routsum: Int
    var goutsum: Int
    var boutsum: Int
    var rinsum: Int
    var ginsum: Int
    var binsum: Int

    y = 0
    while (y < h) {
      rinsum = 0
      ginsum = 0
      binsum = 0
      routsum = 0
      goutsum = 0
      boutsum = 0
      rsum = 0
      gsum = 0
      bsum = 0
      i = -radius
      while (i <= radius) {
        p = pix[yi + min(wm, max(i, 0))]
        sir = stack[i + radius]
        sir[0] = (p and 0xff0000) shr 16
        sir[1] = (p and 0x00ff00) shr 8
        sir[2] = p and 0x0000ff
        rbs = r1 - abs(i)
        rsum += sir[0] * rbs
        gsum += sir[1] * rbs
        bsum += sir[2] * rbs
        if (i > 0) {
          rinsum += sir[0]
          ginsum += sir[1]
          binsum += sir[2]
        } else {
          routsum += sir[0]
          goutsum += sir[1]
          boutsum += sir[2]
        }
        i++
      }
      stackpointer = radius

      x = 0
      while (x < w) {
        r[yi] = dv[rsum]
        g[yi] = dv[gsum]
        b[yi] = dv[bsum]

        rsum -= routsum
        gsum -= goutsum
        bsum -= boutsum

        stackstart = stackpointer - radius + div
        sir = stack[stackstart % div]

        routsum -= sir[0]
        goutsum -= sir[1]
        boutsum -= sir[2]

        if (y == 0) {
          vmin[x] = min(x + radius + 1, wm)
        }
        p = pix[yw + vmin[x]]

        sir[0] = (p and 0xff0000) shr 16
        sir[1] = (p and 0x00ff00) shr 8
        sir[2] = p and 0x0000ff

        rinsum += sir[0]
        ginsum += sir[1]
        binsum += sir[2]

        rsum += rinsum
        gsum += ginsum
        bsum += binsum

        stackpointer = (stackpointer + 1) % div
        sir = stack[stackpointer % div]

        routsum += sir[0]
        goutsum += sir[1]
        boutsum += sir[2]

        rinsum -= sir[0]
        ginsum -= sir[1]
        binsum -= sir[2]

        yi++
        x++
      }
      yw += w
      y++
    }

    x = 0
    while (x < w) {
      rinsum = 0
      ginsum = 0
      binsum = 0
      routsum = 0
      goutsum = 0
      boutsum = 0
      rsum = 0
      gsum = 0
      bsum = 0
      yp = -radius * w
      i = -radius
      while (i <= radius) {
        yi = max(0, yp) + x
        sir = stack[i + radius]
        sir[0] = r[yi]
        sir[1] = g[yi]
        sir[2] = b[yi]
        rbs = r1 - abs(i)
        rsum += r[yi] * rbs
        gsum += g[yi] * rbs
        bsum += b[yi] * rbs
        if (i > 0) {
          rinsum += sir[0]
          ginsum += sir[1]
          binsum += sir[2]
        } else {
          routsum += sir[0]
          goutsum += sir[1]
          boutsum += sir[2]
        }
        if (i < hm) {
          yp += w
        }
        i++
      }
      yi = x
      stackpointer = radius
      y = 0
      while (y < h) {
        pix[yi] =
          (-0x1000000 and pix[yi]) or
            (dv[rsum] shl 16) or
            (dv[gsum] shl 8) or
            dv[bsum]

        rsum -= routsum
        gsum -= goutsum
        bsum -= boutsum

        stackstart = stackpointer - radius + div
        sir = stack[stackstart % div]

        routsum -= sir[0]
        goutsum -= sir[1]
        boutsum -= sir[2]

        if (x == 0) {
          vmin[y] = min(y + r1, hm) * w
        }
        p = x + vmin[y]

        sir[0] = r[p]
        sir[1] = g[p]
        sir[2] = b[p]

        rinsum += sir[0]
        ginsum += sir[1]
        binsum += sir[2]

        rsum += rinsum
        gsum += ginsum
        bsum += binsum

        stackpointer = (stackpointer + 1) % div
        sir = stack[stackpointer]

        routsum += sir[0]
        goutsum += sir[1]
        boutsum += sir[2]

        rinsum -= sir[0]
        ginsum -= sir[1]
        binsum -= sir[2]

        yi += w
        y++
      }
      x++
    }

    bitmap.setPixels(pix, 0, w, 0, 0, w, h)
    return bitmap
  }

  private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
    var inSampleSize = 1
    if (height > maxEdge || width > maxEdge) {
      val halfHeight = height / 2
      val halfWidth = width / 2
      while (halfHeight / inSampleSize >= maxEdge && halfWidth / inSampleSize >= maxEdge) {
        inSampleSize *= 2
      }
    }
    return inSampleSize
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
    val maxSide = max(bitmap.width, bitmap.height)
    if (maxSide <= maxEdge) return bitmap
    val ratio = maxEdge.toFloat() / maxSide.toFloat()
    val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
    val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    if (scaled != bitmap) bitmap.recycle()
    return scaled
  }

  private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.postRotate(90f)
        matrix.preScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.postRotate(270f)
        matrix.preScale(-1f, 1f)
      }
      else -> return bitmap
    }
    val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (transformed != bitmap) bitmap.recycle()
    return transformed
  }
}
