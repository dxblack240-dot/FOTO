package com.example.video.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.editor.model.StudioCatalog
import com.example.editor.model.TextFontStyle
import com.example.editor.viewmodel.PhotoEditorViewModel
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
import com.example.video.model.VideoAspectPreset
import com.example.video.model.VideoEditConfig
import com.example.video.model.VideoExportStatus
import com.example.video.model.VideoTextPosition
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun VideoTrimPanel(
  durationMs: Long,
  trimStartMs: Long,
  trimEndMs: Long,
  thumbnails: List<Bitmap>,
  onTrimChange: (Long, Long) -> Unit,
  onResetTrim: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val safeDuration = durationMs.coerceAtLeast(1000L)
  val effectiveEnd = trimEndMs.takeIf { it > 0L } ?: safeDuration
  val clipSpanMs = (effectiveEnd - trimStartMs).coerceAtLeast(0L)

  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Durasi Klip: ${formatMsPrecise(clipSpanMs)} (${formatMsPrecise(trimStartMs)} – ${formatMsPrecise(effectiveEnd)})",
        fontFamily = JetBrainsMonoFamily,
        style = MaterialTheme.typography.labelSmall,
        color = StudioAmber,
      )
      IconButton(
        onClick = onResetTrim,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_trim_reset"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = "Reset pemangkasan video",
          tint = StudioTextSecondary,
        )
      }
    }

    // Filmstrip Thumbnail Bar
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(44.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(StudioSurfaceElevated)
          .border(1.dp, StudioOutline, RoundedCornerShape(8.dp)),
    ) {
      if (thumbnails.isNotEmpty()) {
        Row(modifier = Modifier.fillMaxSize()) {
          thumbnails.forEach { bmp ->
            val img = remember(bmp) { bmp.asImageBitmap() }
            Image(
              bitmap = img,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.weight(1f).fillMaxHeight(),
            )
          }
        }
      } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = "Memuat pratinjau timeline…",
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextSecondary,
          )
        }
      }
    }

    RangeSlider(
      value = trimStartMs.toFloat()..effectiveEnd.toFloat().coerceAtLeast(trimStartMs.toFloat() + 100f),
      onValueChange = { range ->
        onTrimChange(range.start.roundToLong(), range.endInclusive.roundToLong())
      },
      valueRange = 0f..safeDuration.toFloat(),
      colors =
        SliderDefaults.colors(
          thumbColor = StudioAmber,
          activeTrackColor = StudioAmber,
          inactiveTrackColor = StudioOutline,
        ),
      modifier = Modifier.fillMaxWidth().testTag("video_trim_range_slider"),
    )
  }
}

@Composable
fun VideoColorSpeedPanel(
  config: VideoEditConfig,
  onBrightnessChange: (Float) -> Unit,
  onContrastChange: (Float) -> Unit,
  onSaturationChange: (Float) -> Unit,
  onSpeedSelect: (Float) -> Unit,
  onToggleMute: () -> Unit,
  onResetColor: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val speedOptions = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }

  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    // Speed + Audio Row
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        speedOptions.forEach { spd ->
          val selected = kotlin.math.abs(config.speed - spd) < 0.02f
          FilterChip(
            selected = selected,
            onClick = { onSpeedSelect(spd) },
            label = {
              Text(
                text = "${spd}x",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
              )
            },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = StudioAmberSoft,
                selectedLabelColor = StudioAmber,
                containerColor = StudioSurfaceElevated,
                labelColor = StudioTextSecondary,
              ),
            modifier = Modifier.testTag("video_speed_${spd}x"),
          )
        }
      }

      FilterChip(
        selected = config.muteAudio,
        onClick = onToggleMute,
        leadingIcon = {
          Icon(
            imageVector =
              if (config.muteAudio) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        label = {
          Text(
            text = if (config.muteAudio) "Bisu" else "Audio",
            style = MaterialTheme.typography.labelSmall,
          )
        },
        colors =
          FilterChipDefaults.filterChipColors(
            selectedContainerColor = StudioTealSoft,
            selectedLabelColor = StudioTeal,
            containerColor = StudioSurfaceElevated,
            labelColor = StudioTextSecondary,
          ),
        modifier = Modifier.testTag("video_mute_chip"),
      )

      IconButton(
        onClick = onResetColor,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_color_reset"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = "Reset warna video",
          tint = StudioTextSecondary,
        )
      }
    }

    VideoToneSliderRow(
      label = "Cerah",
      value = config.brightness,
      range = -0.45f..0.45f,
      displayText = "${(config.brightness * 100).roundToInt()}",
      onValueChange = onBrightnessChange,
      testTag = "video_brightness_slider",
    )
    VideoToneSliderRow(
      label = "Kontras",
      value = config.contrast,
      range = -0.45f..0.65f,
      displayText = "${(config.contrast * 100).roundToInt()}",
      onValueChange = onContrastChange,
      testTag = "video_contrast_slider",
    )
    VideoToneSliderRow(
      label = "Saturasi",
      value = config.saturation,
      range = -1f..1f,
      displayText = "${(config.saturation * 100).roundToInt()}",
      onValueChange = onSaturationChange,
      testTag = "video_saturation_slider",
    )
  }
}

