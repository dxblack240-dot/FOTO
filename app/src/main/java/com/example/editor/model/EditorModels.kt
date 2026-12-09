package com.example.editor.model

import androidx.annotation.DrawableRes
import androidx.annotation.FontRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import com.example.R
import com.example.ui.theme.BebasNeueFamily
import com.example.ui.theme.CaveatFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LoraFamily
import com.example.ui.theme.PacificoFamily
import com.example.ui.theme.PlayfairDisplayFamily
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.SpaceGroteskFamily

enum class EditorTool(val label: String) {
  FILTERS("Filter"),
  OPUSCAR("Opuscar"),
  AI_STUDIO("AI Studio"),
  ADJUST("Sesuaikan"),
  HSL("HSL"),
  EFFECTS("Efek"),
  CROP("Potong"),
  CUTOUT("Latar"),
  MOTION("Motion"),
  FRAME("Bingkai"),
  DRAW("Gambar"),
  STICKER("Stiker"),
  TEXT("Teks"),
}

enum class FilterCategory(val label: String) {
  ALL("Semua"),
  CINEMA("Sinema"),
  FILM("Film"),
  MONO("Monokrom"),
  COLOR("Warna"),
}

enum class PhotoFilter(val label: String, val category: FilterCategory) {
  ORIGINAL("Asli", FilterCategory.ALL),
  VIVID("Vivid", FilterCategory.COLOR),
  GOLDEN("Golden", FilterCategory.COLOR),
  SUNSET_GLOW("Senja", FilterCategory.COLOR),
  PASTEL_AIR("Pastel", FilterCategory.COLOR),
  PORTRAIT_SOFT("Potret", FilterCategory.COLOR),
  EMERALD("Zamrud", FilterCategory.COLOR),
  CYBER("Neon", FilterCategory.COLOR),
  NEON_DUSK("Dusk", FilterCategory.COLOR),
  BLUEPRINT("Sian", FilterCategory.COLOR),
  CINEMA_TEAL("Teal & O", FilterCategory.CINEMA),
  MOODY_DARK("Moody", FilterCategory.CINEMA),
  FILM_WARM("Film", FilterCategory.FILM),
  KODAK_70S("Kodak 70", FilterCategory.FILM),
  FUJI_COOL("Fuji", FilterCategory.FILM),
  POLAROID("Polaroid", FilterCategory.FILM),
  FADE("Matte", FilterCategory.FILM),
  VINTAGE_ROSE("Mawar", FilterCategory.FILM),
  SEPIA("Sepia", FilterCategory.FILM),
  COOL_MIST("Sejuk", FilterCategory.CINEMA),
  MONO("Mono", FilterCategory.MONO),
  NOIR("Noir", FilterCategory.MONO),
  SILVER_HALIDE("Perak", FilterCategory.MONO),
  INVERT("Negatif", FilterCategory.MONO),
}

enum class OpuscarCategory(val label: String) {
  ALL("Semua"),
  PAINT("Lukisan"),
  PRINT("Cetak"),
  SKETCH("Sketsa"),
  ANIME("Kartun & Pixel"),
  CINEMA("Sinema Retro"),
}

enum class OpuscarStyle(
  val label: String,
  val category: OpuscarCategory,
  val accentArgb: Long,
  val subtitle: String,
) {
  NONE("Polos", OpuscarCategory.ALL, 0xFF64748B, "Tanpa gaya"),
  WATERCOLOR("Cat Air", OpuscarCategory.PAINT, 0xFF38BDF8, "Sapuan lembut & tepi pigmen"),
  OIL_IMPASTO("Cat Minyak", OpuscarCategory.PAINT, 0xFFF59E0B, "Tekstur kuas tebal & kaya"),
  INK_WASH("Tinta Sumi", OpuscarCategory.PAINT, 0xFF94A3B8, "Monokrom kertas beras"),
  UKIYOE("Ukiyo-e", OpuscarCategory.PRINT, 0xFFEF4444, "Cukil kayu & garis kaligrafi"),
  RISOGRAPH("Risograf", OpuscarCategory.PRINT, 0xFFEC4899, "Halftone 2-tinta vintage"),
  WOODCUT("Grafis Kayu", OpuscarCategory.PRINT, 0xFFD97706, "Kontras ukiran hitam-krem"),
  CHALKBOARD("Papan Kapur", OpuscarCategory.SKETCH, 0xFFA3E635, "Garis kapur di papan gelap"),
  BLUEPRINT("Cetak Biru", OpuscarCategory.SKETCH, 0xFF3B82F6, "Garis teknis putih-biru"),
  CEL_ANIME("Cel Anime", OpuscarCategory.ANIME, 0xFFFB7185, "Posterisasi cerah & garis tegas"),
  PIXEL_RPG("Pixel RPG", OpuscarCategory.ANIME, 0xFF2DD4BF, "Palet 16-bit & grid piksel"),
  STAINED_GLASS("Kaca Patri", OpuscarCategory.ANIME, 0xFFA855F7, "Mozaik sel timah bercahaya"),
  NEWSREEL_1920("Arsip 1920", OpuscarCategory.CINEMA, 0xFFCBD5E1, "Seluloid sepia, goresan & vinyet"),
}

