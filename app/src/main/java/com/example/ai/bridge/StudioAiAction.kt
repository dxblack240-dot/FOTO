package com.example.ai.bridge

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import com.example.editor.model.OpuscarStyle
import com.example.editor.model.PhotoFilter
import com.example.editor.model.TextFontStyle
import com.example.video.engine.VideoAssetHelper
import com.example.video.model.VideoAspectPreset
import com.example.video.viewmodel.VideoEditorUiState
import com.example.editor.viewmodel.PhotoEditorUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class StudioTargetMedia(val label: String) {
  PHOTO("Foto"),
  VIDEO("Video"),
}

@Immutable
data class StudioEditAction(
  val target: StudioTargetMedia = StudioTargetMedia.PHOTO,
  val summary: String = "Terapkan editan AI",
  val opuscarStyle: OpuscarStyle? = null,
  val opuscarIntensity: Float? = null,
  val opuscarDetail: Float? = null,
  val photoFilter: PhotoFilter? = null,
  val filterIntensity: Float? = null,
  val brightness: Float? = null,
  val contrast: Float? = null,
  val saturation: Float? = null,
  val warmth: Float? = null,
  val fade: Float? = null,
  val vignette: Float? = null,
  val sharpen: Float? = null,
  val captionText: String? = null,
  val captionFont: TextFontStyle? = null,
  val videoSpeed: Float? = null,
  val videoTrimStartSec: Float? = null,
  val videoTrimEndSec: Float? = null,
  val videoAspect: VideoAspectPreset? = null,
  val resetAll: Boolean = false,
) {
  val hasAnyEffect: Boolean
    get() =
      resetAll ||
        opuscarStyle != null ||
        opuscarIntensity != null ||
        opuscarDetail != null ||
        photoFilter != null ||
        brightness != null ||
        contrast != null ||
        saturation != null ||
        warmth != null ||
        fade != null ||
        vignette != null ||
        sharpen != null ||
        !captionText.isNullOrBlank() ||
        videoSpeed != null ||
        videoTrimStartSec != null ||
        videoTrimEndSec != null ||
        videoAspect != null
}

data class StudioActionExtraction(
  val cleanDisplayText: String,
  val action: StudioEditAction?,
)

object StudioAiBridge {

  private val LUMINA_BLOCK_REGEX =
    Regex("<(lumina_exec|studio_action)>\\s*(\\{[\\s\\S]*?\\})\\s*</\\1>", RegexOption.IGNORE_CASE)

  fun buildContextSummary(
    target: StudioTargetMedia,
    photoState: PhotoEditorUiState,
    videoState: VideoEditorUiState?,
  ): String {
    return buildString {
      append("Target aktif: ${target.label}. ")
      append(
        "Foto[${photoState.sourceLabel}, ${photoState.imageWidthPx}x${photoState.imageHeightPx}px, " +
          "filter=${photoState.snapshot.filter.name}, " +
          "opuscar=${photoState.snapshot.opuscar.style.name}(${(photoState.snapshot.opuscar.intensity * 100).toInt()}%), " +
          "brightness=${photoState.snapshot.adjustments.brightness.toInt()}, " +
          "contrast=${photoState.snapshot.adjustments.contrast.toInt()}, " +
          "saturation=${photoState.snapshot.adjustments.saturation.toInt()}, " +
          "captions=${photoState.snapshot.textOverlays.size}]. "
      )
      if (videoState != null) {
        val durSec = (videoState.durationMs / 1000f)
        append(
          "Video[${videoState.sourceLabel}, ${videoState.videoWidth}x${videoState.videoHeight}, " +
            "durasi=${"%.1f".format(durSec)}s, " +
            "opuscar=${videoState.config.opuscar.style.name}(${(videoState.config.opuscar.intensity * 100).toInt()}%), " +
            "speed=${"%.2f".format(videoState.config.speed)}x, " +
            "trim=${"%.1f".format(videoState.config.trimStartMs / 1000f)}-${"%.1f".format(videoState.config.trimEndMs / 1000f)}s, " +
            "ratio=${videoState.config.aspectPreset.name}]."
        )
      } else {
        append("Video[belum dimuat, akan dimuat otomatis bila ditargetkan].")
      }
    }
  }

