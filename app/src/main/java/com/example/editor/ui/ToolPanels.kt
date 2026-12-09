package com.example.editor.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoFixOff
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.editor.model.AdjustmentParam
import com.example.editor.model.Adjustments
import com.example.editor.model.AspectPreset
import com.example.editor.model.BackgroundCutoutState
import com.example.editor.model.BackgroundMode
import com.example.editor.model.CustomStickerItem
import com.example.editor.model.FilterCategory
import com.example.editor.model.FrameState
import com.example.editor.model.HslColorBand
import com.example.editor.model.HslState
import com.example.editor.model.MirrorMode
import com.example.editor.model.MotionBlurMode
import com.example.editor.model.MotionBlurState
import com.example.editor.model.PhotoFilter
import com.example.editor.model.PhotoFrameStyle
import com.example.editor.model.PolishArtEffect
import com.example.editor.model.PolishEffectTab
import com.example.editor.model.PolishEffectsState
import com.example.editor.model.SplashTargetColor
import com.example.editor.model.StickerCategory
import com.example.editor.model.StickerOverlay
import com.example.editor.model.StudioCatalog
import com.example.editor.model.TextBoxStyle
import com.example.editor.model.TextFontStyle
import com.example.editor.model.TextOverlay
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberSoft
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.StudioTealSoft
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun FilterStripPanel(
  activeFilter: PhotoFilter,
  activeCategory: FilterCategory,
  filterIntensity: Float,
  thumbnails: Map<PhotoFilter, Bitmap>,
  onSelectCategory: (FilterCategory) -> Unit,
  onSelectFilter: (PhotoFilter) -> Unit,
  onIntensityChange: (Float) -> Unit,
  onCommitIntensity: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val visibleFilters =
    remember(activeCategory) {
      if (activeCategory == FilterCategory.ALL) {
        PhotoFilter.entries
      } else {
        listOf(PhotoFilter.ORIGINAL) + PhotoFilter.entries.filter { it.category == activeCategory }
      }
    }

  Column(
    modifier = modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilterCategory.entries.forEach { category ->
        val selected = category == activeCategory
        FilterChip(
          selected = selected,
          onClick = { onSelectCategory(category) },
          label = { Text(category.label, style = MaterialTheme.typography.labelSmall) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioAmberSoft,
              selectedLabelColor = StudioAmber,
              containerColor = StudioSurfaceElevated,
              labelColor = StudioTextSecondary,
            ),
          modifier = Modifier.testTag("filter_cat_${category.name.lowercase()}"),
        )
      }
    }

    if (activeFilter != PhotoFilter.ORIGINAL) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Intensitas",
          style = MaterialTheme.typography.labelMedium,
          color = StudioTextSecondary,
        )
        Slider(
          value = filterIntensity,
          onValueChange = onIntensityChange,
          onValueChangeFinished = onCommitIntensity,
          valueRange = 0f..1f,
          colors =
            SliderDefaults.colors(
              thumbColor = StudioAmber,
              activeTrackColor = StudioAmber,
              inactiveTrackColor = StudioOutline,
            ),
          modifier = Modifier.weight(1f).testTag("filter_intensity_slider"),
        )
        Text(
          text = "${(filterIntensity * 100).roundToInt()}%",
          fontFamily = JetBrainsMonoFamily,
          style = MaterialTheme.typography.labelSmall,
          color = StudioAmber,
          modifier =
            Modifier
              .background(StudioSurfaceElevated, RoundedCornerShape(6.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }

    LazyRow(
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      items(visibleFilters, key = { it.name }) { filter ->
        val isSelected = filter == activeFilter
        val thumb = thumbnails[filter]
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier =
            Modifier
              .clip(RoundedCornerShape(12.dp))
              .clickable { onSelectFilter(filter) }
              .testTag("filter_item_${filter.name.lowercase()}")
              .padding(2.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(
                  width = if (isSelected) 2.dp else 1.dp,
                  color = if (isSelected) StudioAmber else StudioOutline,
                  shape = RoundedCornerShape(10.dp),
                )
                .background(StudioSurfaceElevated),
            contentAlignment = Alignment.Center,
          ) {
            if (thumb != null) {
              val img = remember(thumb) { thumb.asImageBitmap() }
              Image(
                bitmap = img,
                contentDescription = "Pratinjau filter ${filter.label}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            }
          }
          Spacer(Modifier.height(5.dp))
          Text(
            text = filter.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) StudioAmber else StudioTextSecondary,
          )
        }
      }
    }
  }
}