@Immutable
data class OpuscarState(
  val style: OpuscarStyle = OpuscarStyle.NONE,
  val intensity: Float = 0.85f,
  val detail: Float = 0.55f,
) {
  val isActive: Boolean
    get() = style != OpuscarStyle.NONE && intensity > 0.02f
}

enum class AdjustmentParam(
  val label: String,
  val min: Float,
  val max: Float,
  val defaultValue: Float,
) {
  BRIGHTNESS("Kecerahan", -100f, 100f, 0f),
  CONTRAST("Kontras", -100f, 100f, 0f),
  SATURATION("Saturasi", -100f, 100f, 0f),
  WARMTH("Hangat", -100f, 100f, 0f),
  TINT("Tint", -100f, 100f, 0f),
  SHARPEN("Ketajaman", 0f, 100f, 0f),
  FADE("Pudar", 0f, 100f, 0f),
  GRAIN("Butir Film", 0f, 100f, 0f),
  VIGNETTE("Vinyet", 0f, 100f, 0f),
  BLUR("Buram", 0f, 25f, 0f),
}

@Immutable
data class Adjustments(
  val brightness: Float = 0f,
  val contrast: Float = 0f,
  val saturation: Float = 0f,
  val warmth: Float = 0f,
  val tint: Float = 0f,
  val sharpen: Float = 0f,
  val fade: Float = 0f,
  val grain: Float = 0f,
  val vignette: Float = 0f,
  val blur: Float = 0f,
) {
  fun valueOf(param: AdjustmentParam): Float =
    when (param) {
      AdjustmentParam.BRIGHTNESS -> brightness
      AdjustmentParam.CONTRAST -> contrast
      AdjustmentParam.SATURATION -> saturation
      AdjustmentParam.WARMTH -> warmth
      AdjustmentParam.TINT -> tint
      AdjustmentParam.SHARPEN -> sharpen
      AdjustmentParam.FADE -> fade
      AdjustmentParam.GRAIN -> grain
      AdjustmentParam.VIGNETTE -> vignette
      AdjustmentParam.BLUR -> blur
    }

  fun withParam(param: AdjustmentParam, value: Float): Adjustments =
    when (param) {
      AdjustmentParam.BRIGHTNESS -> copy(brightness = value)
      AdjustmentParam.CONTRAST -> copy(contrast = value)
      AdjustmentParam.SATURATION -> copy(saturation = value)
      AdjustmentParam.WARMTH -> copy(warmth = value)
      AdjustmentParam.TINT -> copy(tint = value)
      AdjustmentParam.SHARPEN -> copy(sharpen = value)
      AdjustmentParam.FADE -> copy(fade = value)
      AdjustmentParam.GRAIN -> copy(grain = value)
      AdjustmentParam.VIGNETTE -> copy(vignette = value)
      AdjustmentParam.BLUR -> copy(blur = value)
    }

  val isDefault: Boolean
    get() =
      brightness == 0f &&
        contrast == 0f &&
        saturation == 0f &&
        warmth == 0f &&
        tint == 0f &&
        sharpen == 0f &&
        fade == 0f &&
        grain == 0f &&
        vignette == 0f &&
        blur == 0f
}

enum class HslColorBand(val label: String, val centerHue: Float, val colorArgb: Long) {
  RED("Merah", 0f, 0xFFEF4444),
  ORANGE("Oranye", 30f, 0xFFF97316),
  YELLOW("Kuning", 60f, 0xFFEAB308),
  GREEN("Hijau", 125f, 0xFF22C55E),
  BLUE("Biru", 215f, 0xFF3B82F6),
  PURPLE("Ungu", 285f, 0xFFA855F7),
}