  suspend fun captureTargetPreviewBitmap(
    context: Context,
    target: StudioTargetMedia,
    photoState: PhotoEditorUiState,
    videoState: VideoEditorUiState?,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      val raw =
        when (target) {
          StudioTargetMedia.PHOTO -> photoState.displayBitmap ?: photoState.transformedBitmap ?: photoState.originalBitmap
          StudioTargetMedia.VIDEO -> {
            val uri = videoState?.sourceUri
            if (uri != null) {
              VideoAssetHelper.extractSampleFrameForPreview(
                context = context,
                uri = uri,
                durationMs = videoState.durationMs.coerceAtLeast(1000L),
              )
            } else {
              null
            }
          }
        }
      raw?.let { scaleBitmapForAi(it, 768) }
    }

  private fun scaleBitmapForAi(source: Bitmap, maxSide: Int): Bitmap {
    val w = source.width.coerceAtLeast(1)
    val h = source.height.coerceAtLeast(1)
    val longest = maxOf(w, h)
    val scaled =
      if (longest > maxSide) {
        val ratio = maxSide.toFloat() / longest.toFloat()
        Bitmap.createScaledBitmap(
          source,
          (w * ratio).toInt().coerceAtLeast(1),
          (h * ratio).toInt().coerceAtLeast(1),
          true,
        )
      } else {
        source
      }
    return if (scaled.config != Bitmap.Config.ARGB_8888) {
      scaled.copy(Bitmap.Config.ARGB_8888, false)
    } else {
      scaled
    }
  }

  fun extractTaggedAction(
    rawText: String,
    defaultTarget: StudioTargetMedia,
  ): StudioActionExtraction {
    val match = LUMINA_BLOCK_REGEX.find(rawText) ?: return StudioActionExtraction(rawText.trim(), null)
    val jsonRaw = match.groupValues.getOrNull(2).orEmpty()
    val parsed =
      runCatching { parseActionJson(JSONObject(jsonRaw), defaultTarget) }.getOrNull()
    val stripped = rawText.replace(LUMINA_BLOCK_REGEX, "").trim()
    return StudioActionExtraction(
      cleanDisplayText = stripped.ifBlank { parsed?.summary ?: "Perintah studio siap dijalankan." },
      action = parsed?.takeIf { it.hasAnyEffect },
    )
  }

  fun stripIncompleteActionTagForStreaming(rawText: String): String {
    val openIdx =
      listOf("<lumina_exec>", "<studio_action>")
        .map { tag -> rawText.indexOf(tag, ignoreCase = true) }
        .filter { it >= 0 }
        .minOrNull()
    return if (openIdx != null) {
      rawText.substring(0, openIdx).trimEnd()
    } else {
      rawText
    }
  }

