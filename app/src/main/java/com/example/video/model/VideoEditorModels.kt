package com.example.video.model

import androidx.compose.runtime.Immutable
import com.example.editor.model.OpuscarState
import com.example.editor.model.OpuscarStyle
import com.example.editor.model.StudioCatalog
import com.example.editor.model.TextFontStyle

enum class StudioWorkspaceMode(val label: String) {
  PHOTO("Foto"),
  VIDEO("Video"),
  GEMINI_CLI("CLI"),
  ASTRA("Astra"),
}

enum class VideoEditorTool(val label: String) {
  OPUSCAR("Opuscar"),
  TRIM("Pangkas"),
  COLOR("Warna & Speed"),
  TRANSFORM("Rasio"),
  TEXT("Judul"),
}

enum class VideoAspectPreset(val label: String, val ratio: Float?) {
  ORIGINAL("Asli", null),
  PORTRAIT_9_16("9:16", 9f / 16f),
  WIDE_16_9("16:9", 16f / 9f),
  SQUARE_1_1("1:1", 1f),
  PORTRAIT_4_5("4:5", 4f / 5f),
}

enum class VideoTextPosition(val label: String, val anchorY: Float) {
  TOP("Atas", 0.72f),
  CENTER("Tengah", 0f),
  BOTTOM("Bawah", -0.72f),
}

@Immutable
data class VideoEditConfig(
  val opuscar: OpuscarState = OpuscarState(),
  val trimStartMs: Long = 0L,
  val trimEndMs: Long = 0L,
  val speed: Float = 1f,
  val muteAudio: Boolean = false,
  val rotationDegrees: Int = 0,
  val aspectPreset: VideoAspectPreset = VideoAspectPreset.ORIGINAL,
  val brightness: Float = 0f,
  val contrast: Float = 0f,
  val saturation: Float = 0f,
  val overlayText: String = "",
  val overlayColorArgb: Long = StudioCatalog.paletteColors.first(),
  val overlayFontStyle: TextFontStyle = TextFontStyle.MODERN,
  val overlayPosition: VideoTextPosition = VideoTextPosition.BOTTOM,
) {
  fun hasModifications(totalDurationMs: Long): Boolean {
    val hasTrim =
      totalDurationMs > 0L && (trimStartMs > 80L || (trimEndMs in 1L until (totalDurationMs - 80L)))
    return opuscar.isActive ||
      hasTrim ||
      kotlin.math.abs(speed - 1f) > 0.01f ||
      muteAudio ||
      (rotationDegrees % 360) != 0 ||
      aspectPreset != VideoAspectPreset.ORIGINAL ||
      kotlin.math.abs(brightness) > 0.01f ||
      kotlin.math.abs(contrast) > 0.01f ||
      kotlin.math.abs(saturation) > 0.01f ||
      overlayText.isNotBlank()
  }

  val activeStyleLabel: String?
    get() = if (opuscar.isActive && opuscar.style != OpuscarStyle.NONE) opuscar.style.label else null
}

@Immutable
data class VideoExportStatus(
  val isExporting: Boolean = false,
  val progressPercent: Int = 0,
  val outputFilePath: String? = null,
  val errorMessage: String? = null,
)