@Immutable
data class HslBandAdjustment(
  val hueShift: Float = 0f,
  val saturationShift: Float = 0f,
  val luminanceShift: Float = 0f,
) {
  val isDefault: Boolean
    get() = hueShift == 0f && saturationShift == 0f && luminanceShift == 0f
}

@Immutable
data class HslState(
  val bands: Map<HslColorBand, HslBandAdjustment> = emptyMap(),
) {
  fun bandOf(band: HslColorBand): HslBandAdjustment = bands[band] ?: HslBandAdjustment()

  fun withBand(band: HslColorBand, adjustment: HslBandAdjustment): HslState =
    if (adjustment.isDefault) {
      copy(bands = bands - band)
    } else {
      copy(bands = bands + (band to adjustment))
    }

  val isActive: Boolean
    get() = bands.values.any { !it.isDefault }
}

enum class PolishEffectTab(val label: String) {
  SPLASH("Splash"),
  MIRROR("Cermin"),
  MOSAIC("Mosaik"),
  ART("Artistis"),
}

enum class SplashTargetColor(val label: String, val centerHue: Float, val colorArgb: Long) {
  NONE("Nonaktif", -1f, 0xFF64748B),
  RED("Merah", 0f, 0xFFEF4444),
  ORANGE("Oranye", 30f, 0xFFF97316),
  YELLOW("Kuning", 58f, 0xFFEAB308),
  GREEN("Hijau", 125f, 0xFF22C55E),
  BLUE("Biru", 215f, 0xFF3B82F6),
  PURPLE("Ungu", 300f, 0xFFEC4899),
}

enum class MirrorMode(val label: String) {
  NONE("Asli"),
  HORIZONTAL("Kiri-Kanan"),
  VERTICAL("Atas-Bawah"),
  QUAD("4-Arah"),
}

enum class PolishArtEffect(val label: String) {
  NONE("Polos"),
  NEON_HALO("Neon Halo"),
  DRIP_ART("Tetesan"),
  GLITCH_RGB("Glitch RGB"),
  LIGHT_LEAK("Light Leak"),
}

@Immutable
data class PolishEffectsState(
  val splashTarget: SplashTargetColor = SplashTargetColor.NONE,
  val splashTolerance: Float = 0.44f,
  val mirrorMode: MirrorMode = MirrorMode.NONE,
  val mosaicIntensity: Float = 0f,
  val artEffect: PolishArtEffect = PolishArtEffect.NONE,
  val artIntensity: Float = 0.72f,
  val artAccentColorArgb: Long = 0xFFEC4899,
) {
  val isSplashActive: Boolean
    get() = splashTarget != SplashTargetColor.NONE

  val isMirrorActive: Boolean
    get() = mirrorMode != MirrorMode.NONE

  val isMosaicActive: Boolean
    get() = mosaicIntensity > 1f

  val isArtActive: Boolean
    get() = artEffect != PolishArtEffect.NONE && artIntensity > 0.02f

  val needsSegmentationMask: Boolean
    get() = artEffect == PolishArtEffect.NEON_HALO || artEffect == PolishArtEffect.DRIP_ART

  val isActive: Boolean
    get() = isSplashActive || isMirrorActive || isMosaicActive || isArtActive
}

enum class BackgroundMode(val label: String) {
  OFF("Asli"),
  BOKEH_BLUR("Blur Latar"),
  TRANSPARENT("Transparan"),
  SOLID_WHITE("Putih"),
  SOLID_OBSIDIAN("Gelap"),
  SOLID_AMBER("Amber"),
  SOLID_TEAL("Teal"),
}

@Immutable
data class BackgroundCutoutState(
  val enabled: Boolean = false,
  val mode: BackgroundMode = BackgroundMode.OFF,
  val sensitivity: Float = 0.52f,
  val feather: Float = 0.35f,
  val blurRadius: Float = 16f,
  val invertMask: Boolean = false,
) {
  val isActive: Boolean
    get() = enabled && mode != BackgroundMode.OFF
}

enum class MotionBlurMode(val label: String) {
  LINEAR("Linear"),
  RADIAL_ZOOM("Zoom"),
}

@Immutable
data class MotionBlurState(
  val mode: MotionBlurMode = MotionBlurMode.LINEAR,
  val intensity: Float = 0f,
  val angleDegrees: Float = 0f,
  val backgroundOnly: Boolean = false,
) {
  val isActive: Boolean
    get() = intensity > 0.5f
}