@Composable
fun AdjustmentsPanel(
  adjustments: Adjustments,
  activeParam: AdjustmentParam,
  onSelectParam: (AdjustmentParam) -> Unit,
  onValueChange: (AdjustmentParam, Float) -> Unit,
  onValueCommit: () -> Unit,
  onResetActive: () -> Unit,
  onAutoEnhance: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val currentValue = adjustments.valueOf(activeParam)
  val formattedValue =
    if (activeParam.min < 0f && currentValue > 0f) {
      "+${currentValue.roundToInt()}"
    } else {
      "${currentValue.roundToInt()}"
    }

  Column(
    modifier = modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = activeParam.label,
          style = MaterialTheme.typography.titleSmall,
          color = StudioTextPrimary,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(StudioTealSoft)
              .border(1.dp, StudioTeal.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
              .clickable(onClick = onAutoEnhance)
              .testTag("auto_enhance_button")
              .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoFixHigh,
            contentDescription = "Penyesuaian otomatis",
            tint = StudioTeal,
            modifier = Modifier.size(14.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = "Otomatis",
            style = MaterialTheme.typography.labelSmall,
            color = StudioTeal,
          )
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = formattedValue,
          fontFamily = JetBrainsMonoFamily,
          style = MaterialTheme.typography.labelMedium,
          color = if (currentValue != activeParam.defaultValue) StudioAmber else StudioTextSecondary,
          modifier =
            Modifier
              .background(StudioSurfaceElevated, RoundedCornerShape(6.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Spacer(Modifier.width(6.dp))
        IconButton(
          onClick = onResetActive,
          enabled = currentValue != activeParam.defaultValue,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_adjustment_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Reset ${activeParam.label}",
            tint = if (currentValue != activeParam.defaultValue) StudioAmber else StudioTextSecondary.copy(alpha = 0.4f),
          )
        }
      }
    }

    Slider(
      value = currentValue,
      onValueChange = { onValueChange(activeParam, it) },
      onValueChangeFinished = onValueCommit,
      valueRange = activeParam.min..activeParam.max,
      colors =
        SliderDefaults.colors(
          thumbColor = StudioAmber,
          activeTrackColor = StudioAmber,
          inactiveTrackColor = StudioOutline,
        ),
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .testTag("adjustment_slider"),
    )

    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(AdjustmentParam.entries, key = { it.name }) { param ->
        val isSelected = param == activeParam
        val isModified = adjustments.valueOf(param) != param.defaultValue
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(if (isSelected) StudioAmberSoft else StudioSurfaceElevated)
              .border(
                width = 1.dp,
                color = if (isSelected) StudioAmber else StudioOutline,
                shape = RoundedCornerShape(10.dp),
              )
              .clickable { onSelectParam(param) }
              .testTag("adj_chip_${param.name.lowercase()}")
              .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          if (isModified) {
            Box(
              modifier =
                Modifier
                  .size(6.dp)
                  .background(StudioTeal, CircleShape),
            )
            Spacer(Modifier.width(6.dp))
          }
          Text(
            text = param.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) StudioAmber else StudioTextPrimary,
          )
        }
      }
    }
  }
}

@Composable
fun HslPanel(
  hsl: HslState,
  activeBand: HslColorBand,
  onSelectBand: (HslColorBand) -> Unit,
  onHueChange: (Float) -> Unit,
  onSatChange: (Float) -> Unit,
  onLumChange: (Float) -> Unit,
  onCommit: () -> Unit,
  onReset: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val adj = hsl.bandOf(activeBand)
  var activeChannel by remember { mutableIntStateOf(0) } // 0=Rona, 1=Saturasi, 2=Terang

  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        HslColorBand.entries.forEach { band ->
          val selected = band == activeBand
          val modified = !hsl.bandOf(band).isDefault
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color(band.colorArgb))
                .border(
                  width = if (selected) 3.dp else 1.dp,
                  color = if (selected) Color.White else StudioOutline,
                  shape = CircleShape,
                )
                .clickable { onSelectBand(band) }
                .testTag("hsl_band_${band.name.lowercase()}"),
          ) {
            if (modified) {
              Box(
                modifier =
                  Modifier
                    .size(7.dp)
                    .background(Color.White, CircleShape),
              )
            }
          }
        }
      }

      IconButton(
        onClick = onReset,
        enabled = hsl.isActive,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_hsl_button"),
      ) {
        Icon(
          Icons.Rounded.Refresh,
          contentDescription = "Reset semua warna HSL",
          tint = if (hsl.isActive) StudioAmber else StudioTextSecondary.copy(alpha = 0.4f),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      val channels = listOf("Rona" to adj.hueShift, "Saturasi" to adj.saturationShift, "Terang" to adj.luminanceShift)
      channels.forEachIndexed { idx, (label, value) ->
        val selected = activeChannel == idx
        FilterChip(
          selected = selected,
          onClick = { activeChannel = idx },
          label = { Text(label, style = MaterialTheme.typography.labelSmall) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioAmberSoft,
              selectedLabelColor = StudioAmber,
              containerColor = StudioSurfaceElevated,
              labelColor = StudioTextPrimary,
            ),
          modifier = Modifier.testTag("hsl_ch_$idx"),
        )
      }

      val activeVal = channels[activeChannel].second
      val range = if (activeChannel == 0) -30f..30f else -100f..100f
      Slider(
        value = activeVal,
        onValueChange = {
          when (activeChannel) {
            0 -> onHueChange(it)
            1 -> onSatChange(it)
            else -> onLumChange(it)
          }
        },
        onValueChangeFinished = onCommit,
        valueRange = range,
        colors =
          SliderDefaults.colors(
            thumbColor = Color(activeBand.colorArgb),
            activeTrackColor = Color(activeBand.colorArgb),
            inactiveTrackColor = StudioOutline,
          ),
        modifier = Modifier.weight(1f).testTag("hsl_slider"),
      )

      Text(
        text = "${if (activeVal > 0f) "+" else ""}${activeVal.roundToInt()}",
        fontFamily = JetBrainsMonoFamily,
        style = MaterialTheme.typography.labelSmall,
        color = StudioAmber,
        modifier =
          Modifier
            .background(StudioSurfaceElevated, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
      )
    }
  }
}

