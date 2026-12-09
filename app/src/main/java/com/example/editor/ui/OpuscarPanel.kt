package com.example.editor.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.editor.model.OpuscarCategory
import com.example.editor.model.OpuscarState
import com.example.editor.model.OpuscarStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberSoft
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.StudioTealSoft
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlin.math.roundToInt

@Composable
fun OpuscarPanel(
  opuscar: OpuscarState,
  activeCategory: OpuscarCategory,
  thumbnails: Map<OpuscarStyle, Bitmap>,
  onSelectCategory: (OpuscarCategory) -> Unit,
  onSelectStyle: (OpuscarStyle) -> Unit,
  onIntensityChange: (Float) -> Unit,
  onDetailChange: (Float) -> Unit,
  onCommitSlider: () -> Unit,
  onReset: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val visibleStyles =
    remember(activeCategory) {
      if (activeCategory == OpuscarCategory.ALL) {
        OpuscarStyle.entries
      } else {
        listOf(OpuscarStyle.NONE) + OpuscarStyle.entries.filter { it.category == activeCategory }
      }
    }

  Column(
    modifier = modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    // Header + Categories + Reset
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OpuscarCategory.entries.forEach { category ->
          val selected = category == activeCategory
          FilterChip(
            selected = selected,
            onClick = { onSelectCategory(category) },
            label = { Text(category.label, style = MaterialTheme.typography.labelSmall) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = StudioTealSoft,
                selectedLabelColor = StudioTeal,
                containerColor = StudioSurfaceElevated,
                labelColor = StudioTextSecondary,
              ),
            modifier = Modifier.testTag("opuscar_cat_${category.name.lowercase()}"),
          )
        }
      }

      if (opuscar.style != OpuscarStyle.NONE) {
        IconButton(
          onClick = onReset,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("opuscar_reset_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Reset gaya Lemo Opuscar",
            tint = StudioTextSecondary,
          )
        }
      }
    }

    // Active Style Subtitle Hint
    if (opuscar.style != OpuscarStyle.NONE) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(Color(opuscar.style.accentArgb)),
        )
        Text(
          text = "Lemo Opuscar • ${opuscar.style.label}: ${opuscar.style.subtitle}",
          style = MaterialTheme.typography.labelSmall,
          color = StudioTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    // Intensity & Detail Sliders when an artistic style is active
    if (opuscar.style != OpuscarStyle.NONE) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        OpuscarSliderRow(
          label = "Intensitas",
          value = opuscar.intensity,
          onValueChange = onIntensityChange,
          onCommit = onCommitSlider,
          accentColor = StudioTeal,
          testTag = "opuscar_intensity_slider",
        )
        OpuscarSliderRow(
          label = "Tekstur",
          value = opuscar.detail,
          onValueChange = onDetailChange,
          onCommit = onCommitSlider,
          accentColor = StudioAmber,
          testTag = "opuscar_detail_slider",
        )
      }
    }

    // Visual Style Strip
    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(visibleStyles, key = { it.name }) { style ->
        val isSelected = style == opuscar.style
        val accent = Color(style.accentArgb)
        val thumb = thumbnails[style]

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier =
            Modifier
              .width(74.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable { onSelectStyle(style) }
              .testTag("opuscar_style_${style.name.lowercase()}")
              .padding(vertical = 2.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StudioSurfaceElevated)
                .border(
                  width = if (isSelected) 2.dp else 1.dp,
                  color = if (isSelected) accent else StudioOutline,
                  shape = RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
          ) {
            if (thumb != null) {
              val img = remember(thumb) { thumb.asImageBitmap() }
              Image(
                bitmap = img,
                contentDescription = "Gaya Opuscar ${style.label}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              Box(
                modifier =
                  Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.85f)),
              )
            }

            if (style != OpuscarStyle.NONE) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .border(1.dp, Color.Black.copy(alpha = 0.4f), CircleShape),
              )
            }
          }

          Spacer(Modifier.height(4.dp))
          Text(
            text = style.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) StudioTextPrimary else StudioTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun OpuscarSliderRow(
  label: String,
  value: Float,
  onValueChange: (Float) -> Unit,
  onCommit: () -> Unit,
  accentColor: Color,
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
      modifier = Modifier.width(64.dp),
    )
    Slider(
      value = value,
      onValueChange = onValueChange,
      onValueChangeFinished = onCommit,
      valueRange = 0f..1f,
      colors =
        SliderDefaults.colors(
          thumbColor = accentColor,
          activeTrackColor = accentColor,
          inactiveTrackColor = StudioOutline,
        ),
      modifier = Modifier.weight(1f).height(32.dp).testTag(testTag),
    )
    Text(
      text = "${(value * 100).roundToInt()}%",
      fontFamily = JetBrainsMonoFamily,
      style = MaterialTheme.typography.labelSmall,
      color = accentColor,
      modifier =
        Modifier
          .background(if (accentColor == StudioAmber) StudioAmberSoft else StudioTealSoft, RoundedCornerShape(6.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}