enum class PhotoFrameStyle(val label: String) {
  NONE("Polos"),
  MINIMAL_WHITE("Galeri Putih"),
  OBSIDIAN("Kamar Gelap"),
  POLAROID("Polaroid"),
  FILM_35MM("Film 35mm"),
  GOLD_LINE("Garis Emas"),
}

@Immutable
data class FrameState(
  val style: PhotoFrameStyle = PhotoFrameStyle.NONE,
  val thickness: Float = 0.5f,
) {
  val isActive: Boolean
    get() = style != PhotoFrameStyle.NONE
}

enum class TextFontStyle(
  val label: String,
  @FontRes val fontResId: Int,
  val composeFamily: FontFamily,
  val letterSpacingEm: Float = 0f,
) {
  MODERN("Modern", R.font.plus_jakarta_sans, PlusJakartaSansFamily),
  EDITORIAL("Editorial", R.font.playfair_display, PlayfairDisplayFamily),
  POSTER("Poster", R.font.bebas_neue, BebasNeueFamily, letterSpacingEm = 0.06f),
  SKRIP("Skrip", R.font.pacifico, PacificoFamily),
  FUTURA("Futura", R.font.space_grotesk, SpaceGroteskFamily),
  KLASIK("Klasik", R.font.lora, LoraFamily),
  TULISAN("Tulisan", R.font.caveat, CaveatFamily),
  MONO("Mono", R.font.jetbrains_mono, JetBrainsMonoFamily, letterSpacingEm = 0.04f),
}

enum class TextBoxStyle(val label: String) {
  SHADOW("Bayangan"),
  PILL("Latar Pil"),
  OUTLINE("Garis Tepi"),
  CARD("Kartu"),
}

enum class StickerCategory(val label: String) {
  CUSTOM("Kustom"),
  TRENDY("Kilau & Neon"),
  BADGE("Lencana"),
  EMOJI("Ekspresi"),
}

@Immutable
data class CustomStickerItem(
  val id: String,
  val filePath: String,
  val isCutout: Boolean = false,
)

enum class AspectPreset(val label: String, val ratio: Float?) {
  FREE("Bebas", null),
  SQUARE_1_1("1:1", 1f),
  PORTRAIT_4_5("4:5", 4f / 5f),
  CLASSIC_3_4("3:4", 3f / 4f),
  WIDE_16_9("16:9", 16f / 9f),
  STORY_9_16("9:16", 9f / 16f),
}

@Immutable
data class CropRect(
  val left: Float = 0f,
  val top: Float = 0f,
  val right: Float = 1f,
  val bottom: Float = 1f,
) {
  val width: Float
    get() = (right - left).coerceAtLeast(0.05f)

  val height: Float
    get() = (bottom - top).coerceAtLeast(0.05f)

  val isFull: Boolean
    get() = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f
}

@Immutable
data class TransformState(
  val rotationQuarterTurns: Int = 0,
  val flipHorizontal: Boolean = false,
  val flipVertical: Boolean = false,
  val cropRect: CropRect = CropRect(),
) {
  val isDefault: Boolean
    get() =
      (rotationQuarterTurns % 4 == 0) &&
        !flipHorizontal &&
        !flipVertical &&
        cropRect.isFull
}

@Immutable
data class NormalizedPoint(
  val x: Float,
  val y: Float,
)

@Immutable
data class DrawStroke(
  val id: Long,
  val points: List<NormalizedPoint>,
  val colorArgb: Long,
  val strokeWidthFraction: Float,
  val isEraser: Boolean = false,
)

@Immutable
data class TextOverlay(
  val id: Long,
  val text: String,
  val x: Float = 0.5f,
  val y: Float = 0.5f,
  val scale: Float = 1f,
  val rotationDeg: Float = 0f,
  val opacity: Float = 1f,
  val colorArgb: Long = 0xFFFFFFFF,
  val fontStyle: TextFontStyle = TextFontStyle.MODERN,
  val boxStyle: TextBoxStyle = TextBoxStyle.PILL,
)

@Immutable
data class StickerOverlay(
  val id: Long,
  val symbol: String = "",
  val customImagePath: String? = null,
  val x: Float = 0.5f,
  val y: Float = 0.5f,
  val scale: Float = 1f,
  val rotationDeg: Float = 0f,
  val opacity: Float = 1f,
  val flipHorizontal: Boolean = false,
  val colorArgb: Long = 0xFFF59E0B,
) {
  val isCustomImage: Boolean
    get() = customImagePath != null
}