@Composable
fun PolishEffectsPanel(
  effects: PolishEffectsState,
  activeTab: PolishEffectTab,
  onSelectTab: (PolishEffectTab) -> Unit,
  onSelectSplash: (SplashTargetColor) -> Unit,
  onSplashToleranceChange: (Float) -> Unit,
  onSelectMirror: (MirrorMode) -> Unit,
  onMosaicIntensityChange: (Float) -> Unit,
  onSelectArtEffect: (PolishArtEffect) -> Unit,
  onArtIntensityChange: (Float) -> Unit,
  onArtAccentColor: (Long) -> Unit,
  onCommitSlider: () -> Unit,
  onReset: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        PolishEffectTab.entries.forEach { tab ->
          val selected = tab == activeTab
          FilterChip(
            selected = selected,
            onClick = { onSelectTab(tab) },
            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = StudioAmberSoft,
                selectedLabelColor = StudioAmber,
                containerColor = StudioSurfaceElevated,
                labelColor = StudioTextPrimary,
              ),
            modifier = Modifier.testTag("effect_tab_${tab.name.lowercase()}"),
          )
        }
      }

      IconButton(
        onClick = onReset,
        enabled = effects.isActive,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_effects_button"),
      ) {
        Icon(
          Icons.Rounded.Refresh,
          contentDescription = "Reset semua efek Polish",
          tint = if (effects.isActive) StudioAmber else StudioTextSecondary.copy(alpha = 0.4f),
        )
      }
    }

    when (activeTab) {
      PolishEffectTab.SPLASH -> {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SplashTargetColor.entries.forEach { target ->
            val selected = effects.splashTarget == target
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier =
                Modifier
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (selected) StudioAmberSoft else StudioSurfaceElevated)
                  .border(1.dp, if (selected) StudioAmber else StudioOutline, RoundedCornerShape(10.dp))
                  .clickable { onSelectSplash(target) }
                  .testTag("splash_${target.name.lowercase()}")
                  .padding(horizontal = 11.dp, vertical = 8.dp),
            ) {
              Box(
                modifier =
                  Modifier
                    .size(12.dp)
                    .background(Color(target.colorArgb), CircleShape)
                    .border(1.dp, StudioOutline, CircleShape),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = target.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) StudioAmber else StudioTextPrimary,
              )
            }
          }
        }
        if (effects.isSplashActive) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text("Toleransi", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
            Slider(
              value = effects.splashTolerance,
              onValueChange = onSplashToleranceChange,
              onValueChangeFinished = onCommitSlider,
              valueRange = 0.1f..1f,
              colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber),
              modifier = Modifier.weight(1f).testTag("splash_tolerance_slider"),
            )
            Text(
              text = "${(effects.splashTolerance * 100).roundToInt()}%",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelSmall,
              color = StudioAmber,
            )
          }
        }
      }

      PolishEffectTab.MIRROR -> {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MirrorMode.entries.forEach { mode ->
            val selected = effects.mirrorMode == mode
            Box(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (selected) StudioAmberSoft else StudioSurfaceElevated)
                  .border(1.dp, if (selected) StudioAmber else StudioOutline, RoundedCornerShape(10.dp))
                  .clickable { onSelectMirror(mode) }
                  .testTag("mirror_${mode.name.lowercase()}")
                  .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
              Text(
                text = mode.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) StudioAmber else StudioTextPrimary,
              )
            }
          }
        }
      }

      PolishEffectTab.MOSAIC -> {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("Ukuran Piksel", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
          Slider(
            value = effects.mosaicIntensity,
            onValueChange = onMosaicIntensityChange,
            onValueChangeFinished = onCommitSlider,
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber),
            modifier = Modifier.weight(1f).testTag("mosaic_slider"),
          )
          Text(
            text = "${effects.mosaicIntensity.roundToInt()}",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = StudioAmber,
            modifier =
              Modifier
                .background(StudioSurfaceElevated, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      PolishEffectTab.ART -> {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PolishArtEffect.entries.forEach { art ->
            val selected = effects.artEffect == art
            Box(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (selected) StudioAmberSoft else StudioSurfaceElevated)
                  .border(1.dp, if (selected) StudioAmber else StudioOutline, RoundedCornerShape(10.dp))
                  .clickable { onSelectArtEffect(art) }
                  .testTag("art_${art.name.lowercase()}")
                  .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
              Text(
                text = art.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) StudioAmber else StudioTextPrimary,
              )
            }
          }
        }
        if (effects.artEffect != PolishArtEffect.NONE) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (effects.artEffect != PolishArtEffect.GLITCH_RGB) {
              Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                StudioCatalog.paletteColors.take(5).forEach { argb ->
                  val sel = effects.artAccentColorArgb == argb
                  Box(
                    modifier =
                      Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else StudioOutline, CircleShape)
                        .clickable { onArtAccentColor(argb) },
                  )
                }
              }
            }
            Slider(
              value = effects.artIntensity,
              onValueChange = onArtIntensityChange,
              onValueChangeFinished = onCommitSlider,
              valueRange = 0.05f..1f,
              colors = SliderDefaults.colors(thumbColor = StudioTeal, activeTrackColor = StudioTeal),
              modifier = Modifier.weight(1f).testTag("art_intensity_slider"),
            )
            Text(
              text = "${(effects.artIntensity * 100).roundToInt()}%",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelSmall,
              color = StudioTeal,
            )
          }
        }
      }
    }
  }
}

