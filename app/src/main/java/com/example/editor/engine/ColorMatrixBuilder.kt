package com.example.editor.engine

import android.graphics.ColorMatrix as AndroidColorMatrix
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import com.example.editor.model.Adjustments
import com.example.editor.model.PhotoFilter

object ColorMatrixBuilder {

  private val IDENTITY =
    floatArrayOf(
      1f, 0f, 0f, 0f, 0f,
      0f, 1f, 0f, 0f, 0f,
      0f, 0f, 1f, 0f, 0f,
      0f, 0f, 0f, 1f, 0f,
    )

  fun buildAndroidColorMatrix(
    filter: PhotoFilter,
    adjustments: Adjustments,
    filterIntensity: Float = 1f,
  ): AndroidColorMatrix {
    val result = AndroidColorMatrix()

    // 1. Blended preset filter matrix
    if (filter != PhotoFilter.ORIGINAL && filterIntensity > 0.001f) {
      val target = filterMatrix(filter).array
      val clamped = filterIntensity.coerceIn(0f, 1f)
      if (clamped >= 0.999f) {
        result.postConcat(AndroidColorMatrix(target))
      } else {
        val blended = FloatArray(20)
        for (i in 0 until 20) {
          blended[i] = IDENTITY[i] + (target[i] - IDENTITY[i]) * clamped
        }
        result.postConcat(AndroidColorMatrix(blended))
      }
    }

    // 2. Saturation (-100..100 -> 0f..2f)
    if (adjustments.saturation != 0f) {
      val sat = ((adjustments.saturation + 100f) / 100f).coerceIn(0f, 2f)
      val satMatrix = AndroidColorMatrix().apply { setSaturation(sat) }
      result.postConcat(satMatrix)
    }

    // 3. Contrast (-100..100 -> scale 0.35f..1.9f)
    if (adjustments.contrast != 0f) {
      val scale =
        if (adjustments.contrast >= 0f) {
          1f + (adjustments.contrast / 100f) * 0.9f
        } else {
          1f + (adjustments.contrast / 100f) * 0.65f
        }
      val translate = (-0.5f * scale + 0.5f) * 255f
      val contrastMatrix =
        AndroidColorMatrix(
          floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      result.postConcat(contrastMatrix)
    }

    // 4. Brightness (-100..100 -> -110f..110f offset)
    if (adjustments.brightness != 0f) {
      val shift = adjustments.brightness * 1.1f
      val brightMatrix =
        AndroidColorMatrix(
          floatArrayOf(
            1f, 0f, 0f, 0f, shift,
            0f, 1f, 0f, 0f, shift,
            0f, 0f, 1f, 0f, shift,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      result.postConcat(brightMatrix)
    }

    // 5. Warmth / Temperature (-100..100) & Tint (-100..100)
    if (adjustments.warmth != 0f || adjustments.tint != 0f) {
      val w = adjustments.warmth / 100f
      val t = adjustments.tint / 100f
      val rScale = (1f + w * 0.22f + t * 0.08f).coerceIn(0.5f, 1.5f)
      val gScale = (1f - t * 0.16f + w * 0.03f).coerceIn(0.5f, 1.5f)
      val bScale = (1f - w * 0.24f + t * 0.08f).coerceIn(0.5f, 1.5f)
      val tempMatrix =
        AndroidColorMatrix(
          floatArrayOf(
            rScale, 0f, 0f, 0f, 0f,
            0f, gScale, 0f, 0f, 0f,
            0f, 0f, bScale, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      result.postConcat(tempMatrix)
    }

    // 6. Matte Fade (0..100 -> lift blacks & soften contrast)
    if (adjustments.fade > 0f) {
      val f = (adjustments.fade / 100f).coerceIn(0f, 1f)
      val scale = 1f - f * 0.22f
      val lift = f * 38f
      val fadeMatrix =
        AndroidColorMatrix(
          floatArrayOf(
            scale, 0f, 0f, 0f, lift,
            0f, scale, 0f, 0f, lift,
            0f, 0f, scale, 0f, lift,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      result.postConcat(fadeMatrix)
    }

    return result
  }

  fun buildComposeColorMatrix(
    filter: PhotoFilter,
    adjustments: Adjustments,
    filterIntensity: Float = 1f,
  ): ComposeColorMatrix =
    ComposeColorMatrix(buildAndroidColorMatrix(filter, adjustments, filterIntensity).array)

  private fun filterMatrix(filter: PhotoFilter): AndroidColorMatrix =
    when (filter) {
      PhotoFilter.ORIGINAL -> AndroidColorMatrix()
      PhotoFilter.VIVID ->
        AndroidColorMatrix().apply {
          setSaturation(1.42f)
          postConcat(contrastTranslate(1.10f, -8f))
        }
      PhotoFilter.GOLDEN ->
        AndroidColorMatrix(
          floatArrayOf(
            1.18f, 0.04f, 0f, 0f, 12f,
            0.02f, 1.06f, 0f, 0f, 4f,
            0f, 0f, 0.80f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.SUNSET_GLOW ->
        AndroidColorMatrix(
          floatArrayOf(
            1.22f, 0.06f, 0f, 0f, 14f,
            0f, 0.98f, 0.02f, 0f, 4f,
            0.04f, 0f, 0.86f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.PASTEL_AIR ->
        AndroidColorMatrix().apply {
          setSaturation(0.78f)
          postConcat(
            AndroidColorMatrix(
              floatArrayOf(
                0.94f, 0.04f, 0f, 0f, 22f,
                0f, 0.94f, 0.04f, 0f, 22f,
                0.04f, 0f, 0.98f, 0f, 24f,
                0f, 0f, 0f, 1f, 0f,
              )
            )
          )
        }
      PhotoFilter.PORTRAIT_SOFT ->
        AndroidColorMatrix(
          floatArrayOf(
            1.04f, 0.03f, 0f, 0f, 10f,
            0f, 1.01f, 0.02f, 0f, 8f,
            0f, 0f, 0.96f, 0f, 6f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.EMERALD ->
        AndroidColorMatrix(
          floatArrayOf(
            0.86f, 0.05f, 0f, 0f, -4f,
            0.04f, 1.14f, 0.04f, 0f, 6f,
            0f, 0.08f, 1.02f, 0f, 2f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.CYBER ->
        AndroidColorMatrix(
          floatArrayOf(
            1.16f, 0f, 0.14f, 0f, -8f,
            0f, 0.94f, 0.10f, 0f, 0f,
            0.12f, 0.06f, 1.26f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.NEON_DUSK ->
        AndroidColorMatrix(
          floatArrayOf(
            1.20f, 0f, 0.16f, 0f, -4f,
            0.02f, 0.88f, 0.12f, 0f, -6f,
            0.18f, 0f, 1.24f, 0f, 14f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.BLUEPRINT ->
        AndroidColorMatrix().apply {
          setSaturation(0f)
          postConcat(
            AndroidColorMatrix(
              floatArrayOf(
                0.70f, 0f, 0f, 0f, -10f,
                0f, 0.92f, 0f, 0f, 8f,
                0f, 0f, 1.32f, 0f, 34f,
                0f, 0f, 0f, 1f, 0f,
              )
            )
          )
        }
      PhotoFilter.CINEMA_TEAL ->
        AndroidColorMatrix(
          floatArrayOf(
            1.14f, -0.04f, -0.04f, 0f, -4f,
            0f, 1.02f, 0.08f, 0f, 4f,
            -0.06f, 0.10f, 1.12f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.MOODY_DARK ->
        AndroidColorMatrix().apply {
          setSaturation(0.72f)
          postConcat(contrastTranslate(1.24f, -34f))
        }
      PhotoFilter.FILM_WARM ->
        AndroidColorMatrix(
          floatArrayOf(
            1.06f, 0.04f, 0f, 0f, 12f,
            0f, 0.98f, 0.03f, 0f, 6f,
            0f, 0.02f, 0.88f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.KODAK_70S ->
        AndroidColorMatrix(
          floatArrayOf(
            1.12f, 0.08f, -0.04f, 0f, 14f,
            0.02f, 1.04f, 0f, 0f, 6f,
            -0.04f, 0.04f, 0.82f, 0f, 14f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.FUJI_COOL ->
        AndroidColorMatrix(
          floatArrayOf(
            0.94f, 0.02f, 0.04f, 0f, 6f,
            0.02f, 1.06f, 0.04f, 0f, 8f,
            0.04f, 0.04f, 1.08f, 0f, 14f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.POLAROID ->
        AndroidColorMatrix(
          floatArrayOf(
            1.02f, 0.08f, 0.02f, 0f, 16f,
            0.02f, 1.00f, 0.04f, 0f, 14f,
            0f, 0.06f, 0.86f, 0f, 22f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.FADE ->
        AndroidColorMatrix(
          floatArrayOf(
            0.84f, 0f, 0f, 0f, 24f,
            0f, 0.84f, 0f, 0f, 24f,
            0f, 0f, 0.88f, 0f, 28f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.VINTAGE_ROSE ->
        AndroidColorMatrix(
          floatArrayOf(
            1.08f, 0.06f, 0.04f, 0f, 14f,
            0.02f, 0.92f, 0.04f, 0f, 8f,
            0.06f, 0.04f, 0.96f, 0f, 16f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.SEPIA ->
        AndroidColorMatrix(
          floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.COOL_MIST ->
        AndroidColorMatrix(
          floatArrayOf(
            0.90f, 0f, 0.05f, 0f, 4f,
            0f, 1.00f, 0.04f, 0f, 6f,
            0.04f, 0.04f, 1.16f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      PhotoFilter.MONO -> AndroidColorMatrix().apply { setSaturation(0f) }
      PhotoFilter.NOIR ->
        AndroidColorMatrix().apply {
          setSaturation(0f)
          postConcat(contrastTranslate(1.40f, -48f))
        }
      PhotoFilter.SILVER_HALIDE ->
        AndroidColorMatrix().apply {
          setSaturation(0f)
          postConcat(contrastTranslate(1.16f, 8f))
        }
      PhotoFilter.INVERT ->
        AndroidColorMatrix(
          floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
    }

  private fun contrastTranslate(scale: Float, shift: Float): AndroidColorMatrix =
    AndroidColorMatrix(
      floatArrayOf(
        scale, 0f, 0f, 0f, shift,
        0f, scale, 0f, 0f, shift,
        0f, 0f, scale, 0f, shift,
        0f, 0f, 0f, 1f, 0f,
      )
    )
}