@Immutable
data class EditorSnapshot(
  val filter: PhotoFilter = PhotoFilter.ORIGINAL,
  val filterIntensity: Float = 1f,
  val opuscar: OpuscarState = OpuscarState(),
  val adjustments: Adjustments = Adjustments(),
  val hsl: HslState = HslState(),
  val polishEffects: PolishEffectsState = PolishEffectsState(),
  val transform: TransformState = TransformState(),
  val backgroundCutout: BackgroundCutoutState = BackgroundCutoutState(),
  val motionBlur: MotionBlurState = MotionBlurState(),
  val frame: FrameState = FrameState(),
  val strokes: List<DrawStroke> = emptyList(),
  val textOverlays: List<TextOverlay> = emptyList(),
  val stickerOverlays: List<StickerOverlay> = emptyList(),
) {
  val isOriginal: Boolean
    get() =
      filter == PhotoFilter.ORIGINAL &&
        !opuscar.isActive &&
        adjustments.isDefault &&
        !hsl.isActive &&
        !polishEffects.isActive &&
        transform.isDefault &&
        !backgroundCutout.isActive &&
        !motionBlur.isActive &&
        !frame.isActive &&
        strokes.isEmpty() &&
        textOverlays.isEmpty() &&
        stickerOverlays.isEmpty()
}

@Immutable
data class SamplePhoto(
  val id: String,
  val title: String,
  val subtitle: String,
  @DrawableRes val drawableResId: Int,
)

enum class ExportFormat(val label: String, val extension: String, val mimeType: String, val quality: Int) {
  JPEG_HIGH("JPEG Ultra (95%)", "jpg", "image/jpeg", 95),
  JPEG_BALANCED("JPEG Ringkas (82%)", "jpg", "image/jpeg", 82),
  PNG_LOSSLESS("PNG Lossless", "png", "image/png", 100),
}

object StudioCatalog {
  val samples: List<SamplePhoto> =
    listOf(
      SamplePhoto(
        id = "portrait",
        title = "Potret Malam",
        subtitle = "Jalanan Kota",
        drawableResId = R.drawable.img_sample_portrait_1796797357083,
      ),
      SamplePhoto(
        id = "alpine",
        title = "Lembah Senja",
        subtitle = "Lanskap Alpen",
        drawableResId = R.drawable.img_sample_landscape_1796797355603,
      ),
      SamplePhoto(
        id = "architecture",
        title = "Atrium Beton",
        subtitle = "Arsitektur Modern",
        drawableResId = R.drawable.img_sample_architecture_1796797354892,
      ),
    )

  val paletteColors: List<Long> =
    listOf(
      0xFFFFFFFF,
      0xFF14171F,
      0xFFF59E0B,
      0xFF2DD4BF,
      0xFFEF4444,
      0xFF3B82F6,
      0xFFEC4899,
      0xFFA3E635,
    )

  val trendyStickers: List<Pair<String, String>> =
    listOf(
      "✦" to "Kilau",
      "✧" to "Bintang",
      "⚡" to "Kilat",
      "★" to "Favorit",
      "☾" to "Bulan",
      "☀" to "Surya",
      "♡" to "Cinta",
      "✿" to "Bunga",
      "❖" to "Prisma",
      "♛" to "Mahkota",
    )

  val badgeStickers: List<Pair<String, String>> =
    listOf(
      "35mm" to "Film",
      "RAW" to "Studio",
      "HDR" to "Dinamis",
      "4K" to "Ultra",
      "PRO" to "Lensa",
      "ISO 400" to "Analog",
      "24FPS" to "Sinema",
      "F1.4" to "Bokeh",
    )

  val emojiStickers: List<Pair<String, String>> =
    listOf(
      "✨" to "Pesona",
      "🔥" to "Hype",
      "😎" to "Keren",
      "🥳" to "Pesta",
      "🦋" to "Kupu",
      "🌸" to "Sakura",
      "🌈" to "Pelangi",
      "📸" to "Kamera",
      "💎" to "Berlian",
      "🎀" to "Pita",
    )

  fun stickersFor(category: StickerCategory): List<Pair<String, String>> =
    when (category) {
      StickerCategory.CUSTOM -> emptyList()
      StickerCategory.TRENDY -> trendyStickers
      StickerCategory.BADGE -> badgeStickers
      StickerCategory.EMOJI -> emojiStickers
    }
}
