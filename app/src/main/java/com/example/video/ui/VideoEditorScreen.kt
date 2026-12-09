package com.example.video.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.editor.ui.OpuscarPanel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberSoft
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.StudioTealSoft
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.video.model.StudioWorkspaceMode
import com.example.video.model.VideoEditorTool
import com.example.video.viewmodel.VideoEditorEvent
import com.example.video.viewmodel.VideoEditorUiState
import com.example.video.viewmodel.VideoEditorViewModel

@OptIn(UnstableApi::class)
@Composable
fun VideoEditorScreen(
  viewModel: VideoEditorViewModel,
  onSwitchMode: (StudioWorkspaceMode) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  val videoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri ->
        if (uri != null) {
          viewModel.loadVideoFromUri(uri)
        }
      },
    )

  val safCreateVideoLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("video/mp4"),
      onResult = { uri -> viewModel.completeSafVideoExport(uri) },
    )

  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        is VideoEditorEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
        is VideoEditorEvent.LaunchShareVideo -> {
          val intent =
            Intent(Intent.ACTION_SEND).apply {
              type = "video/mp4"
              putExtra(Intent.EXTRA_STREAM, event.uri)
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
          context.startActivity(Intent.createChooser(intent, "Bagikan Video Opuscar"))
        }
        is VideoEditorEvent.LaunchSafCreateVideo -> {
          safCreateVideoLauncher.launch(event.fileName)
        }
      }
    }
  }

  val openGalleryVideo = {
    videoPickerLauncher.launch(
      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
    )
  }

  Scaffold(
    containerColor = StudioObsidian,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.navigationBarsPadding(),
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      val isWide = maxWidth >= 720.dp

      if (isWide) {
        Row(
          modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        ) {
          Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            VideoTopBar(
              uiState = uiState,
              onSwitchMode = { mode ->
                if (mode != StudioWorkspaceMode.VIDEO) {
                  viewModel.pauseIfPlayingForModeSwitch()
                  onSwitchMode(mode)
                }
              },
              onPickVideo = openGalleryVideo,
              onResetAll = viewModel::resetAllVideoEdits,
              onOpenExport = { viewModel.setShowExportSheet(true) },
            )
            VideoViewportStage(
              uiState = uiState,
              viewModel = viewModel,
              onPickVideo = openGalleryVideo,
              modifier = Modifier.weight(1f),
            )
            VideoTransportBar(
              uiState = uiState,
              onTogglePlayPause = viewModel::togglePlayPause,
              onSeekTo = viewModel::seekTo,
              onSkipBack = { viewModel.skipBy(-2000L) },
              onSkipForward = { viewModel.skipBy(2000L) },
              onToggleLoop = viewModel::toggleLooping,
              onToggleMute = viewModel::toggleMuteAudio,
            )
          }

          Column(
            modifier =
              Modifier
                .width(340.dp)
                .fillMaxHeight()
                .background(StudioSurface)
                .border(1.dp, StudioOutline),
            verticalArrangement = Arrangement.SpaceBetween,
          ) {
            VideoActiveToolPanel(
              uiState = uiState,
              viewModel = viewModel,
              modifier = Modifier.weight(1f),
            )
            HorizontalDivider(color = StudioOutline)
            VideoToolDock(
              activeTool = uiState.activeTool,
              onSelectTool = viewModel::selectTool,
            )
          }
        }
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          VideoTopBar(
            uiState = uiState,
            onSwitchMode = { mode ->
              if (mode != StudioWorkspaceMode.VIDEO) {
                viewModel.pauseIfPlayingForModeSwitch()
                onSwitchMode(mode)
              }
            },
            onPickVideo = openGalleryVideo,
            onResetAll = viewModel::resetAllVideoEdits,
            onOpenExport = { viewModel.setShowExportSheet(true) },
            modifier = Modifier.statusBarsPadding(),
          )

          VideoViewportStage(
            uiState = uiState,
            viewModel = viewModel,
            onPickVideo = openGalleryVideo,
            modifier = Modifier.weight(1f),
          )

          VideoTransportBar(
            uiState = uiState,
            onTogglePlayPause = viewModel::togglePlayPause,
            onSeekTo = viewModel::seekTo,
            onSkipBack = { viewModel.skipBy(-2000L) },
            onSkipForward = { viewModel.skipBy(2000L) },
            onToggleLoop = viewModel::toggleLooping,
            onToggleMute = viewModel::toggleMuteAudio,
          )

          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(StudioSurface)
                .navigationBarsPadding(),
          ) {
            HorizontalDivider(color = StudioOutline)
            VideoActiveToolPanel(
              uiState = uiState,
              viewModel = viewModel,
            )
            HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f))
            VideoToolDock(
              activeTool = uiState.activeTool,
              onSelectTool = viewModel::selectTool,
            )
          }
        }
      }
    }
  }

  if (uiState.showExportSheet) {
    VideoExportSheet(
      config = uiState.config,
      durationMs = uiState.durationMs,
      exportStatus = uiState.exportStatus,
      onDismiss = { viewModel.setShowExportSheet(false) },
      onSaveGallery = { viewModel.exportVideo(shareAfterExport = false) },
      onShare = { viewModel.exportVideo(shareAfterExport = true) },
      onCancelExport = viewModel::cancelVideoExport,
    )
  }
}

