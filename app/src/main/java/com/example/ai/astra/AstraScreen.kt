package com.example.ai.astra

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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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

private val AstraCyan = Color(0xFF38BDF8)
private val AstraViolet = Color(0xFFA78BFA)

private val AstraQuickPrompts = listOf(
  "Analisis komposisi & pencahayaan media ini",
  "Terapkan gaya Lemo Opuscar terbaik",
  "Buat color grading sinematik kontras lembut",
  "Sarankan caption estetik & pasang ke kanvas",
)

@Composable
fun AstraScreen(
  viewModel: AstraViewModel,
  photoStateProvider: () -> PhotoEditorUiState,
  videoStateProvider: () -> VideoEditorUiState?,
  onExecuteAction: (StudioEditAction) -> String,
  onSwitchMode: (StudioWorkspaceMode) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val listState = rememberLazyListState()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  @Suppress("DEPRECATION")
  val clipboardManager = LocalClipboardManager.current

  LaunchedEffect(uiState.messages.size, uiState.messages.lastOrNull()?.text?.length) {
    if (uiState.messages.isNotEmpty()) {
      listState.animateScrollToItem(uiState.messages.lastIndex)
    }
  }

  val executeAndNotify: (StudioEditAction) -> String = { action ->
    val msg = onExecuteAction(action)
    scope.launch { snackbarHostState.showSnackbar(msg) }
    msg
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
      // Top Bar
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
          activeMode = StudioWorkspaceMode.ASTRA,
          onSelectMode = onSwitchMode,
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(
                  Brush.horizontalGradient(
                    listOf(AstraCyan.copy(alpha = 0.22f), AstraViolet.copy(alpha = 0.22f)),
                  ),
                )
                .border(1.dp, AstraCyan.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .clickable {
                  val next =
                    if (uiState.engineProvider == AstraEngineProvider.OPENAI_ASTRA) {
                      AstraEngineProvider.GEMINI_BRIDGE
                    } else {
                      AstraEngineProvider.OPENAI_ASTRA
                    }
                  viewModel.selectEngineProvider(next)
                }
                .minimumInteractiveComponentSize()
                .testTag("astra_engine_toggle")
                .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = uiState.engineProvider.label,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = AstraCyan,
            )
          }

          IconButton(
            onClick = viewModel::clearConversation,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("astra_clear_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteSweep,
              contentDescription = "Reset percakapan Astra",
              tint = StudioTextSecondary,
            )
          }
        }
      }

      // OpenAI Key Setup Notice if OPENAI_ASTRA is active without Secrets key
      if (uiState.engineProvider == AstraEngineProvider.OPENAI_ASTRA && !uiState.hasOpenAiKey) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(StudioAmberSoft)
              .border(1.dp, StudioAmber.copy(alpha = 0.45f))
              .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Key,
            contentDescription = null,
            tint = StudioAmber,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "OPENAI_API_KEY belum disetel di Secrets AI Studio.",
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextPrimary,
            modifier = Modifier.weight(1f),
          )
          FilledTonalButton(
            onClick = { viewModel.selectEngineProvider(AstraEngineProvider.GEMINI_BRIDGE) },
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = StudioTealSoft,
                contentColor = StudioTeal,
              ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("astra_use_gemini_bridge"),
          ) {
            Text("Pakai Gemini Bridge", style = MaterialTheme.typography.labelSmall)
          }
        }
      }

      // Model Tier & Target Controls
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioOutline)
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (uiState.engineProvider == AstraEngineProvider.OPENAI_ASTRA) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            AstraModelTier.entries.forEach { tier ->
              val selected = tier == uiState.selectedModel
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) AstraCyan.copy(alpha = 0.18f) else StudioSurface)
                    .border(
                      1.dp,
                      if (selected) AstraCyan else StudioOutline,
                      RoundedCornerShape(8.dp),
                    )
                    .clickable { viewModel.selectModelTier(tier) }
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 10.dp, vertical = 5.dp),
              ) {
                Text(
                  text = tier.label,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color = if (selected) AstraCyan else StudioTextPrimary,
                )
              }
            }

            if (uiState.selectedModel.isReasoningModel) {
              AstraReasoningEffort.entries.forEach { effort ->
                val active = effort == uiState.reasoningEffort
                Box(
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(8.dp))
                      .background(if (active) AstraViolet.copy(alpha = 0.2f) else StudioSurface)
                      .border(
                        1.dp,
                        if (active) AstraViolet else StudioOutline,
                        RoundedCornerShape(8.dp),
                      )
                      .clickable { viewModel.selectReasoningEffort(effort) }
                      .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                  Text(
                    text = "Nalar: ${effort.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) AstraViolet else StudioTextSecondary,
                  )
                }
              }
            }
          }
        }

        // Target Media + Persona Strip
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StudioTargetMedia.entries.forEach { target ->
            val selected = target == uiState.targetMedia
            Box(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (selected) StudioAmberSoft else StudioSurface)
                  .border(1.dp, if (selected) StudioAmber else StudioOutline, RoundedCornerShape(8.dp))
                  .clickable { viewModel.selectTargetMedia(target) }
                  .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
              Text(
                text = "Kanvas: ${target.label}",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) StudioAmber else StudioTextSecondary,
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (uiState.attachCanvasFrame) StudioTealSoft else StudioSurface)
                .border(
                  1.dp,
                  if (uiState.attachCanvasFrame) StudioTeal else StudioOutline,
                  RoundedCornerShape(8.dp),
                )
                .clickable(onClick = viewModel::toggleAttachCanvasFrame)
                .padding(horizontal = 9.dp, vertical = 5.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Image,
              contentDescription = null,
              tint = if (uiState.attachCanvasFrame) StudioTeal else StudioTextSecondary,
              modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = if (uiState.attachCanvasFrame) "Lampirkan Frame" else "Tanpa Frame",
              style = MaterialTheme.typography.labelSmall,
              color = if (uiState.attachCanvasFrame) StudioTeal else StudioTextSecondary,
            )
          }

          AstraQuickPersona.entries.forEach { persona ->
            val selected = persona == uiState.selectedPersona
            Box(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (selected) AstraViolet.copy(alpha = 0.2f) else StudioSurface)
                  .border(
                    1.dp,
                    if (selected) AstraViolet else StudioOutline,
                    RoundedCornerShape(8.dp),
                  )
                  .clickable { viewModel.selectPersona(persona) }
                  .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
              Text(
                text = persona.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) AstraViolet else StudioTextPrimary,
              )
            }
          }
        }
      }

      // Chat Thread
      LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(uiState.messages, key = { it.id }) { msg ->
          AstraMessageBubble(
            message = msg,
            onApplyAction = {
              viewModel.applyMessageAction(msg.id, executeAndNotify)
            },
            onCopyText = {
              clipboardManager.setText(AnnotatedString(msg.text))
              scope.launch { snackbarHostState.showSnackbar("Teks disalin ke papan klip") }
            },
          )
        }
      }

      HorizontalDivider(color = StudioOutline)

      // Quick Prompts
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(StudioSurface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AstraQuickPrompts.forEach { prompt ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioOutline, RoundedCornerShape(10.dp))
                .clickable(enabled = !uiState.isGenerating) {
                  viewModel.sendMessage(
                    promptOverride = prompt,
                    photoStateProvider = photoStateProvider,
                    videoStateProvider = videoStateProvider,
                  )
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = AstraCyan,
              modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
              text = prompt,
              style = MaterialTheme.typography.labelSmall,
              color = StudioTextPrimary,
            )
          }
        }
      }

      // Composer Row
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(StudioSurface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = uiState.inputText,
          onValueChange = viewModel::updateInput,
          enabled = !uiState.isGenerating,
          maxLines = 3,
          placeholder = {
            Text(
              text = "Tanya ChatGPT Astra tentang foto/video Anda…",
              style = MaterialTheme.typography.bodySmall,
              color = StudioTextSecondary,
            )
          },
          textStyle = MaterialTheme.typography.bodySmall.copy(color = StudioTextPrimary),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = AstraCyan,
              unfocusedBorderColor = StudioOutline,
              focusedContainerColor = StudioSurfaceElevated,
              unfocusedContainerColor = StudioSurfaceElevated,
              cursorColor = AstraCyan,
            ),
          shape = RoundedCornerShape(14.dp),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions =
            KeyboardActions(
              onSend = {
                if (!uiState.isGenerating) {
                  viewModel.sendMessage(
                    photoStateProvider = photoStateProvider,
                    videoStateProvider = videoStateProvider,
                  )
                }
              },
            ),
          modifier = Modifier.weight(1f).testTag("astra_input_field"),
        )

        if (uiState.isGenerating) {
          Button(
            onClick = viewModel::stopGeneration,
            colors = ButtonDefaults.buttonColors(containerColor = StudioCoral, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("astra_stop_button"),
          ) {
            Icon(Icons.Rounded.Stop, contentDescription = "Hentikan Astra", modifier = Modifier.size(18.dp))
          }
        } else {
          Button(
            onClick = {
              viewModel.sendMessage(
                photoStateProvider = photoStateProvider,
                videoStateProvider = videoStateProvider,
              )
            },
            enabled = uiState.inputText.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = AstraCyan, contentColor = StudioObsidian),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("astra_send_button"),
          ) {
            Icon(Icons.Rounded.Send, contentDescription = "Kirim ke ChatGPT Astra", modifier = Modifier.size(18.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun AstraMessageBubble(
  message: AstraChatMessage,
  onApplyAction: () -> Unit,
  onCopyText: () -> Unit,
) {
  val isUser = message.isUser
  val bubbleBg =
    when {
      message.isError -> StudioCoral.copy(alpha = 0.14f)
      isUser -> StudioAmberSoft
      else -> StudioSurfaceElevated
    }
  val borderColor =
    when {
      message.isError -> StudioCoral.copy(alpha = 0.65f)
      isUser -> StudioAmber.copy(alpha = 0.45f)
      else -> AstraCyan.copy(alpha = 0.35f)
    }

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier =
        Modifier
          .fillMaxWidth(0.92f)
          .clip(RoundedCornerShape(14.dp))
          .background(bubbleBg)
          .border(1.dp, borderColor, RoundedCornerShape(14.dp))
          .padding(12.dp),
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
                .size(20.dp)
                .clip(CircleShape)
                .background(
                  if (isUser) {
                    Brush.linearGradient(listOf(StudioAmber, StudioAmber))
                  } else {
                    Brush.linearGradient(listOf(AstraCyan, AstraViolet))
                  },
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = if (isUser) Icons.Rounded.Tune else Icons.Rounded.Psychology,
              contentDescription = null,
              tint = StudioObsidian,
              modifier = Modifier.size(13.dp),
            )
          }
          Text(
            text = if (isUser) "Anda • ${message.engineBadge}" else "ChatGPT Astra • ${message.engineBadge}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isUser) StudioAmber else AstraCyan,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          if (message.isStreaming) {
            CircularProgressIndicator(
              color = AstraCyan,
              strokeWidth = 2.dp,
              modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
          } else if (!isUser && !message.isError) {
            IconButton(
              onClick = onCopyText,
              modifier = Modifier.size(28.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Salin jawaban Astra",
                tint = StudioTextSecondary,
                modifier = Modifier.size(14.dp),
              )
            }
          }
          Text(
            text = message.timestamp,
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextSecondary,
          )
        }
      }

      val preview = message.attachedPreview
      if (preview != null) {
        Image(
          bitmap = preview.asImageBitmap(),
          contentDescription = "Pratinjau frame kanvas yang dikirim",
          contentScale = ContentScale.Crop,
          modifier =
            Modifier
              .fillMaxWidth()
              .height(110.dp)
              .clip(RoundedCornerShape(10.dp))
              .border(1.dp, StudioOutline, RoundedCornerShape(10.dp)),
        )
      }

      Text(
        text = message.text,
        style = MaterialTheme.typography.bodySmall,
        color = StudioTextPrimary,
      )

      val action = message.suggestedAction
      if (action != null) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(if (message.actionApplied) StudioTealSoft else StudioSurface)
              .border(
                1.dp,
                if (message.actionApplied) StudioTeal else AstraCyan.copy(alpha = 0.5f),
                RoundedCornerShape(10.dp),
              )
              .padding(horizontal = 10.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Resep ${action.target.label}",
              style = MaterialTheme.typography.labelSmall,
              color = AstraCyan,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = action.summary,
              style = MaterialTheme.typography.bodySmall,
              color = StudioTextPrimary,
            )
          }
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = onApplyAction,
            enabled = !message.actionApplied,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = if (message.actionApplied) StudioTeal else AstraCyan,
                contentColor = StudioObsidian,
              ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("astra_apply_action"),
          ) {
            Icon(
              imageVector = if (message.actionApplied) Icons.Rounded.Check else Icons.Rounded.AutoAwesome,
              contentDescription = null,
              modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = if (message.actionApplied) "Diterapkan" else "Terapkan",
              style = MaterialTheme.typography.labelSmall,
            )
          }
        }
      }
    }
  }
}
