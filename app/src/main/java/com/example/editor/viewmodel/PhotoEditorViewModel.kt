package com.example.editor.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.bridge.StudioEditAction
import com.example.cloud.StudioPreset
import com.example.editor.ai.AiAdvisorUiState
import com.example.editor.ai.AiEditRecipe
import com.example.editor.ai.GeminiPhotoAdvisor
import com.example.editor.engine.BackgroundRemover
import com.example.editor.engine.CustomStickerStore
import com.example.editor.engine.ImageProcessor
import com.example.editor.engine.MediaExporter
import com.example.editor.engine.OpuscarStyleEngine
import com.example.editor.engine.SegmentationMask
import com.example.editor.engine.SegmentationMethod
import com.example.editor.model.AdjustmentParam
import com.example.editor.model.AspectPreset
import com.example.editor.model.BackgroundMode
import com.example.editor.model.CropRect
import com.example.editor.model.CustomStickerItem
import com.example.editor.model.DrawStroke
import com.example.editor.model.EditorSnapshot
import com.example.editor.model.EditorTool
import com.example.editor.model.ExportFormat
import com.example.editor.model.FilterCategory
import com.example.editor.model.HslColorBand
import com.example.editor.model.HslState
import com.example.editor.model.MirrorMode
import com.example.editor.model.MotionBlurMode
import com.example.editor.model.NormalizedPoint
import com.example.editor.model.OpuscarCategory
import com.example.editor.model.OpuscarState
import com.example.editor.model.OpuscarStyle
import com.example.editor.model.PhotoFilter
import com.example.editor.model.PhotoFrameStyle
import com.example.editor.model.PolishArtEffect
import com.example.editor.model.PolishEffectTab
import com.example.editor.model.PolishEffectsState
import com.example.editor.model.SamplePhoto
import com.example.editor.model.SplashTargetColor
import com.example.editor.model.StickerCategory
import com.example.editor.model.StickerOverlay
import com.example.editor.model.StudioCatalog
import com.example.editor.model.TextBoxStyle
import com.example.editor.model.TextFontStyle
import com.example.editor.model.TextOverlay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PhotoEditorUiState(
  val sourceLabel: String = StudioCatalog.samples.first().title,
  val sourceUri: Uri? = null,
  val activeSampleId: String? = StudioCatalog.samples.first().id,
  val originalBitmap: Bitmap? = null,
  val transformedBitmap: Bitmap? = null,
  val processedBitmap: Bitmap? = null,
  val filterThumbnails: Map<PhotoFilter, Bitmap> = emptyMap(),
  val activeFilterCategory: FilterCategory = FilterCategory.ALL,
  val opuscarThumbnails: Map<OpuscarStyle, Bitmap> = emptyMap(),
  val activeOpuscarCategory: OpuscarCategory = OpuscarCategory.ALL,
  val snapshot: EditorSnapshot = EditorSnapshot(),
  val history: List<EditorSnapshot> = listOf(EditorSnapshot()),
  val historyIndex: Int = 0,
  val activeTool: EditorTool = EditorTool.FILTERS,
  val activeAdjustment: AdjustmentParam = AdjustmentParam.BRIGHTNESS,
  val activeHslBand: HslColorBand = HslColorBand.RED,
  val activeEffectTab: PolishEffectTab = PolishEffectTab.SPLASH,
  val activeStickerCategory: StickerCategory = StickerCategory.CUSTOM,
  val customStickers: List<CustomStickerItem> = emptyList(),
  val customStickerBitmaps: Map<String, Bitmap> = emptyMap(),
  val isImportingSticker: Boolean = false,
  val autoCutoutOnStickerImport: Boolean = true,
  val draftCropRect: CropRect = CropRect(),
  val activeAspectPreset: AspectPreset = AspectPreset.FREE,
  val brushColorArgb: Long = StudioCatalog.paletteColors[2],
  val brushSizeFraction: Float = 0.016f,
  val isEraserActive: Boolean = false,
  val activeStroke: DrawStroke? = null,
  val selectedTextId: Long? = null,
  val selectedStickerId: Long? = null,
  val isComparingOriginal: Boolean = false,
  val isLoadingImage: Boolean = true,
  val isSegmentingBackground: Boolean = false,
  val hasSegmentationMask: Boolean = false,
  val segmentationMethodLabel: String? = null,
  val isExporting: Boolean = false,
  val showSampleSheet: Boolean = false,
  val showExportSheet: Boolean = false,
  val showTextDialog: Boolean = false,
  val editingTextOverlay: TextOverlay? = null,
  val pendingSafBitmap: Bitmap? = null,
  val pendingSafFormat: ExportFormat = ExportFormat.JPEG_HIGH,
  val imageWidthPx: Int = 0,
  val imageHeightPx: Int = 0,
  val aiPromptInput: String = "",
  val aiAdvisorState: AiAdvisorUiState = AiAdvisorUiState.Idle,
) {
  val canUndo: Boolean
    get() = historyIndex > 0

  val canRedo: Boolean
    get() = historyIndex < history.lastIndex

  val displayBitmap: Bitmap?
    get() =
      when {
        isComparingOriginal -> transformedBitmap ?: originalBitmap
        else -> processedBitmap ?: transformedBitmap ?: originalBitmap
      }

  val showTransparencyGrid: Boolean
    get() = !isComparingOriginal &&
      snapshot.backgroundCutout.enabled &&
      snapshot.backgroundCutout.mode == BackgroundMode.TRANSPARENT
}

sealed interface EditorEvent {
  data class ShowMessage(val message: String) : EditorEvent
  data class LaunchShareSheet(val uri: Uri, val mimeType: String) : EditorEvent
  data class LaunchSafCreateDocument(val fileName: String, val mimeType: String) : EditorEvent
}

