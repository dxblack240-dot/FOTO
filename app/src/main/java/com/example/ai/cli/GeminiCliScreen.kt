package com.example.ai.cli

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.bridge.StudioEditAction
import com.example.ai.bridge.StudioTargetMedia
import com.example.editor.viewmodel.PhotoEditorUiState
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
import com.example.video.model.StudioWorkspaceMode
import com.example.video.ui.StudioWorkspaceSwitcher
import com.example.video.viewmodel.VideoEditorUiState
import kotlinx.coroutines.launch

private val CliQuickCommands = listOf(
  "/help",
  "/inspect",
  "/status",
  "/opuscar ukiyoe 0.85",
  "/opuscar cel_anime 0.9",
  "/filter cinema_teal",
  "/do buat look film hangat",
  "/reset",
)

private val TerminalBackground = Color(0xFF070A10)
private val TerminalGreen = Color(0xFF34D399)

@Composable
fun GeminiCliScreen(
  viewModel: GeminiCliViewModel,
  photoStateProvider: () -> PhotoEditorUiState,
  videoStateProvider: () -> VideoEditorUiState?,
  onExecuteAction: (StudioEditAction) -> String,
  onSwitchMode: (StudioWorkspaceMode) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val listState = rememberLazyListState()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  LaunchedEffect(uiState.lines.size, uiState.pendingChars) {
    if (uiState.lines.isNotEmpty()) {
      listState.animateScrollToItem(uiState.lines.lastIndex)
    }
  }

  val executeAndNotify: (StudioEditAction) -> String = { action ->
    val message = onExecuteAction(action)
    scope.launch { snackbarHostState.showSnackbar(message) }
    message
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
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .statusBarsPadding()
          .navigationBarsPadding()
          .imePadding(),
    ) {
      // Top Studio Bar + Mode Switcher
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(StudioSurface)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        StudioWorkspaceSwitcher(
          activeMode = StudioWorkspaceMode.GEMINI_CLI,
          onSelectMode = onSwitchMode,
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(StudioTealSoft)
                .border(1.dp, StudioTeal.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
          ) {
            Text(
              text = uiState.activeModelLabel,
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelSmall,
              color = StudioTeal,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          IconButton(
            onClick = {
              viewModel.submitCommand(
                commandOverride = "/clear",
                photoStateProvider = photoStateProvider,
                videoStateProvider = videoStateProvider,
                onExecuteAction = executeAndNotify,
              )
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("cli_clear_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteSweep,
              contentDescription = "Bersihkan terminal CLI",
              tint = StudioTextSecondary,
            )
          }
        }
      }

      // Context Control Bar
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioOutline)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Terminal,
          contentDescription = null,
          tint = TerminalGreen,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "Target:",
          style = MaterialTheme.typography.labelSmall,
          color = StudioTextSecondary,
        )

        StudioTargetMedia.entries.forEach { target ->
          val selected = target == uiState.targetMedia
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) StudioAmberSoft else StudioSurface)
                .border(
                  1.dp,
                  if (selected) StudioAmber else StudioOutline,
                  RoundedCornerShape(8.dp),
                )
                .clickable { viewModel.setTargetMedia(target) }
                .minimumInteractiveComponentSize()
                .testTag("cli_target_${target.name.lowercase()}")
                .padding(horizontal = 10.dp, vertical = 5.dp),
          ) {
            Text(
              text = target.label,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              color = if (selected) StudioAmber else StudioTextPrimary,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(if (uiState.attachVisualFrame) StudioTealSoft else StudioSurface)
              .border(
                1.dp,
                if (uiState.attachVisualFrame) StudioTeal else StudioOutline,
                RoundedCornerShape(8.dp),
              )
              .clickable(onClick = viewModel::toggleAttachVisualFrame)
              .minimumInteractiveComponentSize()
              .testTag("cli_toggle_visual")
              .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
          Icon(
            imageVector =
              if (uiState.attachVisualFrame) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
            contentDescription = "Lampirkan frame visual ke Gemini CLI",
            tint = if (uiState.attachVisualFrame) StudioTeal else StudioTextSecondary,
            modifier = Modifier.size(14.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = if (uiState.attachVisualFrame) "Visi Aktif" else "Teks Saja",
            style = MaterialTheme.typography.labelSmall,
            color = if (uiState.attachVisualFrame) StudioTeal else StudioTextSecondary,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(if (uiState.autoExecuteAiActions) StudioAmberSoft else StudioSurface)
              .border(
                1.dp,
                if (uiState.autoExecuteAiActions) StudioAmber else StudioOutline,
                RoundedCornerShape(8.dp),
              )
              .clickable(onClick = viewModel::toggleAutoExecute)
              .minimumInteractiveComponentSize()
              .testTag("cli_toggle_auto_exec")
              .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = "Auto eksekusi perintah AI",
            tint = if (uiState.autoExecuteAiActions) StudioAmber else StudioTextSecondary,
            modifier = Modifier.size(14.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = if (uiState.autoExecuteAiActions) "Auto-Exec ON" else "Konfirmasi Aksi",
            style = MaterialTheme.typography.labelSmall,
            color = if (uiState.autoExecuteAiActions) StudioAmber else StudioTextSecondary,
          )
        }
      }

      // Scrollable Terminal Output Buffer
      LazyColumn(
        state = listState,
        modifier =
          Modifier
            .weight(1f)
            .fillMaxWidth()
            .background(TerminalBackground)
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(uiState.lines, key = { it.id }) { line ->
          CliTerminalLineCard(
            line = line,
            onApplyAction = {
              viewModel.applyLineAction(line.id, executeAndNotify)
            },
          )
        }
      }

      HorizontalDivider(color = StudioOutline)

      // Quick Slash Commands Strip
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(StudioSurface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CliQuickCommands.forEach { cmd ->
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioOutline, RoundedCornerShape(8.dp))
                .clickable(enabled = !uiState.isRunning) {
                  if (cmd.startsWith("/do ")) {
                    viewModel.updateInput(cmd)
                  } else {
                    viewModel.submitCommand(
                      commandOverride = cmd,
                      photoStateProvider = photoStateProvider,
                      videoStateProvider = videoStateProvider,
                      onExecuteAction = executeAndNotify,
                    )
                  }
                }
                .padding(horizontal = 9.dp, vertical = 6.dp),
          ) {
            Text(
              text = cmd,
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.labelSmall,
              color = TerminalGreen,
            )
          }
        }
      }

      // REPL Input Bar
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(StudioSurface)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        IconButton(
          onClick = viewModel::navigateHistoryUp,
          enabled = uiState.commandHistory.isNotEmpty(),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("cli_history_up"),
        ) {
          Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = "Perintah sebelumnya",
            tint = if (uiState.commandHistory.isNotEmpty()) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
          )
        }

        IconButton(
          onClick = viewModel::navigateHistoryDown,
          enabled = uiState.historyCursor >= 0,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("cli_history_down"),
        ) {
          Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = "Perintah berikutnya",
            tint = if (uiState.historyCursor >= 0) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
          )
        }

        OutlinedTextField(
          value = uiState.inputText,
          onValueChange = viewModel::updateInput,
          enabled = !uiState.isRunning,
          singleLine = true,
          placeholder = {
            Text(
              text = "Ketik /command atau instruksi AI…",
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.bodySmall,
              color = StudioTextSecondary,
            )
          },
          prefix = {
            Text(
              text = "$ ",
              fontFamily = JetBrainsMonoFamily,
              fontWeight = FontWeight.Bold,
              style = MaterialTheme.typography.bodySmall,
              color = TerminalGreen,
            )
          },
          textStyle =
            MaterialTheme.typography.bodySmall.copy(
              fontFamily = JetBrainsMonoFamily,
              color = StudioTextPrimary,
            ),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = TerminalGreen,
              unfocusedBorderColor = StudioOutline,
              focusedContainerColor = TerminalBackground,
              unfocusedContainerColor = TerminalBackground,
              cursorColor = TerminalGreen,
            ),
          shape = RoundedCornerShape(10.dp),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions =
            KeyboardActions(
              onSend = {
                if (!uiState.isRunning) {
                  viewModel.submitCommand(
                    photoStateProvider = photoStateProvider,
                    videoStateProvider = videoStateProvider,
                    onExecuteAction = executeAndNotify,
                  )
                }
              },
            ),
          modifier = Modifier.weight(1f).testTag("cli_input_field"),
        )

        if (uiState.isRunning) {
          Button(
            onClick = viewModel::cancelCurrentRun,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = StudioCoral,
                contentColor = Color.White,
              ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("cli_stop_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Stop,
              contentDescription = "Hentikan eksekusi CLI",
              modifier = Modifier.size(18.dp),
            )
          }
        } else {
          Button(
            onClick = {
              viewModel.submitCommand(
                photoStateProvider = photoStateProvider,
                videoStateProvider = videoStateProvider,
                onExecuteAction = executeAndNotify,
              )
            },
            enabled = uiState.inputText.isNotBlank(),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = TerminalGreen,
                contentColor = StudioObsidian,
              ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("cli_run_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = "Jalankan perintah CLI",
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CliTerminalLineCard(
  line: CliTerminalLine,
  onApplyAction: () -> Unit,
) {
  val accent =
    when (line.kind) {
      CliLineKind.COMMAND -> StudioAmber
      CliLineKind.SYSTEM -> StudioTextSecondary
      CliLineKind.TOOL -> StudioTeal
      CliLineKind.ASSISTANT -> TerminalGreen
      CliLineKind.SUCCESS -> TerminalGreen
      CliLineKind.ERROR -> StudioCoral
    }

  val containerColor =
    when (line.kind) {
      CliLineKind.COMMAND -> StudioSurfaceElevated.copy(alpha = 0.85f)
      CliLineKind.ERROR -> StudioCoral.copy(alpha = 0.12f)
      CliLineKind.SUCCESS -> TerminalGreen.copy(alpha = 0.10f)
      else -> StudioSurface.copy(alpha = 0.65f)
    }

  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(containerColor)
        .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
        .padding(horizontal = 10.dp, vertical = 8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(7.dp)
              .clip(CircleShape)
              .background(accent),
        )
        Text(
          text = line.prefix,
          fontFamily = JetBrainsMonoFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 11.sp,
          color = accent,
        )
        if (!line.modelBadge.isNullOrBlank()) {
          Text(
            text = "[${line.modelBadge}]",
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            color = StudioTeal,
          )
        }
      }
      Text(
        text = line.timestamp,
        fontFamily = JetBrainsMonoFamily,
        fontSize = 10.sp,
        color = StudioTextSecondary,
      )
    }

    Text(
      text = line.text,
      fontFamily = JetBrainsMonoFamily,
      fontSize = 12.sp,
      lineHeight = 18.sp,
      color = StudioTextPrimary,
    )

    val action = line.action
    if (action != null) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (line.actionApplied) TerminalGreen.copy(alpha = 0.14f) else StudioAmberSoft)
            .border(
              1.dp,
              if (line.actionApplied) TerminalGreen else StudioAmber,
              RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Aksi ${action.target.label}: ${action.summary}",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextPrimary,
          )
        }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = onApplyAction,
          enabled = !line.actionApplied,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = if (line.actionApplied) TerminalGreen else StudioAmber,
              contentColor = StudioObsidian,
            ),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = if (line.actionApplied) Icons.Rounded.Check else Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = if (line.actionApplied) "Aktif" else "Jalankan",
            style = MaterialTheme.typography.labelSmall,
          )
        }
      }
    }
  }
}