@Composable
private fun VideoToneSliderRow(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  displayText: String,
  onValueChange: (Float) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = StudioTextSecondary,
      modifier = Modifier.width(58.dp),
    )
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = range,
      colors =
        SliderDefaults.colors(
          thumbColor = StudioTeal,
          activeTrackColor = StudioTeal,
          inactiveTrackColor = StudioOutline,
        ),
      modifier = Modifier.weight(1f).height(28.dp).testTag(testTag),
    )
    Text(
      text = displayText,
      fontFamily = JetBrainsMonoFamily,
      style = MaterialTheme.typography.labelSmall,
      color = StudioTeal,
      modifier =
        Modifier
          .width(38.dp)
          .background(StudioSurfaceElevated, RoundedCornerShape(6.dp))
          .padding(horizontal = 4.dp, vertical = 2.dp),
    )
  }
}

@Composable
fun VideoTransformPanel(
  rotationDegrees: Int,
  activeAspect: VideoAspectPreset,
  onRotateClockwise: () -> Unit,
  onSelectAspect: (VideoAspectPreset) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Rasio & Orientasi Video",
        style = MaterialTheme.typography.titleSmall,
        color = StudioTextPrimary,
      )
      OutlinedButton(
        onClick = onRotateClockwise,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("video_rotate_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.RotateRight,
          contentDescription = null,
          tint = StudioAmber,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text("Putar 90° (${rotationDegrees % 360}°)", color = StudioTextPrimary)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      VideoAspectPreset.entries.forEach { preset ->
        val selected = preset == activeAspect
        FilterChip(
          selected = selected,
          onClick = { onSelectAspect(preset) },
          label = { Text(preset.label, style = MaterialTheme.typography.labelMedium) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioAmberSoft,
              selectedLabelColor = StudioAmber,
              containerColor = StudioSurfaceElevated,
              labelColor = StudioTextSecondary,
            ),
          modifier = Modifier.testTag("video_aspect_${preset.name.lowercase()}"),
        )
      }
    }
  }
}