  fun parseActionJson(obj: JSONObject, defaultTarget: StudioTargetMedia): StudioEditAction? {
    val targetStr = obj.optString("target", defaultTarget.name).uppercase()
    val target = if ("VIDEO" in targetStr) StudioTargetMedia.VIDEO else if ("PHOTO" in targetStr || "FOTO" in targetStr) StudioTargetMedia.PHOTO else defaultTarget

    val opuscarStyle = resolveOpuscarStyle(obj.optString("opuscarStyle", ""))
    val photoFilter = resolvePhotoFilter(obj.optString("photoFilter", obj.optString("filterName", "")))
    val fontStyle = resolveFontStyle(obj.optString("captionFont", ""))
    val aspect = resolveVideoAspect(obj.optString("videoAspect", ""))

    fun optFloatOrNull(key: String): Float? =
      if (obj.has(key) && !obj.isNull(key)) obj.optDouble(key).toFloat() else null

    val action =
      StudioEditAction(
        target = target,
        summary = obj.optString("summary", "Terapkan saran AI").ifBlank { "Terapkan saran AI" },
        opuscarStyle = opuscarStyle,
        opuscarIntensity = optFloatOrNull("opuscarIntensity")?.coerceIn(0.05f, 1f),
        opuscarDetail = optFloatOrNull("opuscarDetail")?.coerceIn(0f, 1f),
        photoFilter = photoFilter,
        filterIntensity = optFloatOrNull("filterIntensity")?.coerceIn(0.1f, 1f),
        brightness = optFloatOrNull("brightness")?.coerceIn(-60f, 60f),
        contrast = optFloatOrNull("contrast")?.coerceIn(-60f, 60f),
        saturation = optFloatOrNull("saturation")?.coerceIn(-70f, 70f),
        warmth = optFloatOrNull("warmth")?.coerceIn(-60f, 60f),
        fade = optFloatOrNull("fade")?.coerceIn(0f, 50f),
        vignette = optFloatOrNull("vignette")?.coerceIn(0f, 60f),
        sharpen = optFloatOrNull("sharpen")?.coerceIn(0f, 60f),
        captionText = obj.optString("captionText", "").trim().ifBlank { null },
        captionFont = fontStyle,
        videoSpeed = optFloatOrNull("videoSpeed")?.coerceIn(0.5f, 2f),
        videoTrimStartSec = optFloatOrNull("videoTrimStartSec")?.coerceAtLeast(0f),
        videoTrimEndSec = optFloatOrNull("videoTrimEndSec")?.coerceAtLeast(0.5f),
        videoAspect = aspect,
        resetAll = obj.optBoolean("resetAll", false),
      )
    return action.takeIf { it.hasAnyEffect }
  }

  fun resolveOpuscarStyle(raw: String): OpuscarStyle? {
    val normalized = raw.trim().lowercase().replace("-", "_").replace(" ", "_")
    if (normalized.isEmpty()) return null
    return OpuscarStyle.entries.firstOrNull { style ->
      style.name.lowercase() == normalized ||
        style.label.lowercase().replace(" ", "_") == normalized ||
        style.label.lowercase() == raw.trim().lowercase()
    }
  }

  fun resolvePhotoFilter(raw: String): PhotoFilter? {
    val normalized = raw.trim().lowercase().replace("-", "_").replace(" ", "_")
    if (normalized.isEmpty()) return null
    return PhotoFilter.entries.firstOrNull { filter ->
      filter.name.lowercase() == normalized ||
        filter.label.lowercase().replace(" ", "_") == normalized ||
        filter.label.lowercase() == raw.trim().lowercase()
    }
  }

  fun resolveFontStyle(raw: String): TextFontStyle? {
    val normalized = raw.trim().lowercase().replace("-", "_").replace(" ", "_")
    if (normalized.isEmpty()) return null
    return TextFontStyle.entries.firstOrNull { font ->
      font.name.lowercase() == normalized ||
        font.label.lowercase().replace(" ", "_") == normalized
    }
  }

  fun resolveVideoAspect(raw: String): VideoAspectPreset? {
    val normalized = raw.trim().lowercase().replace(":", "_")
    if (normalized.isEmpty()) return null
    return VideoAspectPreset.entries.firstOrNull { preset ->
      preset.name.lowercase().contains(normalized) ||
        preset.label.lowercase().replace(":", "_") == normalized
    }
  }

  val STUDIO_CAPABILITIES_PROMPT: String =
    """
    You are integrated inside Lumina Studio (Photo + Video Editor with Lemo Opuscar).
    Available OpuscarStyle enums: ${OpuscarStyle.entries.joinToString { it.name }}
    Available PhotoFilter enums: ${PhotoFilter.entries.joinToString { it.name }}
    Available TextFontStyle enums: ${TextFontStyle.entries.joinToString { it.name }}
    Available VideoAspectPreset enums: ${VideoAspectPreset.entries.joinToString { it.name }}
    Parameter ranges:
    - opuscarIntensity / opuscarDetail / filterIntensity: 0.0 to 1.0
    - brightness / contrast: -50 to 50 (photo & video auto-normalized)
    - saturation: -60 to 60
    - warmth: -50 to 50 (photo)
    - fade / sharpen / vignette: 0 to 50 (photo)
    - videoSpeed: 0.5 to 2.0
    - videoTrimStartSec / videoTrimEndSec: seconds float
    """.trimIndent()
}