@Composable
fun BackgroundCutoutPanel(
  cutout: BackgroundCutoutState,
  isSegmenting: Boolean,
  hasMask: Boolean,
  methodLabel: String?,
  onAutoRemove: () -> Unit,
  onSelectMode: (BackgroundMode) -> Unit,
  onSensitivityChange: (Float) -> Unit,
  onFeatherChange: (Float) -> Unit,
  onBlurRadiusChange: (Float) -> Unit,
  onCommitSlider: () -> Unit,
  onToggleInvert: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var tuningTab by remember { mutableIntStateOf(0) } // 0 = Sensitivitas, 1 = Halus Tepi, 2 = Radius Blur

  LaunchedEffect(cutout.mode) {
    if (cutout.mode == BackgroundMode.BOKEH_BLUR) {
      tuningTab = 2
    } else if (tuningTab == 2) {
      tuningTab = 0
    }
  }

  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
          onClick = onAutoRemove,
          enabled = !isSegmenting,
          colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.testTag("auto_remove_bg_button"),
        ) {
          if (isSegmenting) {
            CircularProgressIndicator(
              color = StudioObsidian,
              strokeWidth = 2.dp,
              modifier = Modifier.size(16.dp),
            )
          } else {
            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
          }
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (hasMask) "Hapus Latar" else "Deteksi & Hapus",
            style = MaterialTheme.typography.labelMedium,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(if (cutout.isActive && cutout.mode == BackgroundMode.BOKEH_BLUR) StudioTealSoft else StudioSurfaceElevated)
              .border(
                1.dp,
                if (cutout.isActive && cutout.mode == BackgroundMode.BOKEH_BLUR) StudioTeal else StudioOutline,
                RoundedCornerShape(10.dp),
              )
              .clickable(enabled = !isSegmenting) { onSelectMode(BackgroundMode.BOKEH_BLUR) }
              .testTag("quick_blur_bg_button")
              .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
          Icon(
            Icons.Rounded.BlurOn,
            contentDescription = "Blur latar belakang",
            tint = if (cutout.isActive && cutout.mode == BackgroundMode.BOKEH_BLUR) StudioTeal else StudioTextPrimary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(5.dp))
          Text(
            text = "Blur Latar",
            style = MaterialTheme.typography.labelMedium,
            color = if (cutout.isActive && cutout.mode == BackgroundMode.BOKEH_BLUR) StudioTeal else StudioTextPrimary,
          )
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (methodLabel != null) {
          Text(
            text = methodLabel,
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = StudioTeal,
            modifier =
              Modifier
                .background(StudioTealSoft, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 4.dp),
          )
        }
        FilledTonalIconButton(
          onClick = onToggleInvert,
          enabled = cutout.isActive,
          colors =
            IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = if (cutout.invertMask) StudioAmber else StudioSurfaceElevated,
              contentColor = if (cutout.invertMask) StudioObsidian else StudioTextPrimary,
            ),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("invert_mask_button"),
        ) {
          Icon(Icons.Rounded.SwapHoriz, contentDescription = "Balik masker subjek dan latar")
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      BackgroundMode.entries.forEach { mode ->
        val selected = (cutout.isActive && cutout.mode == mode) || (!cutout.isActive && mode == BackgroundMode.OFF)
        val dotColor =
          when (mode) {
            BackgroundMode.SOLID_WHITE -> Color.White
            BackgroundMode.SOLID_OBSIDIAN -> Color(0xFF111318)
            BackgroundMode.SOLID_AMBER -> StudioAmber
            BackgroundMode.SOLID_TEAL -> Color(0xFF0F766E)
            else -> null
          }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(if (selected) StudioAmberSoft else StudioSurfaceElevated)
              .border(1.dp, if (selected) StudioAmber else StudioOutline, RoundedCornerShape(10.dp))
              .clickable { onSelectMode(mode) }
              .testTag("bg_mode_${mode.name.lowercase()}")
              .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          if (dotColor != null) {
            Box(
              modifier =
                Modifier
                  .size(12.dp)
                  .background(dotColor, CircleShape)
                  .border(1.dp, StudioOutline, CircleShape),
            )
            Spacer(Modifier.width(6.dp))
          }
          Text(
            text = mode.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) StudioAmber else StudioTextPrimary,
          )
        }
      }
    }

    if (cutout.isActive) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (cutout.mode == BackgroundMode.BOKEH_BLUR) {
          FilterChip(
            selected = tuningTab == 2,
            onClick = { tuningTab = 2 },
            label = { Text("Blur", style = MaterialTheme.typography.labelSmall) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = StudioTealSoft,
                selectedLabelColor = StudioTeal,
              ),
            modifier = Modifier.testTag("cutout_blur_tab"),
          )
        }
        FilterChip(
          selected = tuningTab == 0,
          onClick = { tuningTab = 0 },
          label = { Text("Sensitif", style = MaterialTheme.typography.labelSmall) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioAmberSoft,
              selectedLabelColor = StudioAmber,
            ),
        )
        FilterChip(
          selected = tuningTab == 1,
          onClick = { tuningTab = 1 },
          label = { Text("Tepi", style = MaterialTheme.typography.labelSmall) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioAmberSoft,
              selectedLabelColor = StudioAmber,
            ),
        )

        val effectiveTab = if (tuningTab == 2 && cutout.mode != BackgroundMode.BOKEH_BLUR) 0 else tuningTab
        val value =
          when (effectiveTab) {
            2 -> cutout.blurRadius
            1 -> cutout.feather
            else -> cutout.sensitivity
          }
        val range =
          when (effectiveTab) {
            2 -> 2f..25f
            1 -> 0f..1f
            else -> 0.15f..0.85f
          }
        Slider(
          value = value,
          onValueChange = {
            when (effectiveTab) {
              2 -> onBlurRadiusChange(it)
              1 -> onFeatherChange(it)
              else -> onSensitivityChange(it)
            }
          },
          onValueChangeFinished = onCommitSlider,
          valueRange = range,
          colors =
            SliderDefaults.colors(
              thumbColor = if (effectiveTab == 2) StudioTeal else StudioAmber,
              activeTrackColor = if (effectiveTab == 2) StudioTeal else StudioAmber,
              inactiveTrackColor = StudioOutline,
            ),
          modifier = Modifier.weight(1f).testTag("cutout_tuning_slider"),
        )
        if (effectiveTab == 2) {
          Text(
            text = "${cutout.blurRadius.roundToInt()}",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = StudioTeal,
            modifier =
              Modifier
                .background(StudioSurfaceElevated, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
          )
        }
      }
    }
  }
}

