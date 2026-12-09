package com.example.editor.ui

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.editor.ai.AiAdvisorUiState
import com.example.editor.ai.AiEditRecipe
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberSoft
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.StudioTealSoft
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlin.math.roundToInt

private val AiPresetGoals = listOf(
  "Otomatis Terbaik",
  "Sinematik Hangat",
  "Potret Cerah",
  "Moody Dramatis",
  "Vintage Film",
  "Minimalis Bersih",
)

@Composable
fun AiStudioPanel(
  promptInput: String,
  aiState: AiAdvisorUiState,
  onPromptChange: (String) -> Unit,
  onAnalyze: (String?) -> Unit,
  onApplyRecipe: (AiEditRecipe) -> Unit,
  onApplyCaption: (AiEditRecipe) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isBusy = aiState is AiAdvisorUiState.Loading || aiState is AiAdvisorUiState.Streaming

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(max = 260.dp)
        .verticalScroll(rememberScrollState())
        .padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Quick style goal chips
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AiPresetGoals.forEach { preset ->
        val selected = promptInput.equals(preset, ignoreCase = true)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(if (selected) StudioAmberSoft else StudioSurfaceElevated)
              .border(
                width = 1.dp,
                color = if (selected) StudioAmber else StudioOutline,
                shape = RoundedCornerShape(10.dp),
              )
              .clickable(enabled = !isBusy) { onAnalyze(preset) }
              .testTag("ai_preset_${preset.lowercase().replace(' ', '_')}")
              .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = if (selected) StudioAmber else StudioTeal,
            modifier = Modifier.size(14.dp),
          )
          Spacer(Modifier.width(5.dp))
          Text(
            text = preset,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) StudioAmber else StudioTextPrimary,
          )
        }
      }
    }

    // Prompt input + Analyze trigger
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = promptInput,
        onValueChange = onPromptChange,
        enabled = !isBusy,
        singleLine = true,
        placeholder = {
          Text(
            text = "Minta gaya ke Gemini (mis. senja hangat)…",
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
          )
        },
        textStyle = MaterialTheme.typography.bodySmall.copy(color = StudioTextPrimary),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = StudioAmber,
            unfocusedBorderColor = StudioOutline,
            focusedContainerColor = StudioSurfaceElevated,
            unfocusedContainerColor = StudioSurfaceElevated,
            cursorColor = StudioAmber,
          ),
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (!isBusy) onAnalyze(null) }),
        modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
      )

      Button(
        onClick = { onAnalyze(null) },
        enabled = !isBusy,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = StudioAmber,
            contentColor = StudioObsidian,
          ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_analyze_button"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            color = StudioObsidian,
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Send,
            contentDescription = "Analisis foto dengan Gemini AI",
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    // Result / Status / Error region
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
      when (aiState) {
        AiAdvisorUiState.Idle -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioOutline, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = StudioTeal,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = "Pilih preset atau ketik arahan agar Gemini menganalisis cahaya & warna foto ini.",
              style = MaterialTheme.typography.bodySmall,
              color = StudioTextSecondary,
            )
          }
        }

        is AiAdvisorUiState.Loading,
        is AiAdvisorUiState.Streaming -> {
          val statusText =
            when (aiState) {
              is AiAdvisorUiState.Loading -> "Menganalisis foto untuk \"${aiState.promptLabel}\"…"
              is AiAdvisorUiState.Streaming ->
                "Menyusun resep \"${aiState.promptLabel}\" (${aiState.partialChars} karakter)…"
              else -> ""
            }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioTealSoft)
                .border(1.dp, StudioTeal.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("ai_loading_card"),
          ) {
            CircularProgressIndicator(
              color = StudioTeal,
              strokeWidth = 2.5.dp,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = statusText,
              style = MaterialTheme.typography.labelMedium,
              color = StudioTextPrimary,
            )
          }
        }

        is AiAdvisorUiState.Success -> {
          val recipe = aiState.recipe
          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(12.dp)
                .testTag("ai_result_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = recipe.styleTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = StudioAmber,
              )
              Text(
                text = "${recipe.filter.label} ${(recipe.filterIntensity * 100).roundToInt()}%",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = StudioTeal,
                modifier =
                  Modifier
                    .background(StudioTealSoft, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
              )
            }

            Text(
              text = recipe.analysisSummary,
              style = MaterialTheme.typography.bodySmall,
              color = StudioTextPrimary,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = { onApplyRecipe(recipe) },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = StudioAmber,
                    contentColor = StudioObsidian,
                  ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier =
                  Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_apply_recipe_button"),
              ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Terapkan Editan", style = MaterialTheme.typography.labelMedium)
              }

              FilledTonalButton(
                onClick = { onApplyCaption(recipe) },
                colors =
                  ButtonDefaults.filledTonalButtonColors(
                    containerColor = StudioTealSoft,
                    contentColor = StudioTeal,
                  ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier =
                  Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_apply_caption_button"),
              ) {
                Icon(Icons.Rounded.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Pasang Caption", style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }

        is AiAdvisorUiState.Error -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioCoral.copy(alpha = 0.14f))
                .border(1.dp, StudioCoral.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                .padding(10.dp)
                .testTag("ai_error_card"),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = "Kesalahan AI",
              tint = StudioCoral,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = aiState.message,
              style = MaterialTheme.typography.bodySmall,
              color = StudioTextPrimary,
              modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
              onClick = { onAnalyze(null) },
              colors =
                ButtonDefaults.filledTonalButtonColors(
                  containerColor = StudioCoral.copy(alpha = 0.25f),
                  contentColor = StudioTextPrimary,
                ),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_retry_button"),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Coba Lagi", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
    }
  }
}
