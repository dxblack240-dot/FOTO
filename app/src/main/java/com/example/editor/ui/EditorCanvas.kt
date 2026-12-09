package com.example.editor.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.editor.engine.ColorMatrixBuilder
import com.example.editor.model.AspectPreset
import com.example.editor.model.CropRect
import com.example.editor.model.DrawStroke
import com.example.editor.model.EditorSnapshot
import com.example.editor.model.EditorTool
import com.example.editor.model.NormalizedPoint
import com.example.editor.model.PhotoFrameStyle
import com.example.editor.model.TextBoxStyle
import com.example.editor.model.TextOverlay
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTeal
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropHandle {
  TOP_LEFT,
  TOP_RIGHT,
  BOTTOM_LEFT,
  BOTTOM_RIGHT,
  MOVE,
}

@Composable
fun EditorCanvas(
  bitmap: Bitmap?,
  snapshot: EditorSnapshot,
  customStickerBitmaps: Map<String, Bitmap>,
  activeTool: EditorTool,
  draftCropRect: CropRect,
  activeAspectPreset: AspectPreset,
  activeStroke: DrawStroke?,
  selectedTextId: Long?,
  selectedStickerId: Long?,
  isComparingOriginal: Boolean,
  isLoading: Boolean,
  showTransparencyGrid: Boolean,
  isSegmenting: Boolean,
  onStartStroke: (NormalizedPoint) -> Unit,
  onAppendStroke: (NormalizedPoint) -> Unit,
  onEndStroke: () -> Unit,
  onDraftCropChange: (CropRect) -> Unit,
  onSelectText: (Long?) -> Unit,
  onSelectSticker: (Long?) -> Unit,
  onMoveText: (Long, Float, Float) -> Unit,
  onMoveSticker: (Long, Float, Float) -> Unit,
  onCommitOverlay: () -> Unit,
  onEditText: (TextOverlay) -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
  var pan by remember(bitmap) { mutableStateOf(Offset.Zero) }

  // Reset zoom when switching into Draw or Crop so coordinates stay 1:1 intuitive
  val effectiveZoom = if (activeTool == EditorTool.DRAW || activeTool == EditorTool.CROP) 1f else zoom
  val effectivePan =
    if (activeTool == EditorTool.DRAW || activeTool == EditorTool.CROP) Offset.Zero else pan

  val colorFilter =
    remember(
      snapshot.filter,
      snapshot.filterIntensity,
      snapshot.adjustments,
      isComparingOriginal,
    ) {
      if (isComparingOriginal) {
        null
      } else {
        ColorFilter.colorMatrix(
          ColorMatrixBuilder.buildComposeColorMatrix(
            filter = snapshot.filter,
            adjustments = snapshot.adjustments,
            filterIntensity = snapshot.filterIntensity,
          )
        )
      }
    }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .clipToBounds()
        .background(StudioObsidian)
        .pointerInput(activeTool) {
          if (activeTool != EditorTool.DRAW && activeTool != EditorTool.CROP) {
            detectTransformGestures { _, panDelta, zoomDelta, _ ->
              val nextZoom = (zoom * zoomDelta).coerceIn(1f, 4f)
              zoom = nextZoom
              pan =
                if (nextZoom <= 1.02f) {
                  Offset.Zero
                } else {
                  Offset(
                    x = (pan.x + panDelta.x).coerceIn(-600f, 600f),
                    y = (pan.y + panDelta.y).coerceIn(-600f, 600f),
                  )
                }
            }
          }
        }
        .pointerInput(activeTool) {
          if (activeTool != EditorTool.DRAW && activeTool != EditorTool.CROP) {
            detectTapGestures(
              onDoubleTap = {
                zoom = 1f
                pan = Offset.Zero
              },
              onTap = {
                onSelectText(null)
                onSelectSticker(null)
              },
            )
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    if (isLoading || bitmap == null) {
      CircularProgressIndicator(
        color = StudioAmber,
        modifier = Modifier.testTag("canvas_loading_indicator"),
      )
    } else {
      val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
      val maxWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
      val maxHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
      val imgAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
      val containerAspect = maxWidthPx / maxHeightPx

      val frameActive = !isComparingOriginal && snapshot.frame.isActive
      val minBitmapDim = min(bitmap.width, bitmap.height).toFloat().coerceAtLeast(1f)
      val borderOnBitmap =
        if (frameActive) {
          minBitmapDim * (0.025f + snapshot.frame.thickness * 0.065f)
        } else {
          0f
        }
      val bottomOnBitmap =
        if (frameActive && snapshot.frame.style == PhotoFrameStyle.POLAROID) {
          borderOnBitmap * 2.4f
        } else {
          borderOnBitmap
        }
      val totalAspect =
        (bitmap.width + 2f * borderOnBitmap) /
          (bitmap.height + borderOnBitmap + bottomOnBitmap).coerceAtLeast(1f)

      val (fittedOuterW, fittedOuterH) =
        if (totalAspect > containerAspect) {
          maxWidthPx to (maxWidthPx / totalAspect)
        } else {
          (maxHeightPx * totalAspect) to maxHeightPx
        }
      val scaleToCanvas = fittedOuterW / (bitmap.width + 2f * borderOnBitmap).coerceAtLeast(1f)
      val borderPx = borderOnBitmap * scaleToCanvas
      val bottomPx = bottomOnBitmap * scaleToCanvas
      val fittedW = (bitmap.width * scaleToCanvas).coerceAtLeast(1f)
      val fittedH = (bitmap.height * scaleToCanvas).coerceAtLeast(1f)

      val fittedOuterWidthDp = with(density) { fittedOuterW.toDp() }
      val fittedOuterHeightDp = with(density) { fittedOuterH.toDp() }
      val borderDp = with(density) { borderPx.toDp() }
      val bottomDp = with(density) { bottomPx.toDp() }

      val frameBgColor =
        when (snapshot.frame.style) {
          PhotoFrameStyle.MINIMAL_WHITE, PhotoFrameStyle.POLAROID -> Color(0xFFF8F7F4)
          PhotoFrameStyle.OBSIDIAN, PhotoFrameStyle.FILM_35MM, PhotoFrameStyle.GOLD_LINE ->
            Color(0xFF0E1015)
          PhotoFrameStyle.NONE -> Color.Transparent
        }

      Box(
        modifier =
          Modifier
            .size(fittedOuterWidthDp, fittedOuterHeightDp)
            .graphicsLayer {
              scaleX = effectiveZoom
              scaleY = effectiveZoom
              translationX = effectivePan.x
              translationY = effectivePan.y
            }
            .then(
              if (frameActive) {
                Modifier.background(frameBgColor).drawWithCache {
                  onDrawWithContent {
                    drawContent()
                    when (snapshot.frame.style) {
                      PhotoFrameStyle.GOLD_LINE -> {
                        val inset = borderPx * 0.45f
                        drawRect(
                          color = Color(0xFFF59E0B),
                          topLeft = Offset(inset, inset),
                          size = Size(size.width - inset * 2f, size.height - inset * 2f),
                          style = Stroke(width = (borderPx * 0.10f).coerceAtLeast(2f)),
                        )
                      }
                      PhotoFrameStyle.FILM_35MM -> {
                        val holeColor = Color(0xFF222630)
                        val holeW = borderPx * 0.52f
                        val holeH = borderPx * 0.34f
                        val step = (holeW * 1.75f).coerceAtLeast(4f)
                        val r = CornerRadius(holeH * 0.25f, holeH * 0.25f)
                        var x = borderPx * 0.7f
                        while (x < size.width - borderPx * 0.7f) {
                          drawRoundRect(
                            color = holeColor,
                            topLeft = Offset(x, borderPx * 0.28f),
                            size = Size(holeW, holeH),
                            cornerRadius = r,
                          )
                          drawRoundRect(
                            color = holeColor,
                            topLeft = Offset(x, size.height - borderPx * 0.28f - holeH),
                            size = Size(holeW, holeH),
                            cornerRadius = r,
                          )
                          x += step
                        }
                      }
                      else -> Unit
                    }
                  }
                }
              } else {
                Modifier
              }
            ),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .then(
                if (frameActive) {
                  Modifier.padding(start = borderDp, top = borderDp, end = borderDp, bottom = bottomDp)
                } else {
                  Modifier
                }
              )
              .then(
                if (showTransparencyGrid) {
                  Modifier.drawWithCache {
                    val cellPx = 12.dp.toPx()
                    val light = Color(0xFF2B3140)
                    val dark = Color(0xFF1A1E28)
                    onDrawBehind {
                      drawRect(dark)
                      val cols = (size.width / cellPx).toInt() + 1
                      val rows = (size.height / cellPx).toInt() + 1
                      for (r in 0 until rows) {
                        for (c in 0 until cols) {
                          if ((r + c) % 2 == 0) {
                            drawRect(
                              color = light,
                              topLeft = Offset(c * cellPx, r * cellPx),
                              size = Size(cellPx, cellPx),
                            )
                          }
                        }
                      }
                    }
                  }
                } else {
                  Modifier
                }
              ),
        ) {
          // 1. Base Image with live ColorMatrix filter
          Image(
            bitmap = imageBitmap,
            contentDescription = "Pratinjau foto yang sedang diedit",
            contentScale = ContentScale.FillBounds,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize(),
          )

          // 2. Vignette overlay
          if (!isComparingOriginal && snapshot.adjustments.vignette > 0f) {
            val strength = (snapshot.adjustments.vignette / 100f).coerceIn(0f, 1f)
            Canvas(modifier = Modifier.fillMaxSize()) {
              val radius = size.maxDimension * 0.72f
              drawRect(
                brush =
                  Brush.radialGradient(
                    0.0f to Color.Transparent,
                    0.48f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = (strength * 0.80f).coerceIn(0f, 0.85f)),
                    center = center,
                    radius = radius,
                  )
              )
            }
          }

          // 3. Freehand strokes layer (composited offscreen so eraser clears only strokes)
          if (!isComparingOriginal && (snapshot.strokes.isNotEmpty() || activeStroke != null)) {
            Canvas(
              modifier =
                Modifier
                  .fillMaxSize()
                  .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
              val minDim = min(size.width, size.height)
              for (stroke in snapshot.strokes) {
                drawNormalizedStroke(stroke, size, minDim)
              }
              if (activeStroke != null) {
                drawNormalizedStroke(activeStroke, size, minDim)
              }
            }
          }

          // 4. Stickers (Custom local bitmap + Symbols + Badges) & Text Overlays
          if (!isComparingOriginal) {
            val minDimDp = with(density) { min(fittedW, fittedH).toDp() }
            snapshot.stickerOverlays.forEach { sticker ->
              val isSelected = sticker.id == selectedStickerId
              val isBadge = sticker.symbol.length > 1
              val fontSizeSp = (minDimDp.value * 0.068f * sticker.scale).sp
              val cxPx = sticker.x * fittedW
              val cyPx = sticker.y * fittedH
              var overlaySize by remember(sticker.id) { mutableStateOf(IntSize.Zero) }

              Box(
                modifier =
                  Modifier
                    .offset {
                      IntOffset(
                        (cxPx - overlaySize.width / 2f).roundToInt(),
                        (cyPx - overlaySize.height / 2f).roundToInt(),
                      )
                    }
                    .onSizeChanged { overlaySize = it }
                    .graphicsLayer {
                      rotationZ = sticker.rotationDeg
                      alpha = sticker.opacity.coerceIn(0.2f, 1f)
                      scaleX = if (sticker.flipHorizontal) -1f else 1f
                    }
                    .pointerInput(sticker.id, activeTool) {
                      detectTapGestures(onTap = { onSelectSticker(sticker.id) })
                    }
                    .pointerInput(sticker.id, fittedW, fittedH) {
                      detectDragGestures(
                        onDragStart = { onSelectSticker(sticker.id) },
                        onDrag = { change, dragAmount ->
                          change.consume()
                          onMoveSticker(
                            sticker.id,
                            dragAmount.x / fittedW,
                            dragAmount.y / fittedH,
                          )
                        },
                        onDragEnd = { onCommitOverlay() },
                      )
                    }
                    .then(
                      if (isSelected) {
                        Modifier.border(1.5.dp, StudioTeal, RoundedCornerShape(10.dp))
                      } else {
                        Modifier
                      }
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
              ) {
                val customPath = sticker.customImagePath
                if (customPath != null) {
                  val customBmp = customStickerBitmaps[customPath]
                  if (customBmp != null) {
                    val img = remember(customBmp) { customBmp.asImageBitmap() }
                    val targetMaxDp = minDimDp * 0.24f * sticker.scale
                    val fitScale =
                      targetMaxDp / max(customBmp.width, customBmp.height).coerceAtLeast(1).toFloat()
                    val drawW = fitScale * customBmp.width
                    val drawH = fitScale * customBmp.height
                    Image(
                      bitmap = img,
                      contentDescription = "Stiker kustom pada foto",
                      contentScale = ContentScale.Fit,
                      modifier = Modifier.size(drawW, drawH),
                    )
                  }
                } else if (isBadge) {
                  Box(
                    modifier =
                      Modifier
                        .background(StudioObsidian.copy(alpha = 0.78f), RoundedCornerShape(6.dp))
                        .border(1.dp, Color(sticker.colorArgb), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                  ) {
                    Text(
                      text = sticker.symbol,
                      color = Color(sticker.colorArgb),
                      fontFamily = JetBrainsMonoFamily,
                      fontWeight = FontWeight.Bold,
                      fontSize = (fontSizeSp.value * 0.56f).sp,
                    )
                  }
                } else {
                  Text(
                    text = sticker.symbol,
                    color = Color(sticker.colorArgb),
                    fontSize = fontSizeSp,
                  )
                }
              }
            }

            snapshot.textOverlays.forEach { overlay ->
              val isSelected = overlay.id == selectedTextId
              val fontSizeSp = (minDimDp.value * 0.062f * overlay.scale).sp
              val cxPx = overlay.x * fittedW
              val cyPx = overlay.y * fittedH
              var overlaySize by remember(overlay.id) { mutableStateOf(IntSize.Zero) }
              val letterSpacing =
                if (overlay.fontStyle.letterSpacingEm != 0f) {
                  overlay.fontStyle.letterSpacingEm.em
                } else {
                  TextUnit.Unspecified
                }

              Box(
                modifier =
                  Modifier
                    .offset {
                      IntOffset(
                        (cxPx - overlaySize.width / 2f).roundToInt(),
                        (cyPx - overlaySize.height / 2f).roundToInt(),
                      )
                    }
                    .onSizeChanged { overlaySize = it }
                    .graphicsLayer {
                      rotationZ = overlay.rotationDeg
                      alpha = overlay.opacity.coerceIn(0.2f, 1f)
                    }
                    .pointerInput(overlay.id) {
                      detectTapGestures(
                        onTap = { onSelectText(overlay.id) },
                        onDoubleTap = { onEditText(overlay) },
                      )
                    }
                    .pointerInput(overlay.id, fittedW, fittedH) {
                      detectDragGestures(
                        onDragStart = { onSelectText(overlay.id) },
                        onDrag = { change, dragAmount ->
                          change.consume()
                          onMoveText(
                            overlay.id,
                            dragAmount.x / fittedW,
                            dragAmount.y / fittedH,
                          )
                        },
                        onDragEnd = { onCommitOverlay() },
                      )
                    }
                    .then(
                      if (isSelected) {
                        Modifier.border(1.5.dp, StudioAmber, RoundedCornerShape(10.dp))
                      } else {
                        Modifier
                      }
                    )
                    .padding(4.dp),
              ) {
                val boxModifier =
                  when (overlay.boxStyle) {
                    TextBoxStyle.PILL ->
                      Modifier
                        .background(Color(0xFF101218).copy(alpha = 0.76f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                    TextBoxStyle.CARD ->
                      Modifier
                        .background(StudioAmber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .border(1.5.dp, StudioAmber, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                    TextBoxStyle.SHADOW, TextBoxStyle.OUTLINE ->
                      Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                  }

                Box(modifier = boxModifier, contentAlignment = Alignment.Center) {
                  if (overlay.boxStyle == TextBoxStyle.OUTLINE) {
                    Text(
                      text = overlay.text,
                      color = Color(0xFF0C0E13),
                      fontSize = fontSizeSp,
                      fontFamily = overlay.fontStyle.composeFamily,
                      fontWeight = FontWeight.Bold,
                      letterSpacing = letterSpacing,
                      style =
                        TextStyle(
                          drawStyle = Stroke(width = 6f, join = StrokeJoin.Round),
                        ),
                    )
                  }
                  Text(
                    text = overlay.text,
                    color = Color(overlay.colorArgb),
                    fontSize = fontSizeSp,
                    fontFamily = overlay.fontStyle.composeFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = letterSpacing,
                    style =
                      if (overlay.boxStyle == TextBoxStyle.SHADOW) {
                        TextStyle(
                          shadow =
                            Shadow(
                              color = Color.Black.copy(alpha = 0.78f),
                              offset = Offset(0f, 3f),
                              blurRadius = 8f,
                            )
                        )
                      } else {
                        TextStyle.Default
                      },
                  )
                }
              }
            }
          }

          // 5. Drawing touch surface when DRAW tool is active
          if (activeTool == EditorTool.DRAW && !isComparingOriginal) {
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .testTag("draw_canvas_surface")
                  .pointerInput(fittedW, fittedH) {
                    detectDragGestures(
                      onDragStart = { offset ->
                        onStartStroke(
                          NormalizedPoint(
                            x = (offset.x / fittedW).coerceIn(0f, 1f),
                            y = (offset.y / fittedH).coerceIn(0f, 1f),
                          )
                        )
                      },
                      onDrag = { change, _ ->
                        change.consume()
                        onAppendStroke(
                          NormalizedPoint(
                            x = (change.position.x / fittedW).coerceIn(0f, 1f),
                            y = (change.position.y / fittedH).coerceIn(0f, 1f),
                          )
                        )
                      },
                      onDragEnd = { onEndStroke() },
                      onDragCancel = { onEndStroke() },
                    )
                  },
            )
          }

          // 6. Interactive Crop Overlay when CROP tool is active
          if (activeTool == EditorTool.CROP && !isComparingOriginal) {
            CropOverlay(
              cropRect = draftCropRect,
              imageAspect = imgAspect,
              targetAspect = activeAspectPreset.ratio,
              widthPx = fittedW,
              heightPx = fittedH,
              onCropChange = onDraftCropChange,
            )
          }
        }
      }

      // 7. Subtle Studio HUD Overlay (Compare badge / Segmenting / Zoom readout)
      Box(
        modifier =
          Modifier
            .align(Alignment.TopStart)
            .padding(12.dp),
      ) {
        if (isSegmenting) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .background(StudioSurfaceElevated.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
                .border(1.dp, StudioTeal.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            CircularProgressIndicator(
              color = StudioTeal,
              strokeWidth = 2.dp,
              modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = "Memisahkan subjek…",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
            )
          }
        } else if (isComparingOriginal) {
          Text(
            text = "ASLI",
            style = MaterialTheme.typography.labelSmall,
            color = StudioObsidian,
            modifier =
              Modifier
                .background(StudioAmber, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
          )
        } else if (effectiveZoom > 1.03f) {
          Text(
            text = String.format("%.1fx", effectiveZoom),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier =
              Modifier
                .background(StudioSurfaceElevated.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun CropOverlay(
  cropRect: CropRect,
  imageAspect: Float,
  targetAspect: Float?,
  widthPx: Float,
  heightPx: Float,
  onCropChange: (CropRect) -> Unit,
) {
  var activeHandle by remember { mutableStateOf<CropHandle?>(null) }
  var currentCrop by remember(cropRect) { mutableStateOf(cropRect) }

  Canvas(
    modifier =
      Modifier
        .fillMaxSize()
        .testTag("crop_overlay")
        .pointerInput(widthPx, heightPx, targetAspect) {
          detectDragGestures(
            onDragStart = { start ->
              val nx = start.x / widthPx
              val ny = start.y / heightPx
              val tol = 0.09f
              activeHandle =
                when {
                  kotlin.math.abs(nx - currentCrop.left) < tol &&
                    kotlin.math.abs(ny - currentCrop.top) < tol -> CropHandle.TOP_LEFT
                  kotlin.math.abs(nx - currentCrop.right) < tol &&
                    kotlin.math.abs(ny - currentCrop.top) < tol -> CropHandle.TOP_RIGHT
                  kotlin.math.abs(nx - currentCrop.left) < tol &&
                    kotlin.math.abs(ny - currentCrop.bottom) < tol -> CropHandle.BOTTOM_LEFT
                  kotlin.math.abs(nx - currentCrop.right) < tol &&
                    kotlin.math.abs(ny - currentCrop.bottom) < tol -> CropHandle.BOTTOM_RIGHT
                  nx in currentCrop.left..currentCrop.right &&
                    ny in currentCrop.top..currentCrop.bottom -> CropHandle.MOVE
                  else -> null
                }
            },
            onDrag = { change, drag ->
              change.consume()
              val handle = activeHandle ?: return@detectDragGestures
              val dx = drag.x / widthPx
              val dy = drag.y / heightPx
              val minSpan = 0.16f
              var l = currentCrop.left
              var t = currentCrop.top
              var r = currentCrop.right
              var b = currentCrop.bottom

              when (handle) {
                CropHandle.MOVE -> {
                  val w = r - l
                  val h = b - t
                  l = (l + dx).coerceIn(0f, 1f - w)
                  t = (t + dy).coerceIn(0f, 1f - h)
                  r = l + w
                  b = t + h
                }
                CropHandle.TOP_LEFT -> {
                  l = (l + dx).coerceIn(0f, r - minSpan)
                  t =
                    if (targetAspect != null) {
                      val desiredH = ((r - l) * imageAspect) / targetAspect
                      (b - desiredH).coerceIn(0f, b - minSpan)
                    } else {
                      (t + dy).coerceIn(0f, b - minSpan)
                    }
                }
                CropHandle.TOP_RIGHT -> {
                  r = (r + dx).coerceIn(l + minSpan, 1f)
                  t =
                    if (targetAspect != null) {
                      val desiredH = ((r - l) * imageAspect) / targetAspect
                      (b - desiredH).coerceIn(0f, b - minSpan)
                    } else {
                      (t + dy).coerceIn(0f, b - minSpan)
                    }
                }
                CropHandle.BOTTOM_LEFT -> {
                  l = (l + dx).coerceIn(0f, r - minSpan)
                  b =
                    if (targetAspect != null) {
                      val desiredH = ((r - l) * imageAspect) / targetAspect
                      (t + desiredH).coerceIn(t + minSpan, 1f)
                    } else {
                      (b + dy).coerceIn(t + minSpan, 1f)
                    }
                }
                CropHandle.BOTTOM_RIGHT -> {
                  r = (r + dx).coerceIn(l + minSpan, 1f)
                  b =
                    if (targetAspect != null) {
                      val desiredH = ((r - l) * imageAspect) / targetAspect
                      (t + desiredH).coerceIn(t + minSpan, 1f)
                    } else {
                      (b + dy).coerceIn(t + minSpan, 1f)
                    }
                }
              }

              // Re-clamp width if locked aspect hit vertical boundary
              if (targetAspect != null && handle != CropHandle.MOVE) {
                val actualH = b - t
                val lockedW = (actualH * targetAspect) / imageAspect
                if (handle == CropHandle.TOP_LEFT || handle == CropHandle.BOTTOM_LEFT) {
                  l = (r - lockedW).coerceIn(0f, r - minSpan)
                } else {
                  r = (l + lockedW).coerceIn(l + minSpan, 1f)
                }
              }

              val updated = CropRect(l, t, r, b)
              currentCrop = updated
              onCropChange(updated)
            },
            onDragEnd = { activeHandle = null },
          )
        },
  ) {
    val left = cropRect.left * size.width
    val top = cropRect.top * size.height
    val right = cropRect.right * size.width
    val bottom = cropRect.bottom * size.height
    val rect = Rect(left, top, right, bottom)

    // Scrim outside crop region
    val scrimColor = Color.Black.copy(alpha = 0.58f)
    drawRect(scrimColor, Offset.Zero, Size(size.width, top))
    drawRect(scrimColor, Offset(0f, bottom), Size(size.width, size.height - bottom))
    drawRect(scrimColor, Offset(0f, top), Size(left, bottom - top))
    drawRect(scrimColor, Offset(right, top), Size(size.width - right, bottom - top))

    // Rule of thirds lines
    val thirdW = rect.width / 3f
    val thirdH = rect.height / 3f
    val gridColor = Color.White.copy(alpha = 0.35f)
    for (i in 1..2) {
      drawLine(gridColor, Offset(left + thirdW * i, top), Offset(left + thirdW * i, bottom), 1.dp.toPx())
      drawLine(gridColor, Offset(left, top + thirdH * i), Offset(right, top + thirdH * i), 1.dp.toPx())
    }

    // Crisp outer frame
    drawRect(Color.White.copy(alpha = 0.85f), rect.topLeft, rect.size, style = Stroke(1.5.dp.toPx()))

    // Luminous Amber corner brackets
    val cornerLen = 18.dp.toPx()
    val strokeW = 3.5.dp.toPx()
    // Top-left
    drawLine(StudioAmber, Offset(left, top), Offset(left + cornerLen, top), strokeW, StrokeCap.Round)
    drawLine(StudioAmber, Offset(left, top), Offset(left, top + cornerLen), strokeW, StrokeCap.Round)
    // Top-right
    drawLine(StudioAmber, Offset(right, top), Offset(right - cornerLen, top), strokeW, StrokeCap.Round)
    drawLine(StudioAmber, Offset(right, top), Offset(right, top + cornerLen), strokeW, StrokeCap.Round)
    // Bottom-left
    drawLine(StudioAmber, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeW, StrokeCap.Round)
    drawLine(StudioAmber, Offset(left, bottom), Offset(left, bottom - cornerLen), strokeW, StrokeCap.Round)
    // Bottom-right
    drawLine(StudioAmber, Offset(right, bottom), Offset(right - cornerLen, bottom), strokeW, StrokeCap.Round)
    drawLine(StudioAmber, Offset(right, bottom), Offset(right, bottom - cornerLen), strokeW, StrokeCap.Round)
  }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNormalizedStroke(
  stroke: DrawStroke,
  size: Size,
  minDim: Float,
) {
  if (stroke.points.isEmpty()) return
  val strokeWidthPx = (stroke.strokeWidthFraction * minDim).coerceAtLeast(2f)
  val blend = if (stroke.isEraser) BlendMode.Clear else BlendMode.SrcOver
  val color = if (stroke.isEraser) Color.Transparent else Color(stroke.colorArgb)

  if (stroke.points.size == 1) {
    val pt = stroke.points.first()
    drawCircle(
      color = color,
      radius = strokeWidthPx / 2f,
      center = Offset(pt.x * size.width, pt.y * size.height),
      blendMode = blend,
    )
    return
  }

  val path = Path()
  val first = stroke.points.first()
  var prevX = first.x * size.width
  var prevY = first.y * size.height
  path.moveTo(prevX, prevY)
  for (i in 1 until stroke.points.size) {
    val pt = stroke.points[i]
    val cx = pt.x * size.width
    val cy = pt.y * size.height
    path.quadraticTo(prevX, prevY, (prevX + cx) / 2f, (prevY + cy) / 2f)
    prevX = cx
    prevY = cy
  }
  path.lineTo(prevX, prevY)
  drawPath(
    path = path,
    color = color,
    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    blendMode = blend,
  )
}