@Composable
fun MotionBlurPanel(
  motionBlur: MotionBlurState,
  onSelectMode: (MotionBlurMode) -> Unit,
  onIntensityChange: (Float) -> Unit,
  onAngleChange: (Float) -> Unit,
  onAnglePreset: (Float) -> Unit,
  onCommitSlider: () -> Unit,
  onToggleBackgroundOnly: (Boolean) -> Unit,
  onReset: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MotionBlurMode.entries.forEach { mode ->
          val selected = motionBlur.mode == mode
          FilterChip(
            selected = selected,
            onClick = { onSelectMode(mode) },
            label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = StudioAmberSoft,
                selectedLabelColor = StudioAmber,
                containerColor = StudioSurfaceElevated,
                labelColor = StudioTextPrimary,
              ),
            modifier = Modifier.testTag("motion_mode_${mode.name.lowercase()}"),
          )
        }

        FilterChip(
          selected = motionBlur.backgroundOnly,
          onClick = { onToggleBackgroundOnly(!motionBlur.backgroundOnly) },
          leadingIcon = {
            Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
          },
          label = { Text("Latar Saja", style = MaterialTheme.typography.labelMedium) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioTealSoft,
              selectedLabelColor = StudioTeal,
              containerColor = StudioSurfaceElevated,
              labelColor = StudioTextPrimary,
            ),
          modifier = Modifier.testTag("motion_bg_only_chip"),
        )
      }

      IconButton(
        onClick = onReset,
        enabled = motionBlur.isActive || motionBlur.angleDegrees != 0f,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_motion_button"),
      ) {
        Icon(
          Icons.Rounded.Refresh,
          contentDescription = "Reset Motion Blur",
          tint = if (motionBlur.isActive) StudioAmber else StudioTextSecondary.copy(alpha = 0.4f),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Intensitas Gerak", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
          Text(
            text = "${motionBlur.intensity.roundToInt()}",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelMedium,
            color = if (motionBlur.isActive) StudioAmber else StudioTextSecondary,
            modifier =
              Modifier
                .background(StudioSurfaceElevated, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
          )
        }
        Slider(
          value = motionBlur.intensity,
          onValueChange = onIntensityChange,
          onValueChangeFinished = onCommitSlider,
          valueRange = 0f..100f,
          colors =
            SliderDefaults.colors(
              thumbColor = StudioAmber,
              activeTrackColor = StudioAmber,
              inactiveTrackColor = StudioOutline,
            ),
          modifier = Modifier.fillMaxWidth().testTag("motion_intensity_slider"),
        )

        if (motionBlur.mode == MotionBlurMode.LINEAR) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0f, 45f, 90f, 135f).forEach { deg ->
              val isNear = kotlin.math.abs(motionBlur.angleDegrees - deg) < 3f
              Box(
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isNear) StudioAmberSoft else StudioSurfaceElevated)
                    .border(1.dp, if (isNear) StudioAmber else StudioOutline, RoundedCornerShape(6.dp))
                    .clickable { onAnglePreset(deg) }
                    .testTag("motion_angle_${deg.roundToInt()}")
                    .padding(horizontal = 10.dp, vertical = 5.dp),
              ) {
                Text(
                  text = "${deg.roundToInt()}°",
                  fontFamily = JetBrainsMonoFamily,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (isNear) StudioAmber else StudioTextPrimary,
                )
              }
            }
          }
        }
      }

      if (motionBlur.mode == MotionBlurMode.LINEAR) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          AngleDial(
            angleDegrees = motionBlur.angleDegrees,
            onAngleChange = onAngleChange,
            onCommit = onCommitSlider,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = "${motionBlur.angleDegrees.roundToInt()}°",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = StudioAmber,
          )
        }
      }
    }
  }
}

@Composable
private fun AngleDial(
  angleDegrees: Float,
  onAngleChange: (Float) -> Unit,
  onCommit: () -> Unit,
) {
  Box(
    modifier =
      Modifier
        .size(60.dp)
        .clip(CircleShape)
        .background(StudioSurfaceElevated)
        .border(1.5.dp, StudioOutline, CircleShape)
        .pointerInput(Unit) {
          detectTapGestures { pos ->
            val cx = size.width / 2f
            val cy = size.height / 2f
            val deg = atan2(pos.y - cy, pos.x - cx) * (180f / PI.toFloat())
            onAngleChange(deg)
            onCommit()
          }
        }
        .pointerInput(Unit) {
          detectDragGestures(
            onDrag = { change, _ ->
              change.consume()
              val cx = size.width / 2f
              val cy = size.height / 2f
              val deg = atan2(change.position.y - cy, change.position.x - cx) * (180f / PI.toFloat())
              onAngleChange(deg)
            },
            onDragEnd = onCommit,
          )
        }
        .testTag("motion_angle_dial"),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val rad = angleDegrees * (PI.toFloat() / 180f)
      val r = size.minDimension * 0.34f
      val end = Offset(center.x + cos(rad) * r, center.y + sin(rad) * r)
      val opp = Offset(center.x - cos(rad) * r * 0.6f, center.y - sin(rad) * r * 0.6f)
      drawCircle(StudioOutline, radius = size.minDimension * 0.42f, style = Stroke(1.dp.toPx()))
      drawLine(StudioAmber, start = opp, end = end, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
      drawCircle(StudioAmber, radius = 4.dp.toPx(), center = end)
      drawCircle(StudioTextSecondary, radius = 2.5.dp.toPx(), center = center)
    }
  }
}