@Composable
fun StudioWorkspaceSwitcher(
  activeMode: StudioWorkspaceMode,
  onSelectMode: (StudioWorkspaceMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(StudioSurfaceElevated)
        .border(1.dp, StudioOutline, RoundedCornerShape(10.dp))
        .horizontalScroll(rememberScrollState())
        .padding(2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    StudioWorkspaceMode.entries.forEach { mode ->
      val selected = mode == activeMode
      val icon =
        when (mode) {
          StudioWorkspaceMode.PHOTO -> Icons.Rounded.PhotoCamera
          StudioWorkspaceMode.VIDEO -> Icons.Rounded.Videocam
          StudioWorkspaceMode.GEMINI_CLI -> Icons.Rounded.Terminal
          StudioWorkspaceMode.ASTRA -> Icons.Rounded.Psychology
        }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) StudioAmberSoft else Color.Transparent)
            .clickable { onSelectMode(mode) }
            .minimumInteractiveComponentSize()
            .testTag("mode_switch_${mode.name.lowercase()}")
            .padding(horizontal = 7.dp, vertical = 6.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = mode.label,
          tint = if (selected) StudioAmber else StudioTextSecondary,
          modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
          text = mode.label,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          color = if (selected) StudioAmber else StudioTextSecondary,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun VideoTopBar(
  uiState: VideoEditorUiState,
  onSwitchMode: (StudioWorkspaceMode) -> Unit,
  onPickVideo: () -> Unit,
  onResetAll: () -> Unit,
  onOpenExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val hasMods = uiState.config.hasModifications(uiState.durationMs)
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .background(StudioSurface)
        .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    StudioWorkspaceSwitcher(
      activeMode = StudioWorkspaceMode.VIDEO,
      onSelectMode = onSwitchMode,
      modifier = Modifier.weight(1f, fill = false),
    )

    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
      IconButton(
        onClick = onPickVideo,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("open_video_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.VideoLibrary,
          contentDescription = "Pilih video dari galeri",
          tint = StudioTeal,
        )
      }

      IconButton(
        onClick = onResetAll,
        enabled = hasMods,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_reset_all_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.RestartAlt,
          contentDescription = "Reset semua editan video",
          tint = if (hasMods) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
        )
      }

      Button(
        onClick = onOpenExport,
        enabled = uiState.sourceUri != null,
        colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.testTag("video_export_button"),
      ) {
        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Ekspor", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoViewportStage(
  uiState: VideoEditorUiState,
  viewModel: VideoEditorViewModel,
  onPickVideo: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val rawAspect =
    uiState.config.aspectPreset.ratio
      ?: run {
        val rot = uiState.config.rotationDegrees % 180
        val w = if (rot == 0) uiState.videoWidth else uiState.videoHeight
        val h = if (rot == 0) uiState.videoHeight else uiState.videoWidth
        (w.toFloat() / h.coerceAtLeast(1)).coerceIn(0.45f, 2.4f)
      }

  Box(
    modifier = modifier.fillMaxWidth().background(StudioObsidian).padding(12.dp),
    contentAlignment = Alignment.Center,
  ) {
    when {
      uiState.isLoadingVideo -> {
        CircularProgressIndicator(color = StudioAmber, modifier = Modifier.testTag("video_loading"))
      }
      uiState.sourceUri == null -> {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Belum ada video dimuat",
            style = MaterialTheme.typography.titleSmall,
            color = StudioTextPrimary,
          )
          Button(
            onClick = onPickVideo,
            colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
          ) {
            Text("Pilih Video dari Galeri")
          }
        }
      }
      else -> {
        Box(
          modifier =
            Modifier
              .aspectRatio(rawAspect)
              .clip(RoundedCornerShape(12.dp))
              .border(1.dp, StudioOutline, RoundedCornerShape(12.dp))
              .clickable(onClick = viewModel::togglePlayPause)
              .testTag("video_player_surface"),
          contentAlignment = Alignment.Center,
        ) {
          PlayerSurface(
            player = viewModel.exoPlayer,
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
            modifier = Modifier.fillMaxSize(),
          )

          if (!uiState.isPlaying) {
            Box(
              modifier =
                Modifier
                  .size(56.dp)
                  .clip(CircleShape)
                  .background(StudioObsidian.copy(alpha = 0.72f))
                  .border(1.5.dp, StudioAmber, CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Putar video",
                tint = StudioAmber,
                modifier = Modifier.size(32.dp),
              )
            }
          }

          val activeStyle = uiState.config.activeStyleLabel
          if (activeStyle != null) {
            Text(
              text = "Opuscar • $activeStyle",
              style = MaterialTheme.typography.labelSmall,
              color = StudioTeal,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier =
                Modifier
                  .align(Alignment.TopStart)
                  .padding(8.dp)
                  .background(StudioObsidian.copy(alpha = 0.78f), RoundedCornerShape(6.dp))
                  .border(1.dp, StudioTeal.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                  .padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun VideoTransportBar(
  uiState: VideoEditorUiState,
  onTogglePlayPause: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onSkipBack: () -> Unit,
  onSkipForward: () -> Unit,
  onToggleLoop: () -> Unit,
  onToggleMute: () -> Unit,
) {
  val duration = uiState.durationMs.coerceAtLeast(1L)
  val pos = uiState.playbackPositionMs.coerceIn(0L, duration)

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(StudioSurface.copy(alpha = 0.92f))
        .padding(horizontal = 14.dp, vertical = 4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = formatMsClock(pos),
        fontFamily = JetBrainsMonoFamily,
        style = MaterialTheme.typography.labelSmall,
        color = StudioAmber,
      )
      Slider(
        value = pos.toFloat(),
        onValueChange = { onSeekTo(it.toLong()) },
        valueRange = 0f..duration.toFloat(),
        colors =
          SliderDefaults.colors(
            thumbColor = StudioAmber,
            activeTrackColor = StudioAmber,
            inactiveTrackColor = StudioOutline,
          ),
        modifier = Modifier.weight(1f).height(28.dp).testTag("video_seek_slider"),
      )
      Text(
        text = formatMsClock(uiState.durationMs),
        fontFamily = JetBrainsMonoFamily,
        style = MaterialTheme.typography.labelSmall,
        color = StudioTextSecondary,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
      IconButton(
        onClick = onToggleMute,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_transport_mute"),
      ) {
        Icon(
          imageVector =
            if (uiState.config.muteAudio) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
          contentDescription = if (uiState.config.muteAudio) "Bunyikan audio" else "Bisukan audio",
          tint = if (uiState.config.muteAudio) StudioAmber else StudioTextSecondary,
        )
      }

      IconButton(
        onClick = onSkipBack,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_skip_back"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Replay5,
          contentDescription = "Mundur 2 detik",
          tint = StudioTextPrimary,
        )
      }

      IconButton(
        onClick = onTogglePlayPause,
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(StudioAmberSoft)
            .testTag("video_play_pause_button"),
      ) {
        Icon(
          imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          contentDescription = if (uiState.isPlaying) "Jeda video" else "Putar video",
          tint = StudioAmber,
        )
      }

      IconButton(
        onClick = onSkipForward,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_skip_forward"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Forward5,
          contentDescription = "Maju 2 detik",
          tint = StudioTextPrimary,
        )
      }

      IconButton(
        onClick = onToggleLoop,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_loop_toggle"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Repeat,
          contentDescription = "Ulangi video otomatis",
          tint = if (uiState.isLooping) StudioTeal else StudioTextSecondary,
        )
      }
    }
  }
}

@Composable
private fun VideoActiveToolPanel(
  uiState: VideoEditorUiState,
  viewModel: VideoEditorViewModel,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxWidth()) {
    when (uiState.activeTool) {
      VideoEditorTool.OPUSCAR ->
        OpuscarPanel(
          opuscar = uiState.config.opuscar,
          activeCategory = uiState.activeOpuscarCategory,
          thumbnails = uiState.opuscarThumbnails,
          onSelectCategory = viewModel::selectOpuscarCategory,
          onSelectStyle = viewModel::selectOpuscarStyle,
          onIntensityChange = viewModel::updateOpuscarIntensity,
          onDetailChange = viewModel::updateOpuscarDetail,
          onCommitSlider = {},
          onReset = viewModel::resetOpuscar,
        )
      VideoEditorTool.TRIM ->
        VideoTrimPanel(
          durationMs = uiState.durationMs,
          trimStartMs = uiState.config.trimStartMs,
          trimEndMs = uiState.config.trimEndMs,
          thumbnails = uiState.timelineThumbnails,
          onTrimChange = viewModel::updateTrimRange,
          onResetTrim = { viewModel.updateTrimRange(0L, uiState.durationMs) },
        )
      VideoEditorTool.COLOR ->
        VideoColorSpeedPanel(
          config = uiState.config,
          onBrightnessChange = viewModel::updateBrightness,
          onContrastChange = viewModel::updateContrast,
          onSaturationChange = viewModel::updateSaturation,
          onSpeedSelect = viewModel::setSpeed,
          onToggleMute = viewModel::toggleMuteAudio,
          onResetColor = viewModel::resetColorGrading,
        )
      VideoEditorTool.TRANSFORM ->
        VideoTransformPanel(
          rotationDegrees = uiState.config.rotationDegrees,
          activeAspect = uiState.config.aspectPreset,
          onRotateClockwise = viewModel::rotate90Clockwise,
          onSelectAspect = viewModel::selectAspectPreset,
        )
      VideoEditorTool.TEXT ->
        VideoTextOverlayPanel(
          text = uiState.config.overlayText,
          colorArgb = uiState.config.overlayColorArgb,
          fontStyle = uiState.config.overlayFontStyle,
          position = uiState.config.overlayPosition,
          onTextChange = viewModel::updateOverlayText,
        )
    }
  }
}

@Composable
private fun VideoToolDock(
  activeTool: VideoEditorTool,
  onSelectTool: (VideoEditorTool) -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    VideoEditorTool.entries.forEach { tool ->
      val selected = tool == activeTool
      val icon: ImageVector =
        when (tool) {
          VideoEditorTool.OPUSCAR -> Icons.Rounded.MovieFilter
          VideoEditorTool.TRIM -> Icons.Rounded.ContentCut
          VideoEditorTool.COLOR -> Icons.Rounded.Tune
          VideoEditorTool.TRANSFORM -> Icons.Rounded.AspectRatio
          VideoEditorTool.TEXT -> Icons.Rounded.Title
        }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) StudioTealSoft else Color.Transparent)
            .clickable { onSelectTool(tool) }
            .testTag("video_tool_${tool.name.lowercase()}")
            .padding(horizontal = 14.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = tool.label,
          tint = if (selected) StudioTeal else StudioTextSecondary,
          modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
          text = tool.label,
          style = MaterialTheme.typography.labelMedium,
          color = if (selected) StudioTeal else StudioTextSecondary,
        )
      }
    }
  }
}
