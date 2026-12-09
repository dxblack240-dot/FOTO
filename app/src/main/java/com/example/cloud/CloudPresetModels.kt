package com.example.cloud

import androidx.annotation.Keep
import com.example.editor.model.Adjustments
import com.example.editor.model.EditorSnapshot
import com.example.editor.model.FrameState
import com.example.editor.model.PhotoFilter
import com.example.editor.model.PhotoFrameStyle
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val photoUrl: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudioPreset(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val filterName: String = PhotoFilter.ORIGINAL.name,
  val filterIntensity: Double = 1.0,
  val brightness: Double = 0.0,
  val contrast: Double = 0.0,
  val saturation: Double = 0.0,
  val warmth: Double = 0.0,
  val tint: Double = 0.0,
  val sharpen: Double = 0.0,
  val fade: Double = 0.0,
  val grain: Double = 0.0,
  val vignette: Double = 0.0,
  val blur: Double = 0.0,
  val frameStyleName: String = PhotoFrameStyle.NONE.name,
  val frameThickness: Double = 0.5,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun resolvedFilter(): PhotoFilter =
    enumValues<PhotoFilter>().firstOrNull { it.name == filterName } ?: PhotoFilter.ORIGINAL

  fun resolvedFrameStyle(): PhotoFrameStyle =
    enumValues<PhotoFrameStyle>().firstOrNull { it.name == frameStyleName } ?: PhotoFrameStyle.NONE

  fun toAdjustments(): Adjustments =
    Adjustments(
      brightness = brightness.toFloat().coerceIn(-100f, 100f),
      contrast = contrast.toFloat().coerceIn(-100f, 100f),
      saturation = saturation.toFloat().coerceIn(-100f, 100f),
      warmth = warmth.toFloat().coerceIn(-100f, 100f),
      tint = tint.toFloat().coerceIn(-100f, 100f),
      sharpen = sharpen.toFloat().coerceIn(0f, 100f),
      fade = fade.toFloat().coerceIn(0f, 100f),
      grain = grain.toFloat().coerceIn(0f, 100f),
      vignette = vignette.toFloat().coerceIn(0f, 100f),
      blur = blur.toFloat().coerceIn(0f, 25f),
    )

  fun toFrameState(): FrameState =
    FrameState(
      style = resolvedFrameStyle(),
      thickness = frameThickness.toFloat().coerceIn(0.1f, 1f),
    )

  companion object {
    fun buildCreatePayload(
      userId: String,
      title: String,
      snapshot: EditorSnapshot,
    ): Map<String, Any> =
      mapOf(
        "userId" to userId,
        "title" to title.trim().take(60),
        "filterName" to snapshot.filter.name.take(40),
        "filterIntensity" to snapshot.filterIntensity.toDouble().coerceIn(0.0, 1.0),
        "brightness" to snapshot.adjustments.brightness.toDouble().coerceIn(-100.0, 100.0),
        "contrast" to snapshot.adjustments.contrast.toDouble().coerceIn(-100.0, 100.0),
        "saturation" to snapshot.adjustments.saturation.toDouble().coerceIn(-100.0, 100.0),
        "warmth" to snapshot.adjustments.warmth.toDouble().coerceIn(-100.0, 100.0),
        "tint" to snapshot.adjustments.tint.toDouble().coerceIn(-100.0, 100.0),
        "sharpen" to snapshot.adjustments.sharpen.toDouble().coerceIn(0.0, 100.0),
        "fade" to snapshot.adjustments.fade.toDouble().coerceIn(0.0, 100.0),
        "grain" to snapshot.adjustments.grain.toDouble().coerceIn(0.0, 100.0),
        "vignette" to snapshot.adjustments.vignette.toDouble().coerceIn(0.0, 100.0),
        "blur" to snapshot.adjustments.blur.toDouble().coerceIn(0.0, 25.0),
        "frameStyleName" to snapshot.frame.style.name.take(40),
        "frameThickness" to snapshot.frame.thickness.toDouble().coerceIn(0.1, 1.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
  }
}