@Composable
fun FramePanel(
  frame: FrameState,
  onSelectStyle: (PhotoFrameStyle) -> Unit,
  onThicknessChange: (Float) -> Unit,
  onCommitThickness: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (frame.isActive) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Ketebalan",
          style = MaterialTheme.typography.labelMedium,
          color = StudioTextSecondary,
        )
        Slider(
          value = frame.thickness,
          onValueChange = onThicknessChange,
          onValueChangeFinished = onCommitThickness,
          valueRange = 0.1f..1f,
          colors =
            SliderDefaults.colors(
              thumbColor = StudioAmber,
              activeTrackColor = StudioAmber,
              inactiveTrackColor = StudioOutline,
            ),
          modifier = Modifier.weight(1f).testTag("frame_thickness_slider"),
        )
        Text(
          text = "${(frame.thickness * 100).roundToInt()}%",
          fontFamily = JetBrainsMonoFamily,
          style = MaterialTheme.typography.labelSmall,
          color = StudioAmber,
          modifier =
            Modifier
              .background(StudioSurfaceElevated, RoundedCornerShape(6.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      PhotoFrameStyle.entries.forEach { style ->
        val selected = frame.style == style
        val outerColor =
          when (style) {
            PhotoFrameStyle.MINIMAL_WHITE, PhotoFrameStyle.POLAROID -> Color(0xFFF8F7F4)
            PhotoFrameStyle.OBSIDIAN, PhotoFrameStyle.FILM_35MM, PhotoFrameStyle.GOLD_LINE ->
              Color(0xFF0E1015)
            PhotoFrameStyle.NONE -> StudioSurfaceElevated
          }
        val innerBorderColor =
          when (style) {
            PhotoFrameStyle.GOLD_LINE -> StudioAmber
            PhotoFrameStyle.FILM_35MM -> Color(0xFF3E4554)
            else -> StudioOutline
          }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier =
            Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(if (selected) StudioAmberSoft else StudioSurfaceElevated)
              .border(1.dp, if (selected) StudioAmber else StudioOutline, RoundedCornerShape(10.dp))
              .clickable { onSelectStyle(style) }
              .testTag("frame_style_${style.name.lowercase()}")
              .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(width = 36.dp, height = 42.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(outerColor)
                .border(1.dp, innerBorderColor, RoundedCornerShape(4.dp))
                .padding(
                  start = 5.dp,
                  end = 5.dp,
                  top = 5.dp,
                  bottom = if (style == PhotoFrameStyle.POLAROID) 12.dp else 5.dp,
                ),
          ) {
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .background(Color(0xFF353B48), RoundedCornerShape(2.dp)),
            )
          }
          Spacer(Modifier.height(5.dp))
          Text(
            text = style.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) StudioAmber else StudioTextPrimary,
          )
        }
      }
    }
  }
}

@Composable
fun CropTransformPanel(
  activePreset: AspectPreset,
  onSelectPreset: (AspectPreset) -> Unit,
  onRotateLeft: () -> Unit,
  onRotateRight: () -> Unit,
  onFlipH: () -> Unit,
  onFlipV: () -> Unit,
  onApplyCrop: () -> Unit,
  onResetTransform: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AspectPreset.entries.forEach { preset ->
        val isSelected = preset == activePreset
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(if (isSelected) StudioAmberSoft else StudioSurfaceElevated)
              .border(
                1.dp,
                if (isSelected) StudioAmber else StudioOutline,
                RoundedCornerShape(8.dp),
              )
              .clickable { onSelectPreset(preset) }
              .testTag("aspect_${preset.name.lowercase()}")
              .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
          Text(
            text = preset.label,
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) StudioAmber else StudioTextPrimary,
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FilledTonalIconButton(
          onClick = onRotateLeft,
          colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("rotate_left_button"),
        ) {
          Icon(Icons.AutoMirrored.Rounded.RotateLeft, contentDescription = "Putar 90 derajat ke kiri")
        }
        FilledTonalIconButton(
          onClick = onRotateRight,
          colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("rotate_right_button"),
        ) {
          Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Putar 90 derajat ke kanan")
        }
        FilledTonalIconButton(
          onClick = onFlipH,
          colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("flip_h_button"),
        ) {
          Icon(Icons.Rounded.Flip, contentDescription = "Balik horizontal")
        }
        FilledTonalIconButton(
          onClick = onFlipV,
          colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("flip_v_button"),
        ) {
          Icon(
            Icons.Rounded.Flip,
            contentDescription = "Balik vertikal",
            modifier = Modifier.rotate(90f),
          )
        }
        FilledTonalIconButton(
          onClick = onResetTransform,
          colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_crop_button"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = "Reset potongan dan rotasi")
        }
      }

      Button(
        onClick = onApplyCrop,
        colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = Modifier.testTag("apply_crop_button"),
      ) {
        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Terapkan", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
fun DrawPanel(
  selectedColorArgb: Long,
  brushSizeFraction: Float,
  isEraser: Boolean,
  hasStrokes: Boolean,
  onSelectColor: (Long) -> Unit,
  onBrushSizeChange: (Float) -> Unit,
  onToggleEraser: (Boolean) -> Unit,
  onClearStrokes: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(32.dp)
            .background(StudioSurfaceElevated, CircleShape)
            .border(1.dp, StudioOutline, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        val dotSize = (6f + (brushSizeFraction / 0.06f) * 18f).dp
        Box(
          modifier =
            Modifier
              .size(dotSize)
              .background(if (isEraser) StudioTextSecondary else Color(selectedColorArgb), CircleShape),
        )
      }

      Slider(
        value = brushSizeFraction,
        onValueChange = onBrushSizeChange,
        valueRange = 0.005f..0.055f,
        colors =
          SliderDefaults.colors(
            thumbColor = StudioAmber,
            activeTrackColor = StudioAmber,
            inactiveTrackColor = StudioOutline,
          ),
        modifier = Modifier.weight(1f).testTag("brush_size_slider"),
      )

      FilledTonalIconButton(
        onClick = { onToggleEraser(!isEraser) },
        colors =
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (isEraser) StudioAmber else StudioSurfaceElevated,
            contentColor = if (isEraser) StudioObsidian else StudioTextPrimary,
          ),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("eraser_toggle_button"),
      ) {
        Icon(Icons.Rounded.AutoFixOff, contentDescription = "Penghapus goresan")
      }

      FilledTonalIconButton(
        onClick = onClearStrokes,
        enabled = hasStrokes,
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_strokes_button"),
      ) {
        Icon(Icons.Rounded.CleaningServices, contentDescription = "Bersihkan semua coretan")
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      StudioCatalog.paletteColors.forEach { argb ->
        val isSelected = !isEraser && argb == selectedColorArgb
        Box(
          modifier =
            Modifier
              .size(36.dp)
              .clip(CircleShape)
              .background(Color(argb))
              .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = if (isSelected) StudioAmber else StudioOutline,
                shape = CircleShape,
              )
              .clickable { onSelectColor(argb) }
              .testTag("draw_color_${argb.toString(16)}"),
        )
      }
    }
  }
}

