package com.example.video.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings
import com.example.video.model.VideoEditConfig
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Builds Media3 [Effect] pipelines for both live [ExoPlayer] preview (using a live shader
 * parameter callback so Opuscar style & color changes never trigger pipeline tear-down) and
 * deterministic [Transformer] MP4 export.
 */
@OptIn(UnstableApi::class)
object VideoEffectsBuilder {

  fun VideoEditConfig.toShaderParams(): VideoShaderParams =
    VideoShaderParams(
      style = opuscar.style,
      intensity = opuscar.intensity,
      detail = opuscar.detail,
      brightness = brightness,
      contrast = contrast,
      saturation = saturation,
    )

  fun buildVideoEffects(
    context: Context,
    config: VideoEditConfig,
    liveShaderParamsProvider: (() -> VideoShaderParams)? = null,
  ): List<Effect> {
    val effects = mutableListOf<Effect>()

    val snapshotShader = config.toShaderParams()
    val hasColor =
      abs(config.brightness) >= 0.01f ||
        abs(config.contrast) >= 0.01f ||
        abs(config.saturation) >= 0.01f
    if (liveShaderParamsProvider != null || config.opuscar.isActive || hasColor) {
      effects.add(
        OpuscarVideoGlEffect(
          snapshotParams = snapshotShader,
          liveParamsProvider = liveShaderParamsProvider,
        )
      )
    }

    val normalizedTurns = ((config.rotationDegrees % 360) + 360) % 360
    if (normalizedTurns != 0) {
      val ccwDegrees = (360 - normalizedTurns).toFloat()
      effects.add(
        ScaleAndRotateTransformation.Builder()
          .setRotationDegrees(ccwDegrees)
          .build()
      )
    }

    config.aspectPreset.ratio?.let { targetRatio ->
      effects.add(
        Presentation.createForAspectRatio(
          targetRatio,
          Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
        )
      )
    }

    val title = config.overlayText.trim()
    if (title.isNotEmpty()) {
      val badgeBitmap =
        renderTextOverlayBitmap(
          context = context,
          text = title,
          colorArgb = config.overlayColorArgb,
          fontResId = config.overlayFontStyle.fontResId,
        )
      val settings =
        StaticOverlaySettings.Builder()
          .setBackgroundFrameAnchor(0f, config.overlayPosition.anchorY)
          .setOverlayFrameAnchor(0f, 0f)
          .build()
      val overlay = BitmapOverlay.createStaticBitmapOverlay(badgeBitmap, settings)
      effects.add(OverlayEffect(listOf(overlay)))
    }

    return effects
  }

  private fun renderTextOverlayBitmap(
    context: Context,
    text: String,
    colorArgb: Long,
    fontResId: Int,
  ): Bitmap {
    val typeface =
      runCatching { ResourcesCompat.getFont(context, fontResId) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    val textPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorArgb.toInt()
        textSize = 48f
        this.typeface = Typeface.create(typeface, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    val bounds = Rect()
    textPaint.getTextBounds(text, 0, text.length, bounds)

    val padX = 36f
    val padY = 20f
    val width = (bounds.width() + padX * 2f).roundToInt().coerceIn(80, 960)
    val height = (bounds.height() + padY * 2f).roundToInt().coerceIn(56, 280)

    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val bgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 16, 18, 24)
        style = Paint.Style.FILL
      }
    val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorArgb.toInt()
        alpha = 175
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
      }
    val rect = RectF(2f, 2f, width - 2f, height - 2f)
    canvas.drawRoundRect(rect, height / 2f, height / 2f, bgPaint)
    canvas.drawRoundRect(rect, height / 2f, height / 2f, borderPaint)

    val baselineY = height / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(text, width / 2f, baselineY, textPaint)
    return bmp
  }
}
