package com.example.editor.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.editor.model.ExportFormat
import com.example.editor.model.SamplePhoto
import com.example.editor.model.StudioCatalog
import com.example.editor.model.TextBoxStyle
import com.example.editor.model.TextFontStyle
import com.example.editor.model.TextOverlay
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
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SamplePickerSheet(
  activeSampleId: String?,
  onDismiss: () -> Unit,
  onPickFromGallery: () -> Unit,
  onSelectSample: (SamplePhoto) -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    contentColor = StudioTextPrimary,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
      Text("Sumber Foto", style = MaterialTheme.typography.headlineSmall)
      Spacer(Modifier.height(4.dp))
      Text(
        "Buka foto dari galeri perangkat atau gunakan foto studio bawaan.",
        style = MaterialTheme.typography.bodyMedium,
        color = StudioTextSecondary,
      )
      Spacer(Modifier.height(16.dp))

      Button(
        onClick = onPickFromGallery,
        colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sheet_pick_gallery_button"),
      ) {
        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Pilih dari Galeri (Photo Picker)", style = MaterialTheme.typography.titleSmall)
      }

      Spacer(Modifier.height(20.dp))
      Text("Foto Studio Bawaan", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        StudioCatalog.samples.forEach { sample ->
          val isActive = sample.id == activeSampleId
          Column(
            modifier =
              Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(StudioSurfaceElevated)
                .border(
                  width = if (isActive) 2.dp else 1.dp,
                  color = if (isActive) StudioAmber else StudioOutline,
                  shape = RoundedCornerShape(12.dp),
                )
                .clickable { onSelectSample(sample) }
                .testTag("sample_photo_${sample.id}"),
          ) {
            Image(
              painter = painterResource(sample.drawableResId),
              contentDescription = sample.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxWidth().height(110.dp),
            )
            Column(modifier = Modifier.padding(10.dp)) {
              Text(
                sample.title,
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) StudioAmber else StudioTextPrimary,
              )
              Text(
                sample.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextSecondary,
              )
            }
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
  widthPx: Int,
  heightPx: Int,
  hasTransparency: Boolean,
  isExporting: Boolean,
  onDismiss: () -> Unit,
  onSaveGallery: (ExportFormat) -> Unit,
  onShare: (ExportFormat) -> Unit,
) {
  var selectedFormat by remember(hasTransparency) {
    mutableStateOf(if (hasTransparency) ExportFormat.PNG_LOSSLESS else ExportFormat.JPEG_HIGH)
  }

  ModalBottomSheet(
    onDismissRequest = { if (!isExporting) onDismiss() },
    containerColor = StudioSurface,
    contentColor = StudioTextPrimary,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Ekspor Foto", style = MaterialTheme.typography.headlineSmall)
          Text(
            if (hasTransparency) {
              "Gunakan PNG Lossless agar latar transparan tetap terjaga"
            } else {
              "Render resolusi penuh tanpa kehilangan detail"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (hasTransparency) StudioTeal else StudioTextSecondary,
          )
        }
        if (widthPx > 0 && heightPx > 0) {
          Spacer(Modifier.width(8.dp))
          Text(
            text = "${widthPx}×${heightPx}",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelMedium,
            color = StudioTeal,
            modifier =
              Modifier
                .background(StudioSurfaceElevated, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      Spacer(Modifier.height(18.dp))
      Text("Format & Kualitas", style = MaterialTheme.typography.titleSmall, color = StudioTextSecondary)
      Spacer(Modifier.height(8.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ExportFormat.entries.forEach { format ->
          val selected = format == selectedFormat
          FilterChip(
            selected = selected,
            onClick = { selectedFormat = format },
            label = { Text(format.label, style = MaterialTheme.typography.labelMedium) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = StudioAmberSoft,
                selectedLabelColor = StudioAmber,
                containerColor = StudioSurfaceElevated,
                labelColor = StudioTextPrimary,
              ),
            modifier = Modifier.weight(1f).testTag("format_${format.name.lowercase()}"),
          )
        }
      }

      Spacer(Modifier.height(20.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(
          onClick = { onShare(selectedFormat) },
          enabled = !isExporting,
          modifier = Modifier.weight(1f).height(50.dp).testTag("share_button"),
        ) {
          Icon(Icons.Rounded.Share, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("Bagikan")
        }

        Button(
          onClick = { onSaveGallery(selectedFormat) },
          enabled = !isExporting,
          colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
          modifier = Modifier.weight(1.4f).height(50.dp).testTag("save_gallery_button"),
        ) {
          if (isExporting) {
            CircularProgressIndicator(
              color = StudioObsidian,
              strokeWidth = 2.dp,
              modifier = Modifier.size(20.dp),
            )
          } else {
            Icon(Icons.Rounded.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Simpan ke Galeri", style = MaterialTheme.typography.titleSmall)
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
fun TextOverlayDialog(
  initialOverlay: TextOverlay?,
  onDismiss: () -> Unit,
  onConfirm: (
    text: String,
    colorArgb: Long,
    fontStyle: TextFontStyle,
    boxStyle: TextBoxStyle,
    scale: Float,
    rotationDeg: Float,
    opacity: Float,
  ) -> Unit,
) {
  var text by remember(initialOverlay) { mutableStateOf(initialOverlay?.text ?: "") }
  var colorArgb by remember(initialOverlay) {
    mutableLongStateOf(initialOverlay?.colorArgb ?: StudioCatalog.paletteColors.first())
  }
  var fontStyle by remember(initialOverlay) {
    mutableStateOf(initialOverlay?.fontStyle ?: TextFontStyle.MODERN)
  }
  var boxStyle by remember(initialOverlay) {
    mutableStateOf(initialOverlay?.boxStyle ?: TextBoxStyle.PILL)
  }
  var scale by remember(initialOverlay) {
    mutableFloatStateOf(initialOverlay?.scale ?: 1.0f)
  }
  var rotationDeg by remember(initialOverlay) {
    mutableFloatStateOf(initialOverlay?.rotationDeg ?: 0f)
  }
  var opacity by remember(initialOverlay) {
    mutableFloatStateOf(initialOverlay?.opacity ?: 1.0f)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    titleContentColor = StudioTextPrimary,
    textContentColor = StudioTextPrimary,
    title = { Text(if (initialOverlay == null) "Tambah Teks" else "Ubah Teks") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          placeholder = { Text("Ketik teks untuk foto…") },
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = StudioAmber,
              unfocusedBorderColor = StudioOutline,
              focusedTextColor = StudioTextPrimary,
              unfocusedTextColor = StudioTextPrimary,
            ),
          modifier = Modifier.fillMaxWidth().testTag("text_overlay_input"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Gaya Font", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TextFontStyle.entries.forEach { style ->
              val selected = fontStyle == style
              Box(
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) StudioAmberSoft else StudioSurfaceElevated)
                    .border(1.dp, if (selected) StudioAmber else StudioOutline, RoundedCornerShape(8.dp))
                    .clickable { fontStyle = style }
                    .testTag("dialog_font_${style.name.lowercase()}")
                    .padding(horizontal = 12.dp, vertical = 7.dp),
              ) {
                Text(
                  text = "Aa · ${style.label}",
                  fontFamily = style.composeFamily,
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) StudioAmber else StudioTextPrimary,
                )
              }
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Gaya Kotak", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TextBoxStyle.entries.forEach { box ->
              val selected = boxStyle == box
              FilterChip(
                selected = selected,
                onClick = { boxStyle = box },
                label = { Text(box.label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = StudioTealSoft,
                    selectedLabelColor = StudioTeal,
                    containerColor = StudioSurfaceElevated,
                    labelColor = StudioTextPrimary,
                  ),
                modifier = Modifier.testTag("dialog_box_${box.name.lowercase()}"),
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Warna", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            StudioCatalog.paletteColors.forEach { argb ->
              val selected = argb == colorArgb
              Box(
                modifier =
                  Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(if (selected) 3.dp else 1.dp, if (selected) StudioAmber else StudioOutline, CircleShape)
                    .clickable { colorArgb = argb },
              )
            }
          }
        }

        Column {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Ukuran", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
            Text(
              text = "${(scale * 100).roundToInt()}%",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelSmall,
              color = StudioAmber,
            )
          }
          Slider(
            value = scale,
            onValueChange = { scale = it },
            valueRange = 0.6f..2.2f,
            colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber),
          )
        }

        Column {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Rotasi", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
            Text(
              text = "${rotationDeg.roundToInt()}°",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelSmall,
              color = StudioAmber,
            )
          }
          Slider(
            value = rotationDeg,
            onValueChange = { rotationDeg = it },
            valueRange = -45f..45f,
            colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber),
          )
        }

        Column {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Opasitas", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
            Text(
              text = "${(opacity * 100).roundToInt()}%",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelSmall,
              color = StudioAmber,
            )
          }
          Slider(
            value = opacity,
            onValueChange = { opacity = it },
            valueRange = 0.2f..1f,
            colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onConfirm(text, colorArgb, fontStyle, boxStyle, scale, rotationDeg, opacity)
        },
        enabled = text.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
        modifier = Modifier.testTag("confirm_text_dialog_button"),
      ) {
        Text("Terapkan")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Batal", color = StudioTextSecondary)
      }
    },
  )
}