@Composable
fun StickerPanel(
  activeCategory: StickerCategory,
  customStickers: List<CustomStickerItem>,
  customStickerBitmaps: Map<String, Bitmap>,
  isImportingSticker: Boolean,
  autoCutoutOnImport: Boolean,
  selectedSticker: StickerOverlay?,
  onSelectCategory: (StickerCategory) -> Unit,
  onToggleAutoCutout: (Boolean) -> Unit,
  onImportCustomSticker: () -> Unit,
  onAddCustomSticker: (CustomStickerItem) -> Unit,
  onDeleteCustomSticker: (CustomStickerItem) -> Unit,
  onAddSymbolSticker: (String) -> Unit,
  onScaleSelected: (Float) -> Unit,
  onRotateSelected: (Float) -> Unit,
  onOpacitySelected: (Float) -> Unit,
  onFlipSelected: () -> Unit,
  onCommitTransform: () -> Unit,
  onDeleteSelected: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var stickerPropTab by remember { mutableIntStateOf(0) } // 0=Ukuran, 1=Rotasi, 2=Opasitas

  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Category tabs
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      StickerCategory.entries.forEach { cat ->
        val selected = cat == activeCategory
        FilterChip(
          selected = selected,
          onClick = { onSelectCategory(cat) },
          label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioAmberSoft,
              selectedLabelColor = StudioAmber,
              containerColor = StudioSurfaceElevated,
              labelColor = StudioTextPrimary,
            ),
          modifier = Modifier.testTag("sticker_cat_${cat.name.lowercase()}"),
        )
      }
    }

    if (selectedSticker != null) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf("Ukuran", "Putar", "Opasitas").forEachIndexed { idx, label ->
          FilterChip(
            selected = stickerPropTab == idx,
            onClick = { stickerPropTab = idx },
            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = StudioTealSoft,
                selectedLabelColor = StudioTeal,
              ),
          )
        }

        val value =
          when (stickerPropTab) {
            1 -> selectedSticker.rotationDeg
            2 -> selectedSticker.opacity
            else -> selectedSticker.scale
          }
        val range =
          when (stickerPropTab) {
            1 -> -180f..180f
            2 -> 0.2f..1f
            else -> 0.4f..2.8f
          }
        Slider(
          value = value,
          onValueChange = {
            when (stickerPropTab) {
              1 -> onRotateSelected(it)
              2 -> onOpacitySelected(it)
              else -> onScaleSelected(it)
            }
          },
          onValueChangeFinished = onCommitTransform,
          valueRange = range,
          colors = SliderDefaults.colors(thumbColor = StudioTeal, activeTrackColor = StudioTeal),
          modifier = Modifier.weight(1f).testTag("sticker_prop_slider"),
        )

        FilledTonalIconButton(
          onClick = onFlipSelected,
          colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("flip_sticker_button"),
        ) {
          Icon(Icons.Rounded.Flip, contentDescription = "Balik stiker horizontal")
        }

        FilledTonalIconButton(
          onClick = onDeleteSelected,
          colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_sticker_button"),
        ) {
          Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus stiker terpilih")
        }
      }
    }

    if (activeCategory == StickerCategory.CUSTOM) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onImportCustomSticker,
          enabled = !isImportingSticker,
          colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
          modifier = Modifier.testTag("import_custom_sticker_button"),
        ) {
          if (isImportingSticker) {
            CircularProgressIndicator(color = StudioObsidian, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
          } else {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
          }
          Spacer(Modifier.width(6.dp))
          Text("Impor Lokal", style = MaterialTheme.typography.labelMedium)
        }

        FilterChip(
          selected = autoCutoutOnImport,
          onClick = { onToggleAutoCutout(!autoCutoutOnImport) },
          leadingIcon = {
            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
          },
          label = { Text("Potong Latar", style = MaterialTheme.typography.labelSmall) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = StudioTealSoft,
              selectedLabelColor = StudioTeal,
              containerColor = StudioSurfaceElevated,
              labelColor = StudioTextSecondary,
            ),
          modifier = Modifier.testTag("auto_cutout_sticker_chip"),
        )
      }

      if (customStickers.isEmpty()) {
        Text(
          text = "Belum ada stiker kustom. Pilih gambar/PNG dari penyimpanan lokal untuk dijadikan stiker!",
          style = MaterialTheme.typography.bodyMedium,
          color = StudioTextSecondary,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      } else {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(customStickers, key = { it.id }) { item ->
            val bmp = customStickerBitmaps[item.filePath]
            Box(
              modifier =
                Modifier
                  .size(64.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(StudioSurfaceElevated)
                  .border(1.dp, StudioOutline, RoundedCornerShape(10.dp))
                  .clickable { onAddCustomSticker(item) }
                  .testTag("custom_sticker_${item.id}"),
            ) {
              if (bmp != null) {
                val img = remember(bmp) { bmp.asImageBitmap() }
                Image(
                  bitmap = img,
                  contentDescription = "Stiker kustom tersimpan",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.fillMaxSize().padding(6.dp),
                )
              }
              Box(
                modifier =
                  Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(StudioObsidian.copy(alpha = 0.8f))
                    .clickable { onDeleteCustomSticker(item) },
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Hapus stiker kustom",
                  tint = StudioTextSecondary,
                  modifier = Modifier.size(12.dp),
                )
              }
            }
          }
        }
      }
    } else {
      val itemsForCat = remember(activeCategory) { StudioCatalog.stickersFor(activeCategory) }
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        itemsForCat.forEach { (symbol, label) ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioOutline, RoundedCornerShape(10.dp))
                .clickable { onAddSymbolSticker(symbol) }
                .testTag("add_stamp_$label")
                .padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Text(
              text = symbol,
              color = StudioAmber,
              fontFamily = if (activeCategory == StickerCategory.BADGE) JetBrainsMonoFamily else null,
              fontWeight = FontWeight.Bold,
              style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium,
              color = StudioTextPrimary,
            )
          }
        }
      }
    }
  }
}

