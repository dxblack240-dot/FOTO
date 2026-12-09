package com.example.editor.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterFrames
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoFilter
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.cloud.CloudPresetViewModel
import com.example.cloud.CloudStudioRepository
import com.example.editor.model.BackgroundMode
import com.example.editor.model.EditorTool
import com.example.editor.viewmodel.EditorEvent
import com.example.editor.viewmodel.PhotoEditorUiState
import com.example.editor.viewmodel.PhotoEditorViewModel
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberSoft
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.video.model.StudioWorkspaceMode
import com.example.video.ui.StudioWorkspaceSwitcher
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun PhotoEditorScreen(
  currentUserId: String,
  userDisplayName: String,
  userEmail: String?,
  onSignOut: () -> Unit,
  onSwitchMode: (StudioWorkspaceMode) -> Unit = {},
  viewModel: PhotoEditorViewModel = viewModel(key = currentUserId),
) {
  val cloudViewModel: CloudPresetViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app =
              checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
              }
            val databaseId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            CloudPresetViewModel(
              repository = CloudStudioRepository(db),
              currentUserId = currentUserId,
              initialDisplayName = userDisplayName,
              initialPhotoUrl = null,
            )
          }
        },
    )

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val cloudPresetsState by cloudViewModel.presetsState.collectAsStateWithLifecycle()
  val isSavingCloudPreset by cloudViewModel.isSaving.collectAsStateWithLifecycle()
  var showCloudPresetsSheet by remember { mutableStateOf(false) }

  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  // Zero-permission Android Photo Picker (main photo)
  val photoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri ->
        if (uri != null) {
          viewModel.loadPhotoFromUri(uri)
        }
      },
    )

  // Zero-permission Android Photo Picker (custom local sticker import)
  val stickerPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri ->
        if (uri != null) {
          viewModel.importCustomSticker(uri)
        }
      },
    )

  // Storage Access Framework fallback for saving on API 24-28 with zero storage permission
  val safCreateDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("image/*"),
      onResult = { uri -> viewModel.completeSafExport(uri) },
    )

  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        is EditorEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
        is EditorEvent.LaunchShareSheet -> {
          val shareIntent =
            Intent(Intent.ACTION_SEND).apply {
              type = event.mimeType
              putExtra(Intent.EXTRA_STREAM, event.uri)
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
          context.startActivity(Intent.createChooser(shareIntent, "Bagikan Foto"))
        }
        is EditorEvent.LaunchSafCreateDocument -> {
          safCreateDocumentLauncher.launch(event.fileName)
        }
      }
    }
  }

  val launchCustomStickerPicker = {
    stickerPickerLauncher.launch(
      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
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
      val isWideLayout = maxWidth >= 720.dp

      if (isWideLayout) {
        // Adaptive Tablet / Landscape Studio Workstation
        Row(
          modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        ) {
          Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            StudioTopBar(
              uiState = uiState,
              onSwitchMode = onSwitchMode,
              onOpenSourceSheet = { viewModel.setShowSampleSheet(true) },
              onOpenCloudSheet = { showCloudPresetsSheet = true },
              onUndo = viewModel::undo,
              onRedo = viewModel::redo,
              onResetAll = viewModel::resetAllEdits,
              onCompareChange = viewModel::setComparingOriginal,
              onOpenExport = { viewModel.setShowExportSheet(true) },
            )
            EditorCanvas(
              bitmap = uiState.displayBitmap,
              snapshot = uiState.snapshot,
              customStickerBitmaps = uiState.customStickerBitmaps,
              activeTool = uiState.activeTool,
              draftCropRect = uiState.draftCropRect,
              activeAspectPreset = uiState.activeAspectPreset,
              activeStroke = uiState.activeStroke,
              selectedTextId = uiState.selectedTextId,
              selectedStickerId = uiState.selectedStickerId,
              isComparingOriginal = uiState.isComparingOriginal,
              isLoading = uiState.isLoadingImage,
              showTransparencyGrid = uiState.showTransparencyGrid,
              isSegmenting = uiState.isSegmentingBackground,
              onStartStroke = viewModel::startStroke,
              onAppendStroke = viewModel::appendStrokePoint,
              onEndStroke = viewModel::endStroke,
              onDraftCropChange = viewModel::updateDraftCrop,
              onSelectText = viewModel::selectText,
              onSelectSticker = viewModel::selectSticker,
              onMoveText = viewModel::moveTextOverlay,
              onMoveSticker = viewModel::moveStickerOverlay,
              onCommitOverlay = viewModel::commitCurrentOverlayState,
              onEditText = viewModel::openEditTextDialog,
              modifier = Modifier.weight(1f),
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
            ActiveToolPanel(
              uiState = uiState,
              viewModel = viewModel,
              onLaunchStickerPicker = launchCustomStickerPicker,
              modifier = Modifier.weight(1f),
            )
            HorizontalDivider(color = StudioOutline)
            StudioToolDock(
              activeTool = uiState.activeTool,
              onSelectTool = viewModel::selectTool,
            )
          }
        }
      } else {
        // Compact Mobile Portrait Studio
        Column(modifier = Modifier.fillMaxSize()) {
          StudioTopBar(
            uiState = uiState,
            onSwitchMode = onSwitchMode,
            onOpenSourceSheet = { viewModel.setShowSampleSheet(true) },
            onOpenCloudSheet = { showCloudPresetsSheet = true },
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onResetAll = viewModel::resetAllEdits,
            onCompareChange = viewModel::setComparingOriginal,
            onOpenExport = { viewModel.setShowExportSheet(true) },
            modifier = Modifier.statusBarsPadding(),
          )

          EditorCanvas(
            bitmap = uiState.displayBitmap,
            snapshot = uiState.snapshot,
            customStickerBitmaps = uiState.customStickerBitmaps,
            activeTool = uiState.activeTool,
            draftCropRect = uiState.draftCropRect,
            activeAspectPreset = uiState.activeAspectPreset,
            activeStroke = uiState.activeStroke,
            selectedTextId = uiState.selectedTextId,
            selectedStickerId = uiState.selectedStickerId,
            isComparingOriginal = uiState.isComparingOriginal,
            isLoading = uiState.isLoadingImage,
            showTransparencyGrid = uiState.showTransparencyGrid,
            isSegmenting = uiState.isSegmentingBackground,
            onStartStroke = viewModel::startStroke,
            onAppendStroke = viewModel::appendStrokePoint,
            onEndStroke = viewModel::endStroke,
            onDraftCropChange = viewModel::updateDraftCrop,
            onSelectText = viewModel::selectText,
            onSelectSticker = viewModel::selectSticker,
            onMoveText = viewModel::moveTextOverlay,
            onMoveSticker = viewModel::moveStickerOverlay,
            onCommitOverlay = viewModel::commitCurrentOverlayState,
            onEditText = viewModel::openEditTextDialog,
            modifier = Modifier.weight(1f),
          )

          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(StudioSurface)
                .navigationBarsPadding(),
          ) {
            HorizontalDivider(color = StudioOutline)
            ActiveToolPanel(
              uiState = uiState,
              viewModel = viewModel,
              onLaunchStickerPicker = launchCustomStickerPicker,
            )
            HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f))
            StudioToolDock(
              activeTool = uiState.activeTool,
              onSelectTool = viewModel::selectTool,
            )
          }
        }
      }
    }
  }

  if (uiState.showSampleSheet) {
    SamplePickerSheet(
      activeSampleId = uiState.activeSampleId,
      onDismiss = { viewModel.setShowSampleSheet(false) },
      onPickFromGallery = {
        viewModel.setShowSampleSheet(false)
        photoPickerLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
      },
      onSelectSample = viewModel::loadSamplePhoto,
    )
  }

  if (uiState.showExportSheet) {
    ExportSheet(
      widthPx = uiState.imageWidthPx,
      heightPx = uiState.imageHeightPx,
      hasTransparency =
        uiState.snapshot.backgroundCutout.isActive &&
          uiState.snapshot.backgroundCutout.mode == BackgroundMode.TRANSPARENT,
      isExporting = uiState.isExporting,
      onDismiss = { viewModel.setShowExportSheet(false) },
      onSaveGallery = viewModel::exportToGallery,
      onShare = viewModel::shareEditedPhoto,
    )
  }

  if (uiState.showTextDialog) {
    TextOverlayDialog(
      initialOverlay = uiState.editingTextOverlay,
      onDismiss = viewModel::dismissTextDialog,
      onConfirm = viewModel::saveTextOverlay,
    )
  }

  if (showCloudPresetsSheet) {
    CloudPresetsSheet(
      userDisplayName = userDisplayName,
      userEmail = userEmail,
      presetsState = cloudPresetsState,
      isSaving = isSavingCloudPreset,
      onDismiss = { showCloudPresetsSheet = false },
      onSavePreset = { title ->
        cloudViewModel.savePreset(title, uiState.snapshot) { result ->
          result.onSuccess {
            viewModel.showMessage("Preset \"$title\" disimpan ke cloud")
          }.onFailure { err ->
            viewModel.showMessage(err.localizedMessage ?: "Gagal menyimpan preset")
          }
        }
      },
      onApplyPreset = { preset ->
        viewModel.applyCloudPreset(preset)
        showCloudPresetsSheet = false
      },
      onRenamePreset = { preset, newTitle ->
        cloudViewModel.renamePreset(preset.id, newTitle) { result ->
          result.onFailure { err ->
            viewModel.showMessage(err.localizedMessage ?: "Gagal mengganti nama preset")
          }
        }
      },
      onDeletePreset = { preset ->
        cloudViewModel.deletePreset(preset.id) { result ->
          result.onSuccess {
            viewModel.showMessage("Preset \"${preset.title}\" dihapus")
          }.onFailure { err ->
            viewModel.showMessage(err.localizedMessage ?: "Gagal menghapus preset")
          }
        }
      },
      onSignOut = {
        showCloudPresetsSheet = false
        onSignOut()
      },
    )
  }
}

