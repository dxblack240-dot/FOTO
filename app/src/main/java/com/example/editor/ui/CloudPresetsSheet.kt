package com.example.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.cloud.CloudPresetsUiState
import com.example.cloud.StudioPreset
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberSoft
import com.example.ui.theme.StudioCoral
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
fun CloudPresetsSheet(
  userDisplayName: String,
  userEmail: String?,
  presetsState: CloudPresetsUiState,
  isSaving: Boolean,
  onDismiss: () -> Unit,
  onSavePreset: (String) -> Unit,
  onApplyPreset: (StudioPreset) -> Unit,
  onRenamePreset: (StudioPreset, String) -> Unit,
  onDeletePreset: (StudioPreset) -> Unit,
  onSignOut: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var newPresetTitle by remember { mutableStateOf("") }
  var renamingPreset by remember { mutableStateOf<StudioPreset?>(null) }
  var renameText by remember { mutableStateOf("") }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = StudioSurface,
    contentColor = StudioTextPrimary,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Account Header + Sign Out
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(StudioTealSoft),
          ) {
            Icon(
              imageVector = Icons.Rounded.CloudDone,
              contentDescription = null,
              tint = StudioTeal,
              modifier = Modifier.size(20.dp),
            )
          }
          Column {
            Text(
              text = userDisplayName.ifBlank { "Studio Cloud" },
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = StudioTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (!userEmail.isNullOrBlank()) {
              Text(
                text = userEmail,
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        OutlinedButton(
          onClick = onSignOut,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("sign_out_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Logout,
            contentDescription = "Keluar akun",
            tint = StudioCoral,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text("Sign Out", style = MaterialTheme.typography.labelMedium, color = StudioCoral)
        }
      }

      HorizontalDivider(color = StudioOutline)

      // Save current edits as a cloud preset
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Simpan Editan Saat Ini ke Cloud",
          style = MaterialTheme.typography.labelLarge,
          color = StudioTextPrimary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = newPresetTitle,
            onValueChange = { if (it.length <= 60) newPresetTitle = it },
            singleLine = true,
            enabled = !isSaving,
            placeholder = {
              Text(
                text = "Nama preset (mis. Senja Sinema)…",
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
              ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("preset_title_input"),
          )

          Button(
            onClick = {
              val title = newPresetTitle.trim()
              if (title.isNotEmpty()) {
                onSavePreset(title)
                newPresetTitle = ""
              }
            },
            enabled = !isSaving && newPresetTitle.isNotBlank(),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = StudioAmber,
                contentColor = StudioObsidian,
              ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("save_preset_button"),
          ) {
            if (isSaving) {
              CircularProgressIndicator(
                color = StudioObsidian,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.BookmarkAdd,
                contentDescription = "Simpan preset ke cloud",
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      Text(
        text = "Preset Cloud Saya",
        style = MaterialTheme.typography.labelLarge,
        color = StudioTextPrimary,
      )

      when (presetsState) {
        CloudPresetsUiState.Loading -> {
          Box(
            modifier = Modifier.fillMaxWidth().height(120.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(color = StudioAmber)
          }
        }

        is CloudPresetsUiState.Error -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioCoral.copy(alpha = 0.14f))
                .border(1.dp, StudioCoral.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .padding(12.dp),
          ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StudioCoral)
            Text(
              text = presetsState.message,
              style = MaterialTheme.typography.bodySmall,
              color = StudioTextPrimary,
            )
          }
        }

        is CloudPresetsUiState.Success -> {
          if (presetsState.presets.isEmpty()) {
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(StudioSurfaceElevated)
                  .border(1.dp, StudioOutline, RoundedCornerShape(12.dp))
                  .padding(18.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Belum ada preset cloud. Edit foto lalu simpan racikan Anda di atas.",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
              )
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(presetsState.presets, key = { it.id }) { preset ->
                val filter = preset.resolvedFilter()
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(12.dp))
                      .background(StudioSurfaceElevated)
                      .border(1.dp, StudioOutline, RoundedCornerShape(12.dp))
                      .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = preset.title,
                      style = MaterialTheme.typography.titleSmall,
                      color = StudioTextPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                      text = "Filter ${filter.label} ${(preset.filterIntensity * 100).roundToInt()}%",
                      fontFamily = JetBrainsMonoFamily,
                      style = MaterialTheme.typography.labelSmall,
                      color = StudioTeal,
                    )
                  }

                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    FilledTonalButton(
                      onClick = { onApplyPreset(preset) },
                      colors =
                        ButtonDefaults.filledTonalButtonColors(
                          containerColor = StudioAmberSoft,
                          contentColor = StudioAmber,
                        ),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      modifier =
                        Modifier
                          .minimumInteractiveComponentSize()
                          .testTag("apply_preset_${preset.id}"),
                    ) {
                      Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("Pakai", style = MaterialTheme.typography.labelSmall)
                    }

                    IconButton(
                      onClick = {
                        renamingPreset = preset
                        renameText = preset.title
                      },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Ganti nama preset",
                        tint = StudioTextSecondary,
                        modifier = Modifier.size(18.dp),
                      )
                    }

                    IconButton(
                      onClick = { onDeletePreset(preset) },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus preset",
                        tint = StudioCoral,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(6.dp))
    }
  }

  val targetRename = renamingPreset
  if (targetRename != null) {
    AlertDialog(
      onDismissRequest = { renamingPreset = null },
      containerColor = StudioSurface,
      title = { Text("Ganti Nama Preset", color = StudioTextPrimary) },
      text = {
        OutlinedTextField(
          value = renameText,
          onValueChange = { if (it.length <= 60) renameText = it },
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = StudioAmber,
              unfocusedBorderColor = StudioOutline,
              focusedTextColor = StudioTextPrimary,
              unfocusedTextColor = StudioTextPrimary,
            ),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            val clean = renameText.trim()
            if (clean.isNotEmpty()) {
              onRenamePreset(targetRename, clean)
            }
            renamingPreset = null
          },
        ) {
          Text("Simpan", color = StudioAmber)
        }
      },
      dismissButton = {
        TextButton(onClick = { renamingPreset = null }) {
          Text("Batal", color = StudioTextSecondary)
        }
      },
    )
  }
}