class PhotoEditorViewModel(application: Application) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(PhotoEditorUiState())
  val uiState: StateFlow<PhotoEditorUiState> = _uiState.asStateFlow()

  private val _events = MutableSharedFlow<EditorEvent>()
  val events: SharedFlow<EditorEvent> = _events.asSharedFlow()

  private var effectsJob: Job? = null
  private var transformJob: Job? = null
  private var segmentationJob: Job? = null
  private var aiAdvisorJob: Job? = null
  private var cachedMask: SegmentationMask? = null
  private var nextOverlayId = 1L
  private var pendingSliderBaseline: EditorSnapshot? = null

  init {
    loadSamplePhoto(StudioCatalog.samples.first())
    loadCustomStickers()
  }

  private fun loadCustomStickers() {
    viewModelScope.launch {
      val items = CustomStickerStore.listSavedStickers(getApplication())
      val bitmaps = CustomStickerStore.loadBitmapMap(items)
      _uiState.update {
        it.copy(
          customStickers = items,
          customStickerBitmaps = bitmaps,
        )
      }
    }
  }

  fun loadSamplePhoto(sample: SamplePhoto) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingImage = true, showSampleSheet = false) }
      val context = getApplication<Application>()
      val decoded = ImageProcessor.decodeSampleBitmap(context, sample.drawableResId)
      if (decoded == null) {
        _uiState.update { it.copy(isLoadingImage = false) }
        _events.emit(EditorEvent.ShowMessage("Gagal memuat foto contoh"))
        return@launch
      }
      val thumbs = ImageProcessor.generateFilterThumbnails(decoded)
      val opuscarThumbs = OpuscarStyleEngine.generateOpuscarThumbnails(decoded)
      cachedMask = null
      aiAdvisorJob?.cancel()
      val initialSnapshot = EditorSnapshot()
      _uiState.update {
        it.copy(
          sourceLabel = sample.title,
          sourceUri = null,
          activeSampleId = sample.id,
          originalBitmap = decoded,
          transformedBitmap = decoded,
          processedBitmap = null,
          filterThumbnails = thumbs,
          opuscarThumbnails = opuscarThumbs,
          snapshot = initialSnapshot,
          history = listOf(initialSnapshot),
          historyIndex = 0,
          draftCropRect = CropRect(),
          activeAspectPreset = AspectPreset.FREE,
          selectedTextId = null,
          selectedStickerId = null,
          hasSegmentationMask = false,
          segmentationMethodLabel = null,
          isLoadingImage = false,
          imageWidthPx = decoded.width,
          imageHeightPx = decoded.height,
          aiAdvisorState = AiAdvisorUiState.Idle,
        )
      }
    }
  }

  fun loadPhotoFromUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingImage = true, showSampleSheet = false) }
      val context = getApplication<Application>()
      val decoded = ImageProcessor.decodeUriBitmap(context, uri)
      if (decoded == null) {
        _uiState.update { it.copy(isLoadingImage = false) }
        _events.emit(EditorEvent.ShowMessage("Tidak dapat membaca gambar yang dipilih"))
        return@launch
      }
      val thumbs = ImageProcessor.generateFilterThumbnails(decoded)
      val opuscarThumbs = OpuscarStyleEngine.generateOpuscarThumbnails(decoded)
      cachedMask = null
      aiAdvisorJob?.cancel()
      val initialSnapshot = EditorSnapshot()
      _uiState.update {
        it.copy(
          sourceLabel = "Foto Galeri",
          sourceUri = uri,
          activeSampleId = null,
          originalBitmap = decoded,
          transformedBitmap = decoded,
          processedBitmap = null,
          filterThumbnails = thumbs,
          opuscarThumbnails = opuscarThumbs,
          snapshot = initialSnapshot,
          history = listOf(initialSnapshot),
          historyIndex = 0,
          draftCropRect = CropRect(),
          activeAspectPreset = AspectPreset.FREE,
          selectedTextId = null,
          selectedStickerId = null,
          hasSegmentationMask = false,
          segmentationMethodLabel = null,
          isLoadingImage = false,
          imageWidthPx = decoded.width,
          imageHeightPx = decoded.height,
          aiAdvisorState = AiAdvisorUiState.Idle,
        )
      }
    }
  }

  fun selectTool(tool: EditorTool) {
    _uiState.update { state ->
      val nextDraft =
        if (tool == EditorTool.CROP) state.snapshot.transform.cropRect else state.draftCropRect
      state.copy(
        activeTool = tool,
        draftCropRect = nextDraft,
        selectedTextId = if (tool == EditorTool.TEXT) state.selectedTextId else null,
        selectedStickerId = if (tool == EditorTool.STICKER) state.selectedStickerId else null,
      )
    }
  }

  // Filters & Intensity
  fun selectFilterCategory(category: FilterCategory) {
    _uiState.update { it.copy(activeFilterCategory = category) }
  }

  fun selectFilter(filter: PhotoFilter) {
    val current = _uiState.value.snapshot
    if (current.filter == filter) return
    val nextIntensity = if (filter == PhotoFilter.ORIGINAL) 1f else current.filterIntensity.coerceAtLeast(0.35f)
    commitSnapshot(current.copy(filter = filter, filterIntensity = nextIntensity))
  }

  fun previewFilterIntensity(intensity: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    _uiState.update {
      it.copy(snapshot = it.snapshot.copy(filterIntensity = intensity.coerceIn(0f, 1f)))
    }
  }

  // Lemo Opuscar Artistic Styles
  fun selectOpuscarCategory(category: OpuscarCategory) {
    _uiState.update { it.copy(activeOpuscarCategory = category) }
  }

  fun selectOpuscarStyle(style: OpuscarStyle) {
    val current = _uiState.value.snapshot
    if (current.opuscar.style == style) return
    val nextIntensity =
      if (style == OpuscarStyle.NONE) 0.85f else current.opuscar.intensity.coerceAtLeast(0.45f)
    val next = current.copy(opuscar = current.opuscar.copy(style = style, intensity = nextIntensity))
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  fun previewOpuscarIntensity(intensity: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.copy(
        opuscar = state.snapshot.opuscar.copy(intensity = intensity.coerceIn(0f, 1f))
      )
    _uiState.update { it.copy(snapshot = updated) }
    if (updated.opuscar.style != OpuscarStyle.NONE) {
      scheduleEffectsPreview(updated)
    }
  }

  fun previewOpuscarDetail(detail: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.copy(
        opuscar = state.snapshot.opuscar.copy(detail = detail.coerceIn(0f, 1f))
      )
    _uiState.update { it.copy(snapshot = updated) }
    if (updated.opuscar.isActive) {
      scheduleEffectsPreview(updated)
    }
  }

  fun resetOpuscar() {
    val current = _uiState.value.snapshot
    if (!current.opuscar.isActive && current.opuscar.style == OpuscarStyle.NONE) return
    val next = current.copy(opuscar = OpuscarState())
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  // Adjustments & Auto Enhance
  fun selectAdjustmentParam(param: AdjustmentParam) {
    _uiState.update { it.copy(activeAdjustment = param) }
  }

  fun previewAdjustment(param: AdjustmentParam, value: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated = state.snapshot.copy(adjustments = state.snapshot.adjustments.withParam(param, value))
    _uiState.update { it.copy(snapshot = updated) }
    if (param == AdjustmentParam.BLUR || param == AdjustmentParam.SHARPEN || param == AdjustmentParam.GRAIN) {
      scheduleEffectsPreview(updated)
    }
  }

  fun commitAdjustment() {
    val current = _uiState.value.snapshot
    val baseline = pendingSliderBaseline
    pendingSliderBaseline = null
    if (baseline != null && baseline != current) {
      pushSnapshotAfterBaseline(baseline, current)
    }
  }

  fun resetActiveAdjustment() {
    val state = _uiState.value
    val param = state.activeAdjustment
    val updated =
      state.snapshot.copy(
        adjustments = state.snapshot.adjustments.withParam(param, param.defaultValue)
      )
    if (updated != state.snapshot) {
      commitSnapshot(updated)
      if (param == AdjustmentParam.BLUR || param == AdjustmentParam.SHARPEN || param == AdjustmentParam.GRAIN) {
        scheduleEffectsPreview(updated, immediate = true)
      }
    }
  }

  fun autoEnhance() {
    val base = _uiState.value.transformedBitmap ?: _uiState.value.originalBitmap ?: return
    viewModelScope.launch {
      val auto = ImageProcessor.computeAutoEnhance(base)
      val current = _uiState.value.snapshot
      val next = current.copy(adjustments = auto)
      commitSnapshot(next)
      scheduleEffectsPreview(next, immediate = true)
      _events.emit(EditorEvent.ShowMessage("Penyesuaian otomatis diterapkan"))
    }
  }

  // HSL Per-Color Channel
  fun selectHslBand(band: HslColorBand) {
    _uiState.update { it.copy(activeHslBand = band) }
  }

  fun previewHslHue(value: Float) {
    updateActiveHslBand { it.copy(hueShift = value.coerceIn(-30f, 30f)) }
  }

  fun previewHslSaturation(value: Float) {
    updateActiveHslBand { it.copy(saturationShift = value.coerceIn(-100f, 100f)) }
  }

  fun previewHslLuminance(value: Float) {
    updateActiveHslBand { it.copy(luminanceShift = value.coerceIn(-100f, 100f)) }
  }

  private inline fun updateActiveHslBand(
    transform: (com.example.editor.model.HslBandAdjustment) -> com.example.editor.model.HslBandAdjustment,
  ) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val band = state.activeHslBand
    val currentBand = state.snapshot.hsl.bandOf(band)
    val updated = state.snapshot.copy(hsl = state.snapshot.hsl.withBand(band, transform(currentBand)))
    _uiState.update { it.copy(snapshot = updated) }
    scheduleEffectsPreview(updated)
  }

  fun resetHsl() {
    val current = _uiState.value.snapshot
    if (!current.hsl.isActive) return
    val next = current.copy(hsl = HslState())
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  // Polish Effects (Color Splash, Mirror, Mosaic, Neon Halo, Drip Art, Glitch, Light Leak)
  fun selectEffectTab(tab: PolishEffectTab) {
    _uiState.update { it.copy(activeEffectTab = tab) }
  }

  fun setSplashTarget(target: SplashTargetColor) {
    val current = _uiState.value.snapshot
    val next = current.copy(polishEffects = current.polishEffects.copy(splashTarget = target))
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  fun previewSplashTolerance(value: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.copy(
        polishEffects = state.snapshot.polishEffects.copy(splashTolerance = value.coerceIn(0.1f, 1f))
      )
    _uiState.update { it.copy(snapshot = updated) }
    if (updated.polishEffects.isSplashActive) {
      scheduleEffectsPreview(updated)
    }
  }

  fun setMirrorMode(mode: MirrorMode) {
    val current = _uiState.value.snapshot
    if (current.polishEffects.mirrorMode == mode) return
    val next = current.copy(polishEffects = current.polishEffects.copy(mirrorMode = mode))
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  fun previewMosaicIntensity(value: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.copy(
        polishEffects = state.snapshot.polishEffects.copy(mosaicIntensity = value.coerceIn(0f, 100f))
      )
    _uiState.update { it.copy(snapshot = updated) }
    scheduleEffectsPreview(updated)
  }

  fun setPolishArtEffect(effect: PolishArtEffect) {
    val current = _uiState.value.snapshot
    val next = current.copy(polishEffects = current.polishEffects.copy(artEffect = effect))
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  fun previewArtIntensity(value: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.copy(
        polishEffects = state.snapshot.polishEffects.copy(artIntensity = value.coerceIn(0.05f, 1f))
      )
    _uiState.update { it.copy(snapshot = updated) }
    if (updated.polishEffects.isArtActive) {
      scheduleEffectsPreview(updated)
    }
  }

  fun setArtAccentColor(colorArgb: Long) {
    val current = _uiState.value.snapshot
    val next = current.copy(polishEffects = current.polishEffects.copy(artAccentColorArgb = colorArgb))
    commitSnapshot(next)
    if (next.polishEffects.isArtActive) {
      scheduleEffectsPreview(next, immediate = true)
    }
  }

  fun resetPolishEffects() {
    val current = _uiState.value.snapshot
    if (!current.polishEffects.isActive) return
    val next = current.copy(polishEffects = PolishEffectsState())
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  // Background Removal & Background Blur
  fun detectAndApplyBackgroundRemoval(mode: BackgroundMode = BackgroundMode.BOKEH_BLUR) {
    val base = _uiState.value.transformedBitmap ?: _uiState.value.originalBitmap ?: return
    val existingMask = cachedMask
    if (existingMask != null) {
      val current = _uiState.value.snapshot
      val next =
        current.copy(
          backgroundCutout =
            current.backgroundCutout.copy(
              enabled = mode != BackgroundMode.OFF,
              mode = mode,
            )
        )
      commitSnapshot(next)
      scheduleEffectsPreview(next, immediate = true)
      return
    }

    segmentationJob?.cancel()
    segmentationJob =
      viewModelScope.launch {
        _uiState.update { it.copy(isSegmentingBackground = true) }
        val mask = BackgroundRemover.segmentSubject(base)
        cachedMask = mask
        val current = _uiState.value.snapshot
        val next =
          current.copy(
            backgroundCutout =
              current.backgroundCutout.copy(
                enabled = mode != BackgroundMode.OFF,
                mode = mode,
              )
          )
        _uiState.update {
          it.copy(
            isSegmentingBackground = false,
            hasSegmentationMask = true,
            segmentationMethodLabel = mask.method.label,
          )
        }
        commitSnapshot(next)
        scheduleEffectsPreview(next, immediate = true)
        if (mask.method == SegmentationMethod.EDGE_SALIENCY) {
          _events.emit(
            EditorEvent.ShowMessage("Subjek dipisahkan dengan Deteksi Tepi Lokal (atur Sensitivitas bila perlu)")
          )
        }
      }
  }

  fun setBackgroundMode(mode: BackgroundMode) {
    if (mode == BackgroundMode.OFF) {
      val current = _uiState.value.snapshot
      val next =
        current.copy(
          backgroundCutout = current.backgroundCutout.copy(enabled = false, mode = BackgroundMode.OFF)
        )
      commitSnapshot(next)
      scheduleEffectsPreview(next, immediate = true)
      return
    }
    detectAndApplyBackgroundRemoval(mode)
  }

  fun previewCutoutSensitivity(value: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.copy(
        backgroundCutout = state.snapshot.backgroundCutout.copy(sensitivity = value.coerceIn(0.15f, 0.85f))
      )
    _uiState.update { it.copy(snapshot = updated) }
    scheduleEffectsPreview(updated)
  }

  fun previewCutoutFeather(value: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.copy(
        backgroundCutout = state.snapshot.backgroundCutout.copy(feather = value.coerceIn(0f, 1f))
      )
    _uiState.update { it.copy(snapshot = updated) }
    scheduleEffectsPreview(updated)
  }

  fun previewBackgroundBlurRadius(value: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.copy(
        backgroundCutout = state.snapshot.backgroundCutout.copy(blurRadius = value.coerceIn(2f, 25f))
      )
    _uiState.update { it.copy(snapshot = updated) }
    scheduleEffectsPreview(updated)
  }

  fun toggleInvertMask() {
    val current = _uiState.value.snapshot
    val next =
      current.copy(
        backgroundCutout =
          current.backgroundCutout.copy(invertMask = !current.backgroundCutout.invertMask)
      )
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  fun commitSliderChange() {
    commitAdjustment()
  }

  // Motion Blur
  fun setMotionBlurMode(mode: MotionBlurMode) {
    val current = _uiState.value.snapshot
    if (current.motionBlur.mode == mode) return
    val next = current.copy(motionBlur = current.motionBlur.copy(mode = mode))
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  fun previewMotionIntensity(value: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.copy(
        motionBlur = state.snapshot.motionBlur.copy(intensity = value.coerceIn(0f, 100f))
      )
    _uiState.update { it.copy(snapshot = updated) }
    scheduleEffectsPreview(updated)
  }

  fun previewMotionAngle(degrees: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val normalized = ((degrees % 360f) + 360f) % 360f
    val updated =
      state.snapshot.copy(
        motionBlur = state.snapshot.motionBlur.copy(angleDegrees = normalized)
      )
    _uiState.update { it.copy(snapshot = updated) }
    if (updated.motionBlur.isActive) {
      scheduleEffectsPreview(updated)
    }
  }

  fun setMotionAnglePreset(degrees: Float) {
    val current = _uiState.value.snapshot
    val next = current.copy(motionBlur = current.motionBlur.copy(angleDegrees = degrees))
    commitSnapshot(next)
    if (next.motionBlur.isActive) {
      scheduleEffectsPreview(next, immediate = true)
    }
  }

  fun toggleMotionBackgroundOnly(enabled: Boolean) {
    val base = _uiState.value.transformedBitmap ?: _uiState.value.originalBitmap ?: return
    if (enabled && cachedMask == null) {
      segmentationJob?.cancel()
      segmentationJob =
        viewModelScope.launch {
          _uiState.update { it.copy(isSegmentingBackground = true) }
          val mask = BackgroundRemover.segmentSubject(base)
          cachedMask = mask
          val current = _uiState.value.snapshot
          val next =
            current.copy(motionBlur = current.motionBlur.copy(backgroundOnly = true))
          _uiState.update {
            it.copy(
              isSegmentingBackground = false,
              hasSegmentationMask = true,
              segmentationMethodLabel = mask.method.label,
            )
          }
          commitSnapshot(next)
          scheduleEffectsPreview(next, immediate = true)
        }
      return
    }
    val current = _uiState.value.snapshot
    val next = current.copy(motionBlur = current.motionBlur.copy(backgroundOnly = enabled))
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  fun resetMotionBlur() {
    val current = _uiState.value.snapshot
    if (!current.motionBlur.isActive && current.motionBlur.angleDegrees == 0f) return
    val next = current.copy(motionBlur = com.example.editor.model.MotionBlurState())
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
  }

  // Frames
  fun selectFrameStyle(style: PhotoFrameStyle) {
    val current = _uiState.value.snapshot
    if (current.frame.style == style) return
    commitSnapshot(current.copy(frame = current.frame.copy(style = style)))
  }

  fun previewFrameThickness(thickness: Float) {
    val state = _uiState.value
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    _uiState.update {
      it.copy(snapshot = it.snapshot.copy(frame = it.snapshot.frame.copy(thickness = thickness.coerceIn(0.1f, 1f))))
    }
  }

  // Crop & Transform
  fun rotateLeft() {
    val current = _uiState.value.snapshot
    val turns = ((current.transform.rotationQuarterTurns - 1) % 4 + 4) % 4
    val next = current.copy(transform = current.transform.copy(rotationQuarterTurns = turns))
    commitSnapshot(next, refreshTransform = true)
  }

  fun rotateRight() {
    val current = _uiState.value.snapshot
    val turns = (current.transform.rotationQuarterTurns + 1) % 4
    val next = current.copy(transform = current.transform.copy(rotationQuarterTurns = turns))
    commitSnapshot(next, refreshTransform = true)
  }

  fun toggleFlipHorizontal() {
    val current = _uiState.value.snapshot
    val next =
      current.copy(
        transform = current.transform.copy(flipHorizontal = !current.transform.flipHorizontal)
      )
    commitSnapshot(next, refreshTransform = true)
  }

  fun toggleFlipVertical() {
    val current = _uiState.value.snapshot
    val next =
      current.copy(
        transform = current.transform.copy(flipVertical = !current.transform.flipVertical)
      )
    commitSnapshot(next, refreshTransform = true)
  }

  fun selectAspectPreset(preset: AspectPreset) {
    val base = _uiState.value.transformedBitmap ?: _uiState.value.originalBitmap ?: return
    val imageAspect = base.width.toFloat() / base.height.toFloat().coerceAtLeast(1f)
    val nextCrop =
      if (preset.ratio == null) {
        _uiState.value.draftCropRect
      } else {
        fitCenteredCropForRatio(imageAspect, preset.ratio)
      }
    _uiState.update { it.copy(activeAspectPreset = preset, draftCropRect = nextCrop) }
  }

  fun updateDraftCrop(rect: CropRect) {
    _uiState.update { it.copy(draftCropRect = rect) }
  }

  fun applyCrop() {
    val state = _uiState.value
    val existing = state.snapshot.transform.cropRect
    val draft = state.draftCropRect
    val combined =
      CropRect(
        left = (existing.left + draft.left * existing.width).coerceIn(0f, 0.95f),
        top = (existing.top + draft.top * existing.height).coerceIn(0f, 0.95f),
        right = (existing.left + draft.right * existing.width).coerceIn(0.05f, 1f),
        bottom = (existing.top + draft.bottom * existing.height).coerceIn(0.05f, 1f),
      )
    val next = state.snapshot.copy(transform = state.snapshot.transform.copy(cropRect = combined))
    _uiState.update { it.copy(draftCropRect = CropRect(), activeAspectPreset = AspectPreset.FREE) }
    commitSnapshot(next, refreshTransform = true)
  }

  fun resetCropAndTransform() {
    val current = _uiState.value.snapshot
    val next =
      current.copy(
        transform = com.example.editor.model.TransformState()
      )
    _uiState.update { it.copy(draftCropRect = CropRect(), activeAspectPreset = AspectPreset.FREE) }
    commitSnapshot(next, refreshTransform = true)
  }

  // Drawing
  fun setBrushColor(colorArgb: Long) {
    _uiState.update { it.copy(brushColorArgb = colorArgb, isEraserActive = false) }
  }

  fun setBrushSize(fraction: Float) {
    _uiState.update { it.copy(brushSizeFraction = fraction.coerceIn(0.004f, 0.06f)) }
  }

  fun toggleEraser(enabled: Boolean) {
    _uiState.update { it.copy(isEraserActive = enabled) }
  }

  fun startStroke(point: NormalizedPoint) {
    val state = _uiState.value
    val stroke =
      DrawStroke(
        id = nextOverlayId++,
        points = listOf(point),
        colorArgb = state.brushColorArgb,
        strokeWidthFraction = state.brushSizeFraction,
        isEraser = state.isEraserActive,
      )
    _uiState.update { it.copy(activeStroke = stroke) }
  }

  fun appendStrokePoint(point: NormalizedPoint) {
    _uiState.update { state ->
      val active = state.activeStroke ?: return@update state
      state.copy(activeStroke = active.copy(points = active.points + point))
    }
  }

  fun endStroke() {
    val state = _uiState.value
    val finished = state.activeStroke ?: return
    _uiState.update { it.copy(activeStroke = null) }
    if (finished.points.isNotEmpty()) {
      commitSnapshot(state.snapshot.copy(strokes = state.snapshot.strokes + finished))
    }
  }

  fun clearAllStrokes() {
    val current = _uiState.value.snapshot
    if (current.strokes.isEmpty()) return
    commitSnapshot(current.copy(strokes = emptyList()))
  }

  // Stickers & Custom Local Stickers
  fun selectStickerCategory(category: StickerCategory) {
    _uiState.update { it.copy(activeStickerCategory = category) }
  }

  fun setAutoCutoutOnStickerImport(enabled: Boolean) {
    _uiState.update { it.copy(autoCutoutOnStickerImport = enabled) }
  }

  fun importCustomSticker(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isImportingSticker = true) }
      val autoCutout = _uiState.value.autoCutoutOnStickerImport
      val imported =
        CustomStickerStore.importStickerFromUri(
          context = getApplication(),
          uri = uri,
          autoRemoveBackground = autoCutout,
        )
      if (imported == null) {
        _uiState.update { it.copy(isImportingSticker = false) }
        _events.emit(EditorEvent.ShowMessage("Gagal mengimpor stiker dari penyimpanan"))
        return@launch
      }
      val bmp = CustomStickerStore.getOrDecodeBitmap(imported.filePath)
      _uiState.update { state ->
        val nextMap =
          if (bmp != null) {
            state.customStickerBitmaps + (imported.filePath to bmp)
          } else {
            state.customStickerBitmaps
          }
        state.copy(
          isImportingSticker = false,
          activeStickerCategory = StickerCategory.CUSTOM,
          customStickers = listOf(imported) + state.customStickers,
          customStickerBitmaps = nextMap,
        )
      }
      addCustomStickerOverlay(imported)
      _events.emit(
        EditorEvent.ShowMessage(
          if (autoCutout) "Stiker kustom siap (latar otomatis dipotong)" else "Stiker kustom berhasil diimpor"
        )
      )
    }
  }

  fun deleteCustomSticker(item: CustomStickerItem) {
    viewModelScope.launch {
      CustomStickerStore.deleteSticker(item)
      _uiState.update { state ->
        state.copy(
          customStickers = state.customStickers.filterNot { it.id == item.id },
          customStickerBitmaps = state.customStickerBitmaps - item.filePath,
        )
      }
    }
  }

  fun addCustomStickerOverlay(item: CustomStickerItem) {
    val state = _uiState.value
    val sticker =
      StickerOverlay(
        id = nextOverlayId++,
        customImagePath = item.filePath,
        scale = 1.0f,
      )
    _uiState.update {
      it.copy(
        activeTool = EditorTool.STICKER,
        selectedStickerId = sticker.id,
        selectedTextId = null,
      )
    }
    commitSnapshot(state.snapshot.copy(stickerOverlays = state.snapshot.stickerOverlays + sticker))
  }

  fun addSticker(symbol: String) {
    val state = _uiState.value
    val sticker =
      StickerOverlay(
        id = nextOverlayId++,
        symbol = symbol,
        colorArgb = state.brushColorArgb,
      )
    _uiState.update { it.copy(selectedStickerId = sticker.id, selectedTextId = null) }
    commitSnapshot(state.snapshot.copy(stickerOverlays = state.snapshot.stickerOverlays + sticker))
  }

  fun previewSelectedStickerRotation(degrees: Float) {
    val state = _uiState.value
    val stickerId = state.selectedStickerId ?: return
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.stickerOverlays.map {
        if (it.id == stickerId) it.copy(rotationDeg = degrees.coerceIn(-180f, 180f)) else it
      }
    _uiState.update { it.copy(snapshot = state.snapshot.copy(stickerOverlays = updated)) }
  }

  fun previewSelectedStickerOpacity(opacity: Float) {
    val state = _uiState.value
    val stickerId = state.selectedStickerId ?: return
    if (pendingSliderBaseline == null) {
      pendingSliderBaseline = state.snapshot
    }
    val updated =
      state.snapshot.stickerOverlays.map {
        if (it.id == stickerId) it.copy(opacity = opacity.coerceIn(0.2f, 1f)) else it
      }
    _uiState.update { it.copy(snapshot = state.snapshot.copy(stickerOverlays = updated)) }
  }

  fun flipSelectedStickerHorizontal() {
    val state = _uiState.value
    val stickerId = state.selectedStickerId ?: return
    val updated =
      state.snapshot.stickerOverlays.map {
        if (it.id == stickerId) it.copy(flipHorizontal = !it.flipHorizontal) else it
      }
    commitSnapshot(state.snapshot.copy(stickerOverlays = updated))
  }

  // Text Overlays
  fun openNewTextDialog() {
    _uiState.update { it.copy(showTextDialog = true, editingTextOverlay = null) }
  }

  fun openEditTextDialog(overlay: TextOverlay) {
    _uiState.update { it.copy(showTextDialog = true, editingTextOverlay = overlay) }
  }

  fun dismissTextDialog() {
    _uiState.update { it.copy(showTextDialog = false, editingTextOverlay = null) }
  }

  fun saveTextOverlay(
    text: String,
    colorArgb: Long,
    fontStyle: TextFontStyle,
    boxStyle: TextBoxStyle,
    scale: Float,
    rotationDeg: Float,
    opacity: Float,
  ) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) {
      dismissTextDialog()
      return
    }
    val state = _uiState.value
    val editing = state.editingTextOverlay
    val nextTexts =
      if (editing != null) {
        state.snapshot.textOverlays.map {
          if (it.id == editing.id) {
            it.copy(
              text = trimmed,
              colorArgb = colorArgb,
              fontStyle = fontStyle,
              boxStyle = boxStyle,
              scale = scale,
              rotationDeg = rotationDeg,
              opacity = opacity,
            )
          } else {
            it
          }
        }
      } else {
        val item =
          TextOverlay(
            id = nextOverlayId++,
            text = trimmed,
            colorArgb = colorArgb,
            fontStyle = fontStyle,
            boxStyle = boxStyle,
            scale = scale,
            rotationDeg = rotationDeg,
            opacity = opacity,
          )
        state.snapshot.textOverlays + item
      }
    _uiState.update {
      it.copy(
        showTextDialog = false,
        editingTextOverlay = null,
        selectedTextId = editing?.id ?: nextTexts.lastOrNull()?.id,
        selectedStickerId = null,
      )
    }
    commitSnapshot(state.snapshot.copy(textOverlays = nextTexts))
  }

  fun updateSelectedTextFont(fontStyle: TextFontStyle) {
    val state = _uiState.value
    val textId = state.selectedTextId ?: return
    val next =
      state.snapshot.textOverlays.map {
        if (it.id == textId) it.copy(fontStyle = fontStyle) else it
      }
    commitSnapshot(state.snapshot.copy(textOverlays = next))
  }

  fun updateSelectedTextBoxStyle(boxStyle: TextBoxStyle) {
    val state = _uiState.value
    val textId = state.selectedTextId ?: return
    val next =
      state.snapshot.textOverlays.map {
        if (it.id == textId) it.copy(boxStyle = boxStyle) else it
      }
    commitSnapshot(state.snapshot.copy(textOverlays = next))
  }

  fun selectText(id: Long?) {
    _uiState.update { state ->
      state.copy(
        selectedTextId = id,
        selectedStickerId = null,
        activeTool = if (id != null) EditorTool.TEXT else state.activeTool,
      )
    }
  }

  fun selectSticker(id: Long?) {
    _uiState.update { state ->
      state.copy(
        selectedStickerId = id,
        selectedTextId = null,
        activeTool = if (id != null) EditorTool.STICKER else state.activeTool,
      )
    }
  }

  fun moveTextOverlay(id: Long, dxNorm: Float, dyNorm: Float) {
    _uiState.update { state ->
      val updated =
        state.snapshot.textOverlays.map { item ->
          if (item.id == id) {
            item.copy(
              x = (item.x + dxNorm).coerceIn(0.05f, 0.95f),
              y = (item.y + dyNorm).coerceIn(0.05f, 0.95f),
            )
          } else {
            item
          }
        }
      state.copy(snapshot = state.snapshot.copy(textOverlays = updated))
    }
  }

  fun moveStickerOverlay(id: Long, dxNorm: Float, dyNorm: Float) {
    _uiState.update { state ->
      val updated =
        state.snapshot.stickerOverlays.map { item ->
          if (item.id == id) {
            item.copy(
              x = (item.x + dxNorm).coerceIn(0.05f, 0.95f),
              y = (item.y + dyNorm).coerceIn(0.05f, 0.95f),
            )
          } else {
            item
          }
        }
      state.copy(snapshot = state.snapshot.copy(stickerOverlays = updated))
    }
  }

  fun scaleSelectedOverlay(scale: Float) {
    val state = _uiState.value
    val textId = state.selectedTextId
    val stickerId = state.selectedStickerId
    val clamped = scale.coerceIn(0.4f, 2.8f)
    if (textId != null) {
      val updated =
        state.snapshot.textOverlays.map {
          if (it.id == textId) it.copy(scale = clamped) else it
        }
      _uiState.update { it.copy(snapshot = state.snapshot.copy(textOverlays = updated)) }
    } else if (stickerId != null) {
      val updated =
        state.snapshot.stickerOverlays.map {
          if (it.id == stickerId) it.copy(scale = clamped) else it
        }
      _uiState.update { it.copy(snapshot = state.snapshot.copy(stickerOverlays = updated)) }
    }
  }

  fun deleteSelectedOverlay() {
    val state = _uiState.value
    val textId = state.selectedTextId
    val stickerId = state.selectedStickerId
    if (textId != null) {
      val next = state.snapshot.textOverlays.filterNot { it.id == textId }
      _uiState.update { it.copy(selectedTextId = null) }
      commitSnapshot(state.snapshot.copy(textOverlays = next))
    } else if (stickerId != null) {
      val next = state.snapshot.stickerOverlays.filterNot { it.id == stickerId }
      _uiState.update { it.copy(selectedStickerId = null) }
      commitSnapshot(state.snapshot.copy(stickerOverlays = next))
    }
  }

  fun commitCurrentOverlayState() {
    val state = _uiState.value
    val currentHistoryTip = state.history.getOrNull(state.historyIndex)
    if (currentHistoryTip != null && currentHistoryTip != state.snapshot) {
      pushSnapshotAfterBaseline(currentHistoryTip, state.snapshot)
    }
  }

  // History
  fun undo() {
    val state = _uiState.value
    if (!state.canUndo) return
    val newIdx = state.historyIndex - 1
    val restored = state.history[newIdx]
    val transformChanged = restored.transform != state.snapshot.transform
    val pixelEffectsChanged = hasPixelEffectDifference(restored, state.snapshot)
    _uiState.update {
      it.copy(
        snapshot = restored,
        historyIndex = newIdx,
        draftCropRect = CropRect(),
        selectedTextId = null,
        selectedStickerId = null,
      )
    }
    if (transformChanged) refreshTransformedPreview(restored)
    else if (pixelEffectsChanged) scheduleEffectsPreview(restored, immediate = true)
  }

  fun redo() {
    val state = _uiState.value
    if (!state.canRedo) return
    val newIdx = state.historyIndex + 1
    val restored = state.history[newIdx]
    val transformChanged = restored.transform != state.snapshot.transform
    val pixelEffectsChanged = hasPixelEffectDifference(restored, state.snapshot)
    _uiState.update {
      it.copy(
        snapshot = restored,
        historyIndex = newIdx,
        draftCropRect = CropRect(),
      )
    }
    if (transformChanged) refreshTransformedPreview(restored)
    else if (pixelEffectsChanged) scheduleEffectsPreview(restored, immediate = true)
  }

  fun resetAllEdits() {
    val state = _uiState.value
    if (state.snapshot.isOriginal) return
    _uiState.update {
      it.copy(
        draftCropRect = CropRect(),
        activeAspectPreset = AspectPreset.FREE,
        selectedTextId = null,
        selectedStickerId = null,
      )
    }
    commitSnapshot(EditorSnapshot(), refreshTransform = true)
  }

  fun setComparingOriginal(comparing: Boolean) {
    _uiState.update { it.copy(isComparingOriginal = comparing) }
  }

  fun setShowSampleSheet(show: Boolean) {
    _uiState.update { it.copy(showSampleSheet = show) }
  }

  fun setShowExportSheet(show: Boolean) {
    _uiState.update { it.copy(showExportSheet = show) }
  }

  fun exportToGallery(format: ExportFormat) {
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true) }
      val context = getApplication<Application>()
      val state = _uiState.value
      val sampleRes =
        StudioCatalog.samples.firstOrNull { it.id == state.activeSampleId }?.drawableResId
      val fullSource =
        ImageProcessor.decodeFullResForExport(context, state.sourceUri, sampleRes)
          ?: state.originalBitmap

      if (fullSource == null) {
        _uiState.update { it.copy(isExporting = false) }
        _events.emit(EditorEvent.ShowMessage("Tidak ada foto untuk diekspor"))
        return@launch
      }

      val rendered = ImageProcessor.renderEditedBitmap(context, fullSource, state.snapshot)
      if (MediaExporter.requiresSafDocumentOnThisDevice()) {
        _uiState.update {
          it.copy(
            isExporting = false,
            showExportSheet = false,
            pendingSafBitmap = rendered,
            pendingSafFormat = format,
          )
        }
        _events.emit(
          EditorEvent.LaunchSafCreateDocument(
            fileName = "Lumina_${System.currentTimeMillis()}.${format.extension}",
            mimeType = format.mimeType,
          )
        )
        return@launch
      }

      val result = MediaExporter.saveToMediaStore(context, rendered, format)
      _uiState.update { it.copy(isExporting = false, showExportSheet = false) }
      if (result.isSuccess) {
        _events.emit(EditorEvent.ShowMessage("Foto berhasil disimpan ke Galeri (${rendered.width}×${rendered.height})"))
      } else {
        _events.emit(EditorEvent.ShowMessage("Gagal menyimpan foto ke Galeri"))
      }
    }
  }

  fun completeSafExport(uri: Uri?) {
    val state = _uiState.value
    val bitmap = state.pendingSafBitmap
    val format = state.pendingSafFormat
    _uiState.update { it.copy(pendingSafBitmap = null) }
    if (uri == null || bitmap == null) return

    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true) }
      val res = MediaExporter.writeToDocumentUri(getApplication(), uri, bitmap, format)
      _uiState.update { it.copy(isExporting = false) }
      if (res.isSuccess) {
        _events.emit(EditorEvent.ShowMessage("Foto berhasil disimpan (${bitmap.width}×${bitmap.height})"))
      } else {
        _events.emit(EditorEvent.ShowMessage("Gagal menyimpan foto"))
      }
    }
  }

  fun shareEditedPhoto(format: ExportFormat) {
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true) }
      val context = getApplication<Application>()
      val state = _uiState.value
      val sampleRes =
        StudioCatalog.samples.firstOrNull { it.id == state.activeSampleId }?.drawableResId
      val fullSource =
        ImageProcessor.decodeFullResForExport(context, state.sourceUri, sampleRes)
          ?: state.originalBitmap
      if (fullSource == null) {
        _uiState.update { it.copy(isExporting = false) }
        _events.emit(EditorEvent.ShowMessage("Tidak ada foto untuk dibagikan"))
        return@launch
      }

      val rendered = ImageProcessor.renderEditedBitmap(context, fullSource, state.snapshot)
      val shareResult = MediaExporter.createShareUri(context, rendered, format)
      _uiState.update { it.copy(isExporting = false, showExportSheet = false) }
      shareResult.onSuccess { shareUri ->
        _events.emit(EditorEvent.LaunchShareSheet(shareUri, format.mimeType))
      }.onFailure {
        _events.emit(EditorEvent.ShowMessage("Gagal menyiapkan foto untuk dibagikan"))
      }
    }
  }

  private fun hasPixelEffectDifference(a: EditorSnapshot, b: EditorSnapshot): Boolean =
    a.opuscar != b.opuscar ||
      a.adjustments.blur != b.adjustments.blur ||
      a.adjustments.sharpen != b.adjustments.sharpen ||
      a.adjustments.grain != b.adjustments.grain ||
      a.hsl != b.hsl ||
      a.polishEffects != b.polishEffects ||
      a.backgroundCutout != b.backgroundCutout ||
      a.motionBlur != b.motionBlur

  private fun hasAnyPixelEffect(s: EditorSnapshot): Boolean =
    s.opuscar.isActive ||
      s.adjustments.blur > 0.5f ||
      s.adjustments.sharpen > 0.5f ||
      s.adjustments.grain > 0.5f ||
      s.hsl.isActive ||
      s.polishEffects.isActive ||
      s.backgroundCutout.isActive ||
      s.motionBlur.isActive

  private fun commitSnapshot(
    newSnapshot: EditorSnapshot,
    refreshTransform: Boolean = false,
  ) {
    _uiState.update { state ->
      val truncated = state.history.subList(0, state.historyIndex + 1)
      val nextHistory = (truncated + newSnapshot).takeLast(30)
      state.copy(
        snapshot = newSnapshot,
        history = nextHistory,
        historyIndex = nextHistory.lastIndex,
      )
    }
    if (refreshTransform) {
      refreshTransformedPreview(newSnapshot)
    }
  }

  private fun pushSnapshotAfterBaseline(
    baseline: EditorSnapshot,
    newSnapshot: EditorSnapshot,
  ) {
    _uiState.update { state ->
      val baseIndex = state.historyIndex.coerceIn(0, state.history.lastIndex)
      val truncated = state.history.subList(0, baseIndex + 1)
      val nextHistory = (truncated + newSnapshot).takeLast(30)
      state.copy(
        snapshot = newSnapshot,
        history = nextHistory,
        historyIndex = nextHistory.lastIndex,
      )
    }
  }

  private fun refreshTransformedPreview(snapshot: EditorSnapshot) {
    val original = _uiState.value.originalBitmap ?: return
    cachedMask = null
    transformJob?.cancel()
    transformJob =
      viewModelScope.launch {
        val transformed = ImageProcessor.applyTransform(original, snapshot.transform)
        val thumbs = ImageProcessor.generateFilterThumbnails(transformed)
        val opuscarThumbs = OpuscarStyleEngine.generateOpuscarThumbnails(transformed)
        _uiState.update {
          it.copy(
            transformedBitmap = transformed,
            filterThumbnails = thumbs,
            opuscarThumbnails = opuscarThumbs,
            processedBitmap = null,
            hasSegmentationMask = false,
            segmentationMethodLabel = null,
            imageWidthPx = transformed.width,
            imageHeightPx = transformed.height,
          )
        }
        if (hasAnyPixelEffect(snapshot)) {
          scheduleEffectsPreview(snapshot, immediate = true)
        }
      }
  }

  private fun scheduleEffectsPreview(snapshot: EditorSnapshot, immediate: Boolean = false) {
    effectsJob?.cancel()
    if (!hasAnyPixelEffect(snapshot)) {
      _uiState.update { it.copy(processedBitmap = null) }
      return
    }
    effectsJob =
      viewModelScope.launch {
        if (!immediate) delay(55L)
        val base = _uiState.value.transformedBitmap ?: _uiState.value.originalBitmap ?: return@launch
        val needsMask =
          snapshot.backgroundCutout.isActive ||
            (snapshot.motionBlur.isActive && snapshot.motionBlur.backgroundOnly) ||
            (snapshot.polishEffects.isArtActive && snapshot.polishEffects.needsSegmentationMask)
        if (needsMask && cachedMask == null) {
          val mask = BackgroundRemover.segmentSubject(base)
          cachedMask = mask
          _uiState.update {
            it.copy(
              hasSegmentationMask = true,
              segmentationMethodLabel = mask.method.label,
            )
          }
        }
        val processed = ImageProcessor.processPixelEffects(base, snapshot, cachedMask)
        _uiState.update { it.copy(processedBitmap = processed) }
      }
  }

  // Gemini AI Photo Studio Advisor
  fun updateAiPrompt(text: String) {
    _uiState.update { it.copy(aiPromptInput = text) }
  }

  fun analyzePhotoWithGemini(goalOverride: String? = null) {
    val state = _uiState.value
    val targetBitmap = state.displayBitmap ?: state.transformedBitmap ?: state.originalBitmap ?: return
    val effectiveGoal =
      (goalOverride ?: state.aiPromptInput).trim().ifEmpty { "Otomatis Terbaik" }

    if (goalOverride != null) {
      _uiState.update { it.copy(aiPromptInput = goalOverride) }
    }

    aiAdvisorJob?.cancel()
    aiAdvisorJob =
      viewModelScope.launch {
        _uiState.update { it.copy(aiAdvisorState = AiAdvisorUiState.Loading(effectiveGoal)) }
        try {
          val recipe =
            GeminiPhotoAdvisor.analyzeAndSuggestRecipe(
              bitmap = targetBitmap,
              userGoal = effectiveGoal,
              onStreamingChunk = { chars ->
                _uiState.update { current ->
                  current.copy(aiAdvisorState = AiAdvisorUiState.Streaming(effectiveGoal, chars))
                }
              },
            )
          _uiState.update { it.copy(aiAdvisorState = AiAdvisorUiState.Success(recipe)) }
        } catch (e: TimeoutCancellationException) {
          Log.e("PhotoEditorViewModel", "Gemini AI analysis timed out after fallback", e)
          _uiState.update {
            it.copy(
              aiAdvisorState =
                AiAdvisorUiState.Error(
                  "Permintaan AI melebihi batas waktu. Periksa koneksi internet lalu coba lagi.",
                ),
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e("PhotoEditorViewModel", "Gemini AI analysis failed", e)
          _uiState.update {
            it.copy(
              aiAdvisorState =
                AiAdvisorUiState.Error(
                  e.localizedMessage ?: "Gagal menjalankan analisis AI Gemini.",
                ),
            )
          }
        }
      }
  }

  fun applyAiRecipe(recipe: AiEditRecipe) {
    val current = _uiState.value.snapshot
    val next =
      current.copy(
        filter = recipe.filter,
        filterIntensity = recipe.filterIntensity,
        adjustments = recipe.adjustments,
      )
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
    viewModelScope.launch {
      _events.emit(EditorEvent.ShowMessage("Resep AI \"${recipe.styleTitle}\" diterapkan"))
    }
  }

  fun applyAiCaptionOverlay(recipe: AiEditRecipe) {
    val caption = recipe.suggestedCaption.trim()
    if (caption.isEmpty()) return
    val state = _uiState.value
    val overlay =
      TextOverlay(
        id = nextOverlayId++,
        text = caption,
        x = 0.5f,
        y = 0.82f,
        fontStyle = recipe.suggestedFontStyle,
        boxStyle = TextBoxStyle.PILL,
      )
    _uiState.update {
      it.copy(
        selectedTextId = overlay.id,
        selectedStickerId = null,
      )
    }
    commitSnapshot(state.snapshot.copy(textOverlays = state.snapshot.textOverlays + overlay))
    viewModelScope.launch {
      _events.emit(EditorEvent.ShowMessage("Caption \"$caption\" ditambahkan"))
    }
  }

  fun resetAiAdvisor() {
    aiAdvisorJob?.cancel()
    _uiState.update { it.copy(aiAdvisorState = AiAdvisorUiState.Idle) }
  }

  fun applyCloudPreset(preset: StudioPreset) {
    val current = _uiState.value.snapshot
    val next =
      current.copy(
        filter = preset.resolvedFilter(),
        filterIntensity = preset.filterIntensity.toFloat().coerceIn(0f, 1f),
        adjustments = preset.toAdjustments(),
        frame = preset.toFrameState(),
      )
    commitSnapshot(next)
    scheduleEffectsPreview(next, immediate = true)
    showMessage("Preset \"${preset.title}\" diterapkan")
  }

  fun showMessage(message: String) {
    viewModelScope.launch {
      _events.emit(EditorEvent.ShowMessage(message))
    }
  }

  fun applyExternalAiAction(action: StudioEditAction): String {
    if (action.resetAll &&
      action.opuscarStyle == null &&
      action.photoFilter == null &&
      action.brightness == null &&
      action.contrast == null &&
      action.saturation == null &&
      action.warmth == null &&
      action.fade == null &&
      action.vignette == null &&
      action.sharpen == null &&
      action.captionText.isNullOrBlank()
    ) {
      resetAllEdits()
      return "Semua editan foto direset ke asli."
    }

    val baseSnapshot = if (action.resetAll) EditorSnapshot() else _uiState.value.snapshot
    val appliedParts = mutableListOf<String>()

    var nextOpuscar = baseSnapshot.opuscar
    if (action.opuscarStyle != null) {
      val resolvedIntensity =
        action.opuscarIntensity
          ?: if (action.opuscarStyle == OpuscarStyle.NONE) 0.85f else baseSnapshot.opuscar.intensity.coerceAtLeast(0.55f)
      nextOpuscar =
        nextOpuscar.copy(
          style = action.opuscarStyle,
          intensity = resolvedIntensity.coerceIn(0f, 1f),
          detail = (action.opuscarDetail ?: nextOpuscar.detail).coerceIn(0f, 1f),
        )
      appliedParts.add("Opuscar ${action.opuscarStyle.label}")
    } else if (action.opuscarIntensity != null || action.opuscarDetail != null) {
      nextOpuscar =
        nextOpuscar.copy(
          intensity = (action.opuscarIntensity ?: nextOpuscar.intensity).coerceIn(0f, 1f),
          detail = (action.opuscarDetail ?: nextOpuscar.detail).coerceIn(0f, 1f),
        )
      appliedParts.add("Opuscar disesuaikan")
    }

    var nextFilter = baseSnapshot.filter
    var nextFilterIntensity = baseSnapshot.filterIntensity
    if (action.photoFilter != null) {
      nextFilter = action.photoFilter
      nextFilterIntensity =
        (action.filterIntensity ?: if (nextFilter == PhotoFilter.ORIGINAL) 1f else 0.8f).coerceIn(0f, 1f)
      appliedParts.add("Filter ${nextFilter.label}")
    }

    var nextAdj = baseSnapshot.adjustments
    if (action.brightness != null) {
      nextAdj = nextAdj.copy(brightness = action.brightness.coerceIn(-100f, 100f))
      appliedParts.add("Kecerahan ${action.brightness.toInt()}")
    }
    if (action.contrast != null) {
      nextAdj = nextAdj.copy(contrast = action.contrast.coerceIn(-100f, 100f))
      appliedParts.add("Kontras ${action.contrast.toInt()}")
    }
    if (action.saturation != null) {
      nextAdj = nextAdj.copy(saturation = action.saturation.coerceIn(-100f, 100f))
      appliedParts.add("Saturasi ${action.saturation.toInt()}")
    }
    if (action.warmth != null) {
      nextAdj = nextAdj.copy(warmth = action.warmth.coerceIn(-100f, 100f))
      appliedParts.add("Hangat ${action.warmth.toInt()}")
    }
    if (action.fade != null) {
      nextAdj = nextAdj.copy(fade = action.fade.coerceIn(0f, 100f))
      appliedParts.add("Pudar ${action.fade.toInt()}")
    }
    if (action.vignette != null) {
      nextAdj = nextAdj.copy(vignette = action.vignette.coerceIn(0f, 100f))
      appliedParts.add("Vinyet ${action.vignette.toInt()}")
    }
    if (action.sharpen != null) {
      nextAdj = nextAdj.copy(sharpen = action.sharpen.coerceIn(0f, 100f))
      appliedParts.add("Ketajaman ${action.sharpen.toInt()}")
    }

    var nextTexts = baseSnapshot.textOverlays
    val caption = action.captionText?.trim()
    if (!caption.isNullOrEmpty()) {
      val overlay =
        TextOverlay(
          id = nextOverlayId++,
          text = caption,
          x = 0.5f,
          y = 0.84f,
          fontStyle = action.captionFont ?: TextFontStyle.MODERN,
          boxStyle = TextBoxStyle.PILL,
        )
      nextTexts = nextTexts + overlay
      _uiState.update { it.copy(selectedTextId = overlay.id, selectedStickerId = null) }
      appliedParts.add("Caption \"$caption\"")
    }

    val nextSnapshot =
      baseSnapshot.copy(
        filter = nextFilter,
        filterIntensity = nextFilterIntensity,
        opuscar = nextOpuscar,
        adjustments = nextAdj,
        textOverlays = nextTexts,
      )
    commitSnapshot(nextSnapshot, refreshTransform = action.resetAll)
    if (!action.resetAll) {
      scheduleEffectsPreview(nextSnapshot, immediate = true)
    }
    return if (appliedParts.isEmpty()) {
      "Tidak ada parameter foto yang berubah."
    } else {
      "Diterapkan ke Foto: ${appliedParts.joinToString(", ")}"
    }
  }

  private fun fitCenteredCropForRatio(imageAspect: Float, targetRatio: Float): CropRect {
    return if (targetRatio > imageAspect) {
      val h = (imageAspect / targetRatio).coerceIn(0.1f, 1f)
      val top = (1f - h) / 2f
      CropRect(0f, top, 1f, top + h)
    } else {
      val w = (targetRatio / imageAspect).coerceIn(0.1f, 1f)
      val left = (1f - w) / 2f
      CropRect(left, 0f, left + w, 1f)
    }
  }
}