@Composable
private fun StudioTopBar(
  uiState: PhotoEditorUiState,
  onSwitchMode: (StudioWorkspaceMode) -> Unit,
  onOpenSourceSheet: () -> Unit,
  onOpenCloudSheet: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onResetAll: () -> Unit,
  onCompareChange: (Boolean) -> Unit,
  onOpenExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .background(StudioSurface)
        .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f, fill = false),
    ) {
      StudioWorkspaceSwitcher(
        activeMode = StudioWorkspaceMode.PHOTO,
        onSelectMode = { mode ->
          if (mode != StudioWorkspaceMode.PHOTO) onSwitchMode(mode)
        },
        modifier = Modifier.weight(1f, fill = false),
      )
      Spacer(Modifier.width(6.dp))
      IconButton(
        onClick = onOpenSourceSheet,
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioOutline, RoundedCornerShape(10.dp))
            .testTag("open_photo_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.PhotoLibrary,
          contentDescription = "Buka galeri atau foto contoh: ${uiState.sourceLabel}",
          tint = StudioAmber,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
      IconButton(
        onClick = onUndo,
        enabled = uiState.canUndo,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("undo_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Undo,
          contentDescription = "Urungkan",
          tint = if (uiState.canUndo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
        )
      }

      IconButton(
        onClick = onRedo,
        enabled = uiState.canRedo,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("redo_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Redo,
          contentDescription = "Ulangi",
          tint = if (uiState.canRedo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
        )
      }

      IconButton(
        onClick = onResetAll,
        enabled = !uiState.snapshot.isOriginal,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_all_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.RestartAlt,
          contentDescription = "Reset semua editan",
          tint = if (!uiState.snapshot.isOriginal) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
        )
      }

      IconButton(
        onClick = onOpenCloudSheet,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("cloud_presets_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.CloudSync,
          contentDescription = "Preset Cloud & Akun Google",
          tint = StudioTeal,
        )
      }

      // Hold-to-compare original button
      Box(
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (uiState.isComparingOriginal) StudioAmberSoft else StudioSurfaceElevated)
            .pointerInput(Unit) {
              detectTapGestures(
                onPress = {
                  onCompareChange(true)
                  tryAwaitRelease()
                  onCompareChange(false)
                }
              )
            }
            .testTag("compare_button")
            .padding(10.dp),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Compare,
          contentDescription = "Tahan untuk membandingkan foto asli",
          tint = if (uiState.isComparingOriginal) StudioAmber else StudioTextPrimary,
          modifier = Modifier.size(20.dp),
        )
      }

      Spacer(Modifier.width(6.dp))

      Button(
        onClick = onOpenExport,
        enabled = uiState.originalBitmap != null,
        colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = Modifier.testTag("export_button"),
      ) {
        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Ekspor", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
private fun ActiveToolPanel(
  uiState: PhotoEditorUiState,
  viewModel: PhotoEditorViewModel,
  onLaunchStickerPicker: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxWidth()) {
    when (uiState.activeTool) {
      EditorTool.FILTERS ->
        FilterStripPanel(
          activeFilter = uiState.snapshot.filter,
          activeCategory = uiState.activeFilterCategory,
          filterIntensity = uiState.snapshot.filterIntensity,
          thumbnails = uiState.filterThumbnails,
          onSelectCategory = viewModel::selectFilterCategory,
          onSelectFilter = viewModel::selectFilter,
          onIntensityChange = viewModel::previewFilterIntensity,
          onCommitIntensity = viewModel::commitSliderChange,
        )
      EditorTool.OPUSCAR ->
        OpuscarPanel(
          opuscar = uiState.snapshot.opuscar,
          activeCategory = uiState.activeOpuscarCategory,
          thumbnails = uiState.opuscarThumbnails,
          onSelectCategory = viewModel::selectOpuscarCategory,
          onSelectStyle = viewModel::selectOpuscarStyle,
          onIntensityChange = viewModel::previewOpuscarIntensity,
          onDetailChange = viewModel::previewOpuscarDetail,
          onCommitSlider = viewModel::commitSliderChange,
          onReset = viewModel::resetOpuscar,
        )
      EditorTool.AI_STUDIO ->
        AiStudioPanel(
          promptInput = uiState.aiPromptInput,
          aiState = uiState.aiAdvisorState,
          onPromptChange = viewModel::updateAiPrompt,
          onAnalyze = viewModel::analyzePhotoWithGemini,
          onApplyRecipe = viewModel::applyAiRecipe,
          onApplyCaption = viewModel::applyAiCaptionOverlay,
        )
      EditorTool.ADJUST ->
        AdjustmentsPanel(
          adjustments = uiState.snapshot.adjustments,
          activeParam = uiState.activeAdjustment,
          onSelectParam = viewModel::selectAdjustmentParam,
          onValueChange = viewModel::previewAdjustment,
          onValueCommit = viewModel::commitAdjustment,
          onResetActive = viewModel::resetActiveAdjustment,
          onAutoEnhance = viewModel::autoEnhance,
        )
      EditorTool.HSL ->
        HslPanel(
          hsl = uiState.snapshot.hsl,
          activeBand = uiState.activeHslBand,
          onSelectBand = viewModel::selectHslBand,
          onHueChange = viewModel::previewHslHue,
          onSatChange = viewModel::previewHslSaturation,
          onLumChange = viewModel::previewHslLuminance,
          onCommit = viewModel::commitSliderChange,
          onReset = viewModel::resetHsl,
        )
      EditorTool.EFFECTS ->
        PolishEffectsPanel(
          effects = uiState.snapshot.polishEffects,
          activeTab = uiState.activeEffectTab,
          onSelectTab = viewModel::selectEffectTab,
          onSelectSplash = viewModel::setSplashTarget,
          onSplashToleranceChange = viewModel::previewSplashTolerance,
          onSelectMirror = viewModel::setMirrorMode,
          onMosaicIntensityChange = viewModel::previewMosaicIntensity,
          onSelectArtEffect = viewModel::setPolishArtEffect,
          onArtIntensityChange = viewModel::previewArtIntensity,
          onArtAccentColor = viewModel::setArtAccentColor,
          onCommitSlider = viewModel::commitSliderChange,
          onReset = viewModel::resetPolishEffects,
        )
      EditorTool.CROP ->
        CropTransformPanel(
          activePreset = uiState.activeAspectPreset,
          onSelectPreset = viewModel::selectAspectPreset,
          onRotateLeft = viewModel::rotateLeft,
          onRotateRight = viewModel::rotateRight,
          onFlipH = viewModel::toggleFlipHorizontal,
          onFlipV = viewModel::toggleFlipVertical,
          onApplyCrop = viewModel::applyCrop,
          onResetTransform = viewModel::resetCropAndTransform,
        )
      EditorTool.CUTOUT ->
        BackgroundCutoutPanel(
          cutout = uiState.snapshot.backgroundCutout,
          isSegmenting = uiState.isSegmentingBackground,
          hasMask = uiState.hasSegmentationMask,
          methodLabel = uiState.segmentationMethodLabel,
          onAutoRemove = { viewModel.detectAndApplyBackgroundRemoval(BackgroundMode.TRANSPARENT) },
          onSelectMode = viewModel::setBackgroundMode,
          onSensitivityChange = viewModel::previewCutoutSensitivity,
          onFeatherChange = viewModel::previewCutoutFeather,
          onBlurRadiusChange = viewModel::previewBackgroundBlurRadius,
          onCommitSlider = viewModel::commitSliderChange,
          onToggleInvert = viewModel::toggleInvertMask,
        )
      EditorTool.MOTION ->
        MotionBlurPanel(
          motionBlur = uiState.snapshot.motionBlur,
          onSelectMode = viewModel::setMotionBlurMode,
          onIntensityChange = viewModel::previewMotionIntensity,
          onAngleChange = viewModel::previewMotionAngle,
          onAnglePreset = viewModel::setMotionAnglePreset,
          onCommitSlider = viewModel::commitSliderChange,
          onToggleBackgroundOnly = viewModel::toggleMotionBackgroundOnly,
          onReset = viewModel::resetMotionBlur,
        )
      EditorTool.FRAME ->
        FramePanel(
          frame = uiState.snapshot.frame,
          onSelectStyle = viewModel::selectFrameStyle,
          onThicknessChange = viewModel::previewFrameThickness,
          onCommitThickness = viewModel::commitSliderChange,
        )
      EditorTool.DRAW ->
        DrawPanel(
          selectedColorArgb = uiState.brushColorArgb,
          brushSizeFraction = uiState.brushSizeFraction,
          isEraser = uiState.isEraserActive,
          hasStrokes = uiState.snapshot.strokes.isNotEmpty(),
          onSelectColor = viewModel::setBrushColor,
          onBrushSizeChange = viewModel::setBrushSize,
          onToggleEraser = viewModel::toggleEraser,
          onClearStrokes = viewModel::clearAllStrokes,
        )
      EditorTool.STICKER -> {
        val selectedSticker =
          uiState.snapshot.stickerOverlays.firstOrNull { it.id == uiState.selectedStickerId }
        StickerPanel(
          activeCategory = uiState.activeStickerCategory,
          customStickers = uiState.customStickers,
          customStickerBitmaps = uiState.customStickerBitmaps,
          isImportingSticker = uiState.isImportingSticker,
          autoCutoutOnImport = uiState.autoCutoutOnStickerImport,
          selectedSticker = selectedSticker,
          onSelectCategory = viewModel::selectStickerCategory,
          onToggleAutoCutout = viewModel::setAutoCutoutOnStickerImport,
          onImportCustomSticker = onLaunchStickerPicker,
          onAddCustomSticker = viewModel::addCustomStickerOverlay,
          onDeleteCustomSticker = viewModel::deleteCustomSticker,
          onAddSymbolSticker = viewModel::addSticker,
          onScaleSelected = viewModel::scaleSelectedOverlay,
          onRotateSelected = viewModel::previewSelectedStickerRotation,
          onOpacitySelected = viewModel::previewSelectedStickerOpacity,
          onFlipSelected = viewModel::flipSelectedStickerHorizontal,
          onCommitTransform = viewModel::commitCurrentOverlayState,
          onDeleteSelected = viewModel::deleteSelectedOverlay,
        )
      }
      EditorTool.TEXT -> {
        val selectedText =
          uiState.snapshot.textOverlays.firstOrNull { it.id == uiState.selectedTextId }
        val selectedSticker =
          uiState.snapshot.stickerOverlays.firstOrNull { it.id == uiState.selectedStickerId }
        TextStickerPanel(
          selectedText = selectedText,
          selectedStickerScale = selectedSticker?.scale,
          onAddText = viewModel::openNewTextDialog,
          onEditSelectedText = viewModel::openEditTextDialog,
          onSelectFont = viewModel::updateSelectedTextFont,
          onSelectBoxStyle = viewModel::updateSelectedTextBoxStyle,
          onScaleSelected = viewModel::scaleSelectedOverlay,
          onCommitScale = viewModel::commitCurrentOverlayState,
          onDeleteSelected = viewModel::deleteSelectedOverlay,
        )
      }
    }
  }
}

@Composable
private fun StudioToolDock(
  activeTool: EditorTool,
  onSelectTool: (EditorTool) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    EditorTool.entries.forEach { tool ->
      val isSelected = tool == activeTool
      val icon: ImageVector =
        when (tool) {
          EditorTool.FILTERS -> Icons.Rounded.PhotoFilter
          EditorTool.OPUSCAR -> Icons.Rounded.MovieFilter
          EditorTool.AI_STUDIO -> Icons.Rounded.AutoAwesome
          EditorTool.ADJUST -> Icons.Rounded.Tune
          EditorTool.HSL -> Icons.Rounded.Palette
          EditorTool.EFFECTS -> Icons.Rounded.Flare
          EditorTool.CROP -> Icons.Rounded.Crop
          EditorTool.CUTOUT -> Icons.Rounded.AutoFixHigh
          EditorTool.MOTION -> Icons.Rounded.BlurOn
          EditorTool.FRAME -> Icons.Rounded.FilterFrames
          EditorTool.DRAW -> Icons.Rounded.Brush
          EditorTool.STICKER -> Icons.Rounded.EmojiEmotions
          EditorTool.TEXT -> Icons.Rounded.TextFields
        }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) StudioAmberSoft else Color.Transparent)
            .clickable { onSelectTool(tool) }
            .testTag("tool_tab_${tool.name.lowercase()}")
            .padding(horizontal = 12.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = tool.label,
          tint = if (isSelected) StudioAmber else StudioTextSecondary,
          modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
          text = tool.label,
          style = MaterialTheme.typography.labelMedium,
          color = if (isSelected) StudioAmber else StudioTextSecondary,
        )
      }
    }
  }
}