@Composable
fun VideoTextOverlayPanel(
  text: String,
  colorArgb: Long,
  fontStyle: TextFontStyle,
  position: VideoTextPosition,
  onTextChange: (String, Long, TextFontStyle, VideoTextPosition) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedTextField(
      value = text,
      onValueChange = { next -> onTextChange(next, colorArgb, fontStyle, position) },
      singleLine = true,
      placeholder = { Text("Tulis judul / watermark video…", color = StudioTextSecondary) },
      trailingIcon = {
        if (text.isNotEmpty()) {
          IconButton(onClick = { onTextChange("", colorArgb, fontStyle, position) }) {
            Icon(Icons.Rounded.Clear, contentDescription = "Hapus judul video", tint = StudioTextSecondary)
          }
        }
      },
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = StudioAmber,
          unfocusedBorderColor = StudioOutline,
          focusedTextColor = StudioTextPrimary,
          unfocusedTextColor = StudioTextPrimary,
        ),
      modifier = Modifier.fillMaxWidth().testTag("video_overlay_text_input"),
    )

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      VideoTextPosition.entries.forEach { pos ->
        FilterChip(
          selected = pos == position,
          onClick = { onTextChange(text, colorArgb, fontStyle, pos) },
          label = { Text(pos.label, style = MaterialTheme.typography.labelSmall) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioTealSoft,
              selectedLabelColor = StudioTeal,
              containerColor = StudioSurfaceElevated,
              labelColor = StudioTextSecondary,
            ),
        )
      }

      Spacer(Modifier.width(4.dp))

      StudioCatalog.paletteColors.forEach { swatchArgb ->
        val selected = swatchArgb == colorArgb
        Box(
          modifier =
            Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(Color(swatchArgb))
              .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) StudioAmber else StudioOutline,
                shape = CircleShape,
              )
              .clickable { onTextChange(text, swatchArgb, fontStyle, position) },
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      TextFontStyle.entries.forEach { style ->
        FilterChip(
          selected = style == fontStyle,
          onClick = { onTextChange(text, colorArgb, style, position) },
          label = {
            Text(
              text = style.label,
              fontFamily = style.composeFamily,
              style = MaterialTheme.typography.labelSmall,
            )
          },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioAmberSoft,
              selectedLabelColor = StudioAmber,
              containerColor = StudioSurfaceElevated,
              labelColor = StudioTextSecondary,
            ),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoExportSheet(
  config: VideoEditConfig,
  durationMs: Long,
  exportStatus: VideoExportStatus,
  onDismiss: () -> Unit,
  onSaveGallery: () -> Unit,
  onShare: () -> Unit,
  onCancelExport: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = { if (!exportStatus.isExporting) onDismiss() },
    containerColor = StudioSurface,
    contentColor = StudioTextPrimary,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Rounded.Movie, contentDescription = null, tint = StudioAmber)
        Column {
          Text(
            text = "Ekspor Video Lemo Opuscar (MP4)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          val effectiveEnd = config.trimEndMs.takeIf { it > 0L } ?: durationMs
          val trimLen = (effectiveEnd - config.trimStartMs).coerceAtLeast(0L)
          val styleText = config.activeStyleLabel ?: "Original"
          Text(
            text = "Gaya: $styleText • Durasi: ${formatMsPrecise(trimLen)} • ${config.speed}x",
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
          )
        }
      }

      if (exportStatus.isExporting) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          LinearProgressIndicator(
            progress = { (exportStatus.progressPercent / 100f).coerceIn(0f, 1f) },
            color = StudioAmber,
            trackColor = StudioOutline,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Merender video Opuscar… ${exportStatus.progressPercent}%",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelMedium,
              color = StudioAmber,
            )
            OutlinedButton(onClick = onCancelExport) {
              Text("Batalkan", color = StudioTextPrimary)
            }
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onSaveGallery,
            colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
            contentPadding = PaddingValues(vertical = 12.dp),
            modifier = Modifier.weight(1f).testTag("video_save_gallery_button"),
          ) {
            Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Simpan MP4")
          }

          OutlinedButton(
            onClick = onShare,
            contentPadding = PaddingValues(vertical = 12.dp),
            modifier = Modifier.weight(1f).testTag("video_share_button"),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = null, tint = StudioTeal, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Bagikan", color = StudioTextPrimary)
          }
        }
      }

      Spacer(Modifier.height(6.dp))
    }
  }
}

fun formatMsPrecise(ms: Long): String {
  val clamped = ms.coerceAtLeast(0L)
  val totalSec = clamped / 1000L
  val mins = totalSec / 60L
  val secs = totalSec % 60L
  val tenths = (clamped % 1000L) / 100L
  return String.format("%02d:%02d.%d", mins, secs, tenths)
}

fun formatMsClock(ms: Long): String {
  val clamped = ms.coerceAtLeast(0L)
  val totalSec = clamped / 1000L
  val mins = totalSec / 60L
  val secs = totalSec % 60L
  return String.format("%02d:%02d", mins, secs)
}