@Composable
fun TextStickerPanel(
  selectedText: TextOverlay?,
  selectedStickerScale: Float?,
  onAddText: () -> Unit,
  onEditSelectedText: (TextOverlay) -> Unit,
  onSelectFont: (TextFontStyle) -> Unit,
  onSelectBoxStyle: (TextBoxStyle) -> Unit,
  onScaleSelected: (Float) -> Unit,
  onCommitScale: () -> Unit,
  onDeleteSelected: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeScale = selectedText?.scale ?: selectedStickerScale

  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Button(
        onClick = onAddText,
        colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = Modifier.testTag("add_text_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Tambah Teks", style = MaterialTheme.typography.labelMedium)
      }

      if (activeScale != null) {
        Slider(
          value = activeScale,
          onValueChange = onScaleSelected,
          onValueChangeFinished = onCommitScale,
          valueRange = 0.6f..2.2f,
          colors =
            SliderDefaults.colors(
              thumbColor = StudioTeal,
              activeTrackColor = StudioTeal,
              inactiveTrackColor = StudioOutline,
            ),
          modifier = Modifier.weight(1f).testTag("overlay_scale_slider"),
        )
        if (selectedText != null) {
          FilledTonalIconButton(
            onClick = { onEditSelectedText(selectedText) },
            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_text_button"),
          ) {
            Icon(Icons.Rounded.Edit, contentDescription = "Ubah teks terpilih")
          }
        }
        FilledTonalIconButton(
          onClick = onDeleteSelected,
          colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StudioSurfaceElevated),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_overlay_button"),
        ) {
          Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus elemen terpilih")
        }
      } else {
        Text(
          text = "Ketuk Tambah Teks lalu seret posisinya di atas foto",
          style = MaterialTheme.typography.bodyMedium,
          color = StudioTextSecondary,
          modifier = Modifier.weight(1f),
        )
      }
    }

    if (selectedText != null) {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TextFontStyle.entries.forEach { font ->
          val selected = selectedText.fontStyle == font
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) StudioAmberSoft else StudioSurfaceElevated)
                .border(1.dp, if (selected) StudioAmber else StudioOutline, RoundedCornerShape(8.dp))
                .clickable { onSelectFont(font) }
                .testTag("quick_font_${font.name.lowercase()}")
                .padding(horizontal = 12.dp, vertical = 7.dp),
          ) {
            Text(
              text = font.label,
              fontFamily = font.composeFamily,
              fontWeight = FontWeight.Bold,
              style = MaterialTheme.typography.labelMedium,
              color = if (selected) StudioAmber else StudioTextPrimary,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TextBoxStyle.entries.forEach { box ->
          val selected = selectedText.boxStyle == box
          FilterChip(
            selected = selected,
            onClick = { onSelectBoxStyle(box) },
            label = { Text(box.label, style = MaterialTheme.typography.labelSmall) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = StudioTealSoft,
                selectedLabelColor = StudioTeal,
                containerColor = StudioSurfaceElevated,
                labelColor = StudioTextPrimary,
              ),
            modifier = Modifier.testTag("quick_box_${box.name.lowercase()}"),
          )
        }
      }
    }
  }
}
