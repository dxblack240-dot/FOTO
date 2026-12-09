package com.example.video.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.ai.bridge.StudioEditAction
import com.example.editor.engine.OpuscarStyleEngine
import com.example.editor.model.OpuscarCategory
import com.example.editor.model.OpuscarState
import com.example.editor.model.OpuscarStyle
import com.example.editor.model.TextFontStyle
import com.example.video.engine.VideoAssetHelper
import com.example.video.engine.VideoEffectsBuilder
import com.example.video.engine.VideoEffectsBuilder.toShaderParams
import com.example.video.engine.VideoShaderParams
import com.example.video.model.VideoAspectPreset
import com.example.video.model.VideoEditConfig
import com.example.video.model.VideoEditorTool
import com.example.video.model.VideoExportStatus
import com.example.video.model.VideoTextPosition
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class VideoEditorUiState(
  val sourceLabel: String = "Klip Sinema Contoh",
  val sourceUri: Uri? = null,
  val isSampleVideo: Boolean = true,
  val isLoadingVideo: Boolean = true,
  val isPlaying: Boolean = false,
  val isLooping: Boolean = true,
  val playbackPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val videoWidth: Int = 640,
  val videoHeight: Int = 360,
  val timelineThumbnails: List<Bitmap> = emptyList(),
  val opuscarThumbnails: Map<OpuscarStyle, Bitmap> = emptyMap(),
  val activeOpuscarCategory: OpuscarCategory = OpuscarCategory.ALL,
  val activeTool: VideoEditorTool = VideoEditorTool.OPUSCAR,
  val config: VideoEditConfig = VideoEditConfig(),
  val exportStatus: VideoExportStatus = VideoExportStatus(),
  val showExportSheet: Boolean = false,
  val pendingSafFile: File? = null,
)

sealed interface VideoEditorEvent {
  data class ShowMessage(val message: String) : VideoEditorEvent
  data class LaunchShareVideo(val uri: Uri) : VideoEditorEvent
  data class LaunchSafCreateVideo(val fileName: String) : VideoEditorEvent
}

@OptIn(UnstableApi::class)
class VideoEditorViewModel(application: Application) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(VideoEditorUiState())
  val uiState: StateFlow<VideoEditorUiState> = _uiState.asStateFlow()

  private val _events = MutableSharedFlow<VideoEditorEvent>()
  val events: SharedFlow<VideoEditorEvent> = _events.asSharedFlow()

  @Volatile
  private var liveShaderParams: VideoShaderParams = VideoShaderParams()

  val exoPlayer: ExoPlayer =
    ExoPlayer.Builder(application).build().apply {
      repeatMode = Player.REPEAT_MODE_ONE
    }

  private var positionTickerJob: Job? = null
  private var pausedRefreshJob: Job? = null
  private var exportProgressJob: Job? = null
  private var activeTransformer: Transformer? = null
  private var currentPreparedUri: Uri? = null
  private var pendingExportFile: File? = null

  private val playerListener =
    object : Player.Listener {
      override fun onIsPlayingChanged(isPlaying: Boolean) {
        _uiState.update { it.copy(isPlaying = isPlaying) }
        if (isPlaying) {
          startPositionTicker()
        } else {
          positionTickerJob?.cancel()
          _uiState.update { it.copy(playbackPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)) }
        }
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) {
          val d = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: _uiState.value.durationMs
          _uiState.update { state ->
            val resolvedEnd =
              if (state.config.trimEndMs <= 0L || state.config.trimEndMs > d) d else state.config.trimEndMs
            state.copy(
              isLoadingVideo = false,
              durationMs = d,
              config = state.config.copy(trimEndMs = resolvedEnd),
            )
          }
        }
      }

      override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) {
          _uiState.update {
            it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
          }
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        _uiState.update { it.copy(isLoadingVideo = false, isPlaying = false) }
        showMessage("Pemutar video mengalami kendala: ${error.errorCodeName}")
      }
    }

  init {
    exoPlayer.addListener(playerListener)
    loadSampleVideo()
  }

  fun loadSampleVideo() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingVideo = true) }
      val file = VideoAssetHelper.ensureSampleVideoFile(getApplication())
      if (file == null) {
        _uiState.update { it.copy(isLoadingVideo = false, sourceUri = null) }
        showMessage("Pilih video dari galeri untuk mulai mengedit")
        return@launch
      }
      loadVideoUriInternal(
        uri = Uri.fromFile(file),
        label = "Klip Sinema Contoh",
        isSample = true,
      )
    }
  }

  fun loadVideoFromUri(uri: Uri) {
    viewModelScope.launch {
      loadVideoUriInternal(
        uri = uri,
        label = "Video Galeri",
        isSample = false,
      )
    }
  }

  private suspend fun loadVideoUriInternal(uri: Uri, label: String, isSample: Boolean) {
    _uiState.update { it.copy(isLoadingVideo = true) }
    val context = getApplication<Application>()
    val meta = VideoAssetHelper.readVideoMetadata(context, uri, label)
    val initialConfig = VideoEditConfig(trimEndMs = meta.durationMs)
    liveShaderParams = initialConfig.toShaderParams()

    currentPreparedUri = uri
    _uiState.update {
      it.copy(
        sourceLabel = meta.displayLabel,
        sourceUri = uri,
        isSampleVideo = isSample,
        durationMs = meta.durationMs,
        videoWidth = meta.width,
        videoHeight = meta.height,
        playbackPositionMs = 0L,
        config = initialConfig,
        timelineThumbnails = emptyList(),
        opuscarThumbnails = emptyMap(),
      )
    }

    repreparePlayerWithEffects(
      uri = uri,
      config = initialConfig,
      seekMs = 0L,
      autoPlay = true,
    )

    // Extract filmstrip thumbnails and Opuscar preview thumbnails asynchronously
    viewModelScope.launch {
      val timeline =
        VideoAssetHelper.extractTimelineThumbnails(
          context = context,
          uri = uri,
          durationMs = meta.durationMs.coerceAtLeast(1000L),
          count = 8,
        )
      val sampleFrame =
        VideoAssetHelper.extractSampleFrameForPreview(
          context = context,
          uri = uri,
          durationMs = meta.durationMs,
        )
      val opuscarThumbs =
        if (sampleFrame != null) {
          OpuscarStyleEngine.generateOpuscarThumbnails(sampleFrame)
        } else {
          emptyMap()
        }
      _uiState.update {
        it.copy(
          timelineThumbnails = timeline,
          opuscarThumbnails = opuscarThumbs,
        )
      }
    }
  }

  // Transport controls
  fun togglePlayPause() {
    if (_uiState.value.sourceUri == null) return
    if (exoPlayer.isPlaying) {
      exoPlayer.pause()
    } else {
      val state = _uiState.value
      val start = state.config.trimStartMs
      val end = state.config.trimEndMs.takeIf { it > start } ?: state.durationMs
      if (end > 0L && (exoPlayer.currentPosition < start || exoPlayer.currentPosition >= end - 60L)) {
        exoPlayer.seekTo(start)
      }
      exoPlayer.play()
    }
  }

  fun seekTo(positionMs: Long) {
    val state = _uiState.value
    val maxPos = state.durationMs.coerceAtLeast(0L)
    val clamped = positionMs.coerceIn(0L, maxPos)
    exoPlayer.seekTo(clamped)
    _uiState.update { it.copy(playbackPositionMs = clamped) }
  }

  fun skipBy(deltaMs: Long) {
    seekTo(exoPlayer.currentPosition + deltaMs)
  }

  fun toggleLooping() {
    val next = !_uiState.value.isLooping
    exoPlayer.repeatMode = if (next) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    _uiState.update { it.copy(isLooping = next) }
  }

  fun toggleMuteAudio() {
    val nextMuted = !_uiState.value.config.muteAudio
    exoPlayer.volume = if (nextMuted) 0f else 1f
    _uiState.update { it.copy(config = it.config.copy(muteAudio = nextMuted)) }
  }

  fun selectTool(tool: VideoEditorTool) {
    _uiState.update { it.copy(activeTool = tool) }
  }

  // Lemo Opuscar controls (zero-stutter 60fps live GPU shader update)
  fun selectOpuscarCategory(category: OpuscarCategory) {
    _uiState.update { it.copy(activeOpuscarCategory = category) }
  }

  fun selectOpuscarStyle(style: OpuscarStyle) {
    val current = _uiState.value.config
    val nextIntensity =
      if (style == OpuscarStyle.NONE) 0.85f else current.opuscar.intensity.coerceAtLeast(0.45f)
    val nextConfig = current.copy(opuscar = current.opuscar.copy(style = style, intensity = nextIntensity))
    updateShaderConfigLive(nextConfig)
  }

  fun updateOpuscarIntensity(intensity: Float) {
    val current = _uiState.value.config
    val nextConfig =
      current.copy(opuscar = current.opuscar.copy(intensity = intensity.coerceIn(0f, 1f)))
    updateShaderConfigLive(nextConfig)
  }

  fun updateOpuscarDetail(detail: Float) {
    val current = _uiState.value.config
    val nextConfig =
      current.copy(opuscar = current.opuscar.copy(detail = detail.coerceIn(0f, 1f)))
    updateShaderConfigLive(nextConfig)
  }

  fun resetOpuscar() {
    val nextConfig = _uiState.value.config.copy(opuscar = OpuscarState())
    updateShaderConfigLive(nextConfig)
  }

  // Color Grading & Playback Speed
  fun updateBrightness(value: Float) {
    val nextConfig = _uiState.value.config.copy(brightness = value.coerceIn(-0.45f, 0.45f))
    updateShaderConfigLive(nextConfig)
  }

  fun updateContrast(value: Float) {
    val nextConfig = _uiState.value.config.copy(contrast = value.coerceIn(-0.45f, 0.65f))
    updateShaderConfigLive(nextConfig)
  }

  fun updateSaturation(value: Float) {
    val nextConfig = _uiState.value.config.copy(saturation = value.coerceIn(-1f, 1f))
    updateShaderConfigLive(nextConfig)
  }

  fun resetColorGrading() {
    val nextConfig = _uiState.value.config.copy(brightness = 0f, contrast = 0f, saturation = 0f)
    updateShaderConfigLive(nextConfig)
  }

  fun setSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.5f, 2.0f)
    exoPlayer.setPlaybackSpeed(clamped)
    _uiState.update { it.copy(config = it.config.copy(speed = clamped)) }
  }

  // Trim Controls
  fun updateTrimRange(startMs: Long, endMs: Long) {
    val duration = _uiState.value.durationMs.coerceAtLeast(500L)
    val minSpan = 500L.coerceAtMost(duration)
    val safeStart = startMs.coerceIn(0L, (duration - minSpan).coerceAtLeast(0L))
    val safeEnd = endMs.coerceIn((safeStart + minSpan).coerceAtMost(duration), duration)
    _uiState.update { state ->
      state.copy(config = state.config.copy(trimStartMs = safeStart, trimEndMs = safeEnd))
    }
    val cur = exoPlayer.currentPosition
    if (cur < safeStart || cur > safeEnd) {
      seekTo(safeStart)
    }
  }

  // Structural Effects (Rotation, Aspect, Text Title)
  fun rotate90Clockwise() {
    val nextRot = (_uiState.value.config.rotationDegrees + 90) % 360
    applyStructuralConfig(_uiState.value.config.copy(rotationDegrees = nextRot))
  }

  fun selectAspectPreset(preset: VideoAspectPreset) {
    if (_uiState.value.config.aspectPreset == preset) return
    applyStructuralConfig(_uiState.value.config.copy(aspectPreset = preset))
  }

  fun updateOverlayText(
    text: String,
    colorArgb: Long = _uiState.value.config.overlayColorArgb,
    fontStyle: TextFontStyle = _uiState.value.config.overlayFontStyle,
    position: VideoTextPosition = _uiState.value.config.overlayPosition,
  ) {
    val next =
      _uiState.value.config.copy(
        overlayText = text,
        overlayColorArgb = colorArgb,
        overlayFontStyle = fontStyle,
        overlayPosition = position,
      )
    applyStructuralConfig(next)
  }

  fun resetAllVideoEdits() {
    val duration = _uiState.value.durationMs
    val resetConfig = VideoEditConfig(trimEndMs = duration)
    exoPlayer.setPlaybackSpeed(1f)
    exoPlayer.volume = 1f
    liveShaderParams = resetConfig.toShaderParams()
    _uiState.update { it.copy(config = resetConfig) }
    val uri = currentPreparedUri ?: return
    repreparePlayerWithEffects(
      uri = uri,
      config = resetConfig,
      seekMs = exoPlayer.currentPosition,
      autoPlay = exoPlayer.isPlaying,
    )
  }

  fun setShowExportSheet(show: Boolean) {
    _uiState.update { it.copy(showExportSheet = show) }
  }

  fun pauseIfPlayingForModeSwitch() {
    if (exoPlayer.isPlaying) {
      exoPlayer.pause()
    }
  }

  // Export & Share via Media3 Transformer
  fun exportVideo(shareAfterExport: Boolean) {
    val state = _uiState.value
    val uri = state.sourceUri ?: return
    if (state.exportStatus.isExporting) return

    val context = getApplication<Application>()
    val exportDir = File(context.cacheDir, "video_exports").apply { mkdirs() }
    val outFile = File(exportDir, "lumina_opuscar_${System.currentTimeMillis()}.mp4")
    pendingExportFile = outFile

    exoPlayer.pause()
    _uiState.update {
      it.copy(
        exportStatus = VideoExportStatus(isExporting = true, progressPercent = 0),
      )
    }

    val mediaItemBuilder = MediaItem.Builder().setUri(uri)
    val duration = state.durationMs
    val trimStart = state.config.trimStartMs
    val trimEnd = state.config.trimEndMs
    if (duration > 0L && (trimStart > 80L || (trimEnd in 1L until (duration - 80L)))) {
      mediaItemBuilder.setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder()
          .setStartPositionMs(trimStart)
          .setEndPositionMs(trimEnd.coerceAtLeast(trimStart + 200L))
          .build()
      )
    }

    val exportEffects =
      VideoEffectsBuilder.buildVideoEffects(
        context = context,
        config = state.config,
        liveShaderParamsProvider = null,
      )
    val editedBuilder =
      EditedMediaItem.Builder(mediaItemBuilder.build())
        .setRemoveAudio(state.config.muteAudio)
        .setEffects(Effects(emptyList(), exportEffects))

    if (abs(state.config.speed - 1f) > 0.01f) {
      val speedVal = state.config.speed
      editedBuilder.setSpeed(
        object : SpeedProvider {
          override fun getSpeed(timeUs: Long): Float = speedVal
          override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
        }
      )
    }

    val transformer =
      Transformer.Builder(context)
        .setVideoMimeType(MimeTypes.VIDEO_H264)
        .addListener(
          object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
              exportProgressJob?.cancel()
              activeTransformer = null
              handleTransformerCompleted(outFile, shareAfterExport)
            }

            override fun onError(
              composition: Composition,
              exportResult: ExportResult,
              exportException: ExportException,
            ) {
              exportProgressJob?.cancel()
              activeTransformer = null
              _uiState.update {
                it.copy(
                  exportStatus =
                    VideoExportStatus(
                      isExporting = false,
                      errorMessage = exportException.localizedMessage ?: "Gagal mengekspor video",
                    )
                )
              }
              showMessage("Gagal mengekspor video: ${exportException.errorCodeName}")
            }
          }
        )
        .build()

    activeTransformer = transformer
    transformer.start(editedMediaItemOrBuild(editedBuilder), outFile.absolutePath)
    startExportProgressPolling(transformer)
  }

  private fun editedMediaItemOrBuild(builder: EditedMediaItem.Builder): EditedMediaItem =
    builder.build()

  fun cancelVideoExport() {
    exportProgressJob?.cancel()
    activeTransformer?.cancel()
    activeTransformer = null
    _uiState.update { it.copy(exportStatus = VideoExportStatus()) }
  }

  private fun handleTransformerCompleted(outFile: File, shareAfterExport: Boolean) {
    val context = getApplication<Application>()
    viewModelScope.launch {
      if (shareAfterExport) {
        val shareUri = VideoAssetHelper.createVideoShareUri(context, outFile)
        _uiState.update {
          it.copy(
            showExportSheet = false,
            exportStatus = VideoExportStatus(isExporting = false, progressPercent = 100, outputFilePath = outFile.absolutePath),
          )
        }
        shareUri.onSuccess { uri ->
          _events.emit(VideoEditorEvent.LaunchShareVideo(uri))
        }.onFailure {
          showMessage("Gagal menyiapkan video untuk dibagikan")
        }
        return@launch
      }

      if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
        _uiState.update {
          it.copy(
            showExportSheet = false,
            pendingSafFile = outFile,
            exportStatus = VideoExportStatus(isExporting = false, progressPercent = 100),
          )
        }
        _events.emit(
          VideoEditorEvent.LaunchSafCreateVideo("LuminaOpuscar_${System.currentTimeMillis()}.mp4")
        )
        return@launch
      }

      val res = VideoAssetHelper.saveVideoToMediaStore(context, outFile)
      _uiState.update {
        it.copy(
          showExportSheet = false,
          exportStatus = VideoExportStatus(isExporting = false, progressPercent = 100, outputFilePath = outFile.absolutePath),
        )
      }
      if (res.isSuccess) {
        showMessage("Video Opuscar disimpan ke Galeri (Movies/LuminaStudio)")
      } else {
        showMessage("Gagal menyimpan video ke Galeri")
      }
    }
  }

  fun completeSafVideoExport(destUri: Uri?) {
    val file = _uiState.value.pendingSafFile
    _uiState.update { it.copy(pendingSafFile = null) }
    if (destUri == null || file == null) return
    viewModelScope.launch {
      val res = VideoAssetHelper.writeVideoToDocumentUri(getApplication(), destUri, file)
      if (res.isSuccess) {
        showMessage("Video Opuscar berhasil disimpan")
      } else {
        showMessage("Gagal menulis video ke lokasi tujuan")
      }
    }
  }

  private fun startExportProgressPolling(transformer: Transformer) {
    exportProgressJob?.cancel()
    val holder = ProgressHolder()
    exportProgressJob =
      viewModelScope.launch {
        while (isActive) {
          val state = transformer.getProgress(holder)
          if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
            _uiState.update {
              it.copy(
                exportStatus = it.exportStatus.copy(progressPercent = holder.progress.coerceIn(0, 99)),
              )
            }
          } else if (state == Transformer.PROGRESS_STATE_NOT_STARTED) {
            break
          }
          delay(150L)
        }
      }
  }

  private fun updateShaderConfigLive(nextConfig: VideoEditConfig) {
    liveShaderParams = nextConfig.toShaderParams()
    _uiState.update { it.copy(config = nextConfig) }
    if (!exoPlayer.isPlaying) {
      pausedRefreshJob?.cancel()
      pausedRefreshJob =
        viewModelScope.launch {
          delay(45L)
          exoPlayer.seekTo(exoPlayer.currentPosition)
        }
    }
  }

  private fun applyStructuralConfig(nextConfig: VideoEditConfig) {
    liveShaderParams = nextConfig.toShaderParams()
    _uiState.update { it.copy(config = nextConfig) }
    val uri = currentPreparedUri ?: return
    repreparePlayerWithEffects(
      uri = uri,
      config = nextConfig,
      seekMs = exoPlayer.currentPosition,
      autoPlay = exoPlayer.isPlaying,
    )
  }

  private fun repreparePlayerWithEffects(
    uri: Uri,
    config: VideoEditConfig,
    seekMs: Long,
    autoPlay: Boolean,
  ) {
    val effects =
      VideoEffectsBuilder.buildVideoEffects(
        context = getApplication(),
        config = config,
        liveShaderParamsProvider = { liveShaderParams },
      )
    exoPlayer.stop()
    exoPlayer.clearMediaItems()
    exoPlayer.setMediaItem(MediaItem.fromUri(uri))
    exoPlayer.setVideoEffects(effects)
    exoPlayer.setPlaybackSpeed(config.speed)
    exoPlayer.volume = if (config.muteAudio) 0f else 1f
    exoPlayer.prepare()
    if (seekMs > 0L) {
      exoPlayer.seekTo(seekMs)
    }
    exoPlayer.playWhenReady = autoPlay
  }

  private fun startPositionTicker() {
    positionTickerJob?.cancel()
    positionTickerJob =
      viewModelScope.launch {
        while (isActive && exoPlayer.isPlaying) {
          val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
          val state = _uiState.value
          val trimStart = state.config.trimStartMs
          val trimEnd = state.config.trimEndMs
          if (trimEnd > trimStart + 200L && pos >= trimEnd) {
            exoPlayer.seekTo(trimStart)
            _uiState.update { it.copy(playbackPositionMs = trimStart) }
          } else {
            _uiState.update { it.copy(playbackPositionMs = pos) }
          }
          delay(60L)
        }
      }
  }

  fun showMessage(message: String) {
    viewModelScope.launch {
      _events.emit(VideoEditorEvent.ShowMessage(message))
    }
  }

  fun applyExternalAiAction(action: StudioEditAction): String {
    if (action.resetAll &&
      action.opuscarStyle == null &&
      action.brightness == null &&
      action.contrast == null &&
      action.saturation == null &&
      action.videoSpeed == null &&
      action.videoAspect == null &&
      action.videoTrimStartSec == null &&
      action.videoTrimEndSec == null &&
      action.captionText.isNullOrBlank()
    ) {
      resetAllVideoEdits()
      return "Semua editan video direset ke asli."
    }

    val duration = _uiState.value.durationMs.coerceAtLeast(1000L)
    var nextConfig = if (action.resetAll) VideoEditConfig(trimEndMs = duration) else _uiState.value.config
    val appliedParts = mutableListOf<String>()
    var needsStructuralReprepare = action.resetAll

    if (action.opuscarStyle != null) {
      val resolvedIntensity =
        action.opuscarIntensity
          ?: if (action.opuscarStyle == OpuscarStyle.NONE) 0.85f else nextConfig.opuscar.intensity.coerceAtLeast(0.55f)
      nextConfig =
        nextConfig.copy(
          opuscar =
            nextConfig.opuscar.copy(
              style = action.opuscarStyle,
              intensity = resolvedIntensity.coerceIn(0f, 1f),
              detail = (action.opuscarDetail ?: nextConfig.opuscar.detail).coerceIn(0f, 1f),
            ),
        )
      appliedParts.add("Opuscar ${action.opuscarStyle.label}")
    } else if (action.opuscarIntensity != null || action.opuscarDetail != null) {
      nextConfig =
        nextConfig.copy(
          opuscar =
            nextConfig.opuscar.copy(
              intensity = (action.opuscarIntensity ?: nextConfig.opuscar.intensity).coerceIn(0f, 1f),
              detail = (action.opuscarDetail ?: nextConfig.opuscar.detail).coerceIn(0f, 1f),
            ),
        )
      appliedParts.add("Intensitas Opuscar")
    }

    if (action.brightness != null) {
      val normalized = (action.brightness / 100f).coerceIn(-0.45f, 0.45f)
      nextConfig = nextConfig.copy(brightness = normalized)
      appliedParts.add("Kecerahan ${(normalized * 100).toInt()}%")
    }
    if (action.contrast != null) {
      val normalized = (action.contrast / 100f).coerceIn(-0.45f, 0.65f)
      nextConfig = nextConfig.copy(contrast = normalized)
      appliedParts.add("Kontras ${(normalized * 100).toInt()}%")
    }
    if (action.saturation != null) {
      val normalized = (action.saturation / 60f).coerceIn(-1f, 1f)
      nextConfig = nextConfig.copy(saturation = normalized)
      appliedParts.add("Saturasi ${(normalized * 100).toInt()}%")
    }

    if (action.videoSpeed != null) {
      val speed = action.videoSpeed.coerceIn(0.5f, 2f)
      exoPlayer.setPlaybackSpeed(speed)
      nextConfig = nextConfig.copy(speed = speed)
      appliedParts.add("Speed ${"%.2f".format(speed)}x")
    }

    if (action.videoTrimStartSec != null || action.videoTrimEndSec != null) {
      val minSpan = 500L.coerceAtMost(duration)
      val rawStart = ((action.videoTrimStartSec ?: (nextConfig.trimStartMs / 1000f)) * 1000f).toLong()
      val rawEnd = ((action.videoTrimEndSec ?: (nextConfig.trimEndMs / 1000f)) * 1000f).toLong()
      val safeStart = rawStart.coerceIn(0L, (duration - minSpan).coerceAtLeast(0L))
      val safeEnd = rawEnd.coerceIn((safeStart + minSpan).coerceAtMost(duration), duration)
      nextConfig = nextConfig.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
      appliedParts.add("Trim ${"%.1f".format(safeStart / 1000f)}s-${"%.1f".format(safeEnd / 1000f)}s")
    }

    if (action.videoAspect != null && action.videoAspect != nextConfig.aspectPreset) {
      nextConfig = nextConfig.copy(aspectPreset = action.videoAspect)
      needsStructuralReprepare = true
      appliedParts.add("Rasio ${action.videoAspect.label}")
    }

    val caption = action.captionText?.trim()
    if (!caption.isNullOrEmpty()) {
      nextConfig =
        nextConfig.copy(
          overlayText = caption,
          overlayFontStyle = action.captionFont ?: nextConfig.overlayFontStyle,
        )
      needsStructuralReprepare = true
      appliedParts.add("Judul \"$caption\"")
    }

    if (needsStructuralReprepare) {
      applyStructuralConfig(nextConfig)
    } else {
      updateShaderConfigLive(nextConfig)
    }

    return if (appliedParts.isEmpty()) {
      "Tidak ada parameter video yang berubah."
    } else {
      "Diterapkan ke Video: ${appliedParts.joinToString(", ")}"
    }
  }

  override fun onCleared() {
    super.onCleared()
    positionTickerJob?.cancel()
    pausedRefreshJob?.cancel()
    exportProgressJob?.cancel()
    activeTransformer?.cancel()
    exoPlayer.removeListener(playerListener)
    exoPlayer.release()
    pendingExportFile?.delete()
  }
}
