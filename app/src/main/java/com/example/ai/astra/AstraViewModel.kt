package com.example.ai.astra

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.bridge.StudioAiBridge
import com.example.ai.bridge.StudioEditAction
import com.example.ai.bridge.StudioTargetMedia
import com.example.editor.viewmodel.PhotoEditorUiState
import com.example.video.viewmodel.VideoEditorUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "AstraViewModel"

@Immutable
data class AstraChatMessage(
  val id: Long,
  val isUser: Boolean,
  val text: String,
  val engineBadge: String,
  val timestamp: String,
  val attachedPreview: Bitmap? = null,
  val suggestedAction: StudioEditAction? = null,
  val actionApplied: Boolean = false,
  val isStreaming: Boolean = false,
  val isError: Boolean = false,
)

@Immutable
data class AstraUiState(
  val engineProvider: AstraEngineProvider =
    if (OpenAiAstraClient.isOpenAiKeyConfigured()) {
      AstraEngineProvider.OPENAI_ASTRA
    } else {
      AstraEngineProvider.OPENAI_ASTRA
    },
  val hasOpenAiKey: Boolean = OpenAiAstraClient.isOpenAiKeyConfigured(),
  val selectedModel: AstraModelTier = AstraModelTier.GPT_5_4,
  val reasoningEffort: AstraReasoningEffort = AstraReasoningEffort.MEDIUM,
  val selectedPersona: AstraQuickPersona = AstraQuickPersona.VISUAL_DIRECTOR,
  val targetMedia: StudioTargetMedia = StudioTargetMedia.PHOTO,
  val attachCanvasFrame: Boolean = true,
  val inputText: String = "",
  val messages: List<AstraChatMessage> = emptyList(),
  val isGenerating: Boolean = false,
)

class AstraViewModel(application: Application) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(AstraUiState())
  val uiState: StateFlow<AstraUiState> = _uiState.asStateFlow()

  private val timeFormatter = SimpleDateFormat("HH:mm", Locale.getDefault())
  private var nextMsgId = 1L
  private var streamJob: Job? = null

  init {
    val hasKey = OpenAiAstraClient.isOpenAiKeyConfigured()
    _uiState.update { state ->
      state.copy(
        hasOpenAiKey = hasKey,
        messages =
          listOf(
            AstraChatMessage(
              id = nextMsgId++,
              isUser = false,
              text =
                if (hasKey) {
                  "ChatGPT Astra aktif dengan koneksi langsung OpenAI API (${state.selectedModel.label}). Kirim pertanyaan atau lampirkan foto/frame video untuk direkomendasikan editan presisi."
                } else {
                  "ChatGPT Astra siap digunakan. Untuk memanggil API OpenAI secara langsung (${state.selectedModel.label}), tambahkan OPENAI_API_KEY di panel Secrets AI Studio—atau alihkan tombol Mesin ke Gemini Bridge untuk langsung menguji asisten visual sekarang tanpa API key."
                },
              engineBadge = if (hasKey) state.selectedModel.label else "Setup Info",
              timestamp = timeFormatter.format(Date()),
            ),
          ),
      )
    }
  }

  fun updateInput(text: String) {
    _uiState.update { it.copy(inputText = text) }
  }

  fun selectEngineProvider(provider: AstraEngineProvider) {
    _uiState.update { it.copy(engineProvider = provider) }
  }

  fun selectModelTier(model: AstraModelTier) {
    _uiState.update { it.copy(selectedModel = model) }
  }

  fun selectReasoningEffort(effort: AstraReasoningEffort) {
    _uiState.update { it.copy(reasoningEffort = effort) }
  }

  fun selectPersona(persona: AstraQuickPersona) {
    _uiState.update { it.copy(selectedPersona = persona) }
  }

  fun selectTargetMedia(target: StudioTargetMedia) {
    _uiState.update { it.copy(targetMedia = target) }
  }

  fun toggleAttachCanvasFrame() {
    _uiState.update { it.copy(attachCanvasFrame = !it.attachCanvasFrame) }
  }

  fun clearConversation() {
    streamJob?.cancel()
    _uiState.update { state ->
      state.copy(
        isGenerating = false,
        messages = state.messages.take(1),
      )
    }
  }

  fun stopGeneration() {
    streamJob?.cancel()
    streamJob = null
    _uiState.update { state ->
      state.copy(
        isGenerating = false,
        messages =
          state.messages.map { msg ->
            if (msg.isStreaming) msg.copy(isStreaming = false) else msg
          },
      )
    }
  }

  fun applyMessageAction(messageId: Long, onExecuteAction: (StudioEditAction) -> String): String? {
    val msg = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return null
    val action = msg.suggestedAction ?: return null
    val result = onExecuteAction(action)
    _uiState.update { state ->
      state.copy(
        messages =
          state.messages.map { item ->
            if (item.id == messageId) item.copy(actionApplied = true) else item
          },
      )
    }
    return result
  }

  fun sendMessage(
    promptOverride: String? = null,
    photoStateProvider: () -> PhotoEditorUiState,
    videoStateProvider: () -> VideoEditorUiState?,
  ) {
    val stateSnapshot = _uiState.value
    val prompt = (promptOverride ?: stateSnapshot.inputText).trim()
    if (prompt.isEmpty() || stateSnapshot.isGenerating) return

    val target = stateSnapshot.targetMedia
    val photoState = photoStateProvider()
    val videoState = videoStateProvider()
    val studioContext = StudioAiBridge.buildContextSummary(target, photoState, videoState)
    val provider = stateSnapshot.engineProvider
    val modelTier = stateSnapshot.selectedModel
    val effort = stateSnapshot.reasoningEffort
    val persona = stateSnapshot.selectedPersona
    val badge =
      if (provider == AstraEngineProvider.OPENAI_ASTRA) {
        modelTier.label
      } else {
        "Gemini Bridge"
      }

    val historyTurns =
      stateSnapshot.messages
        .drop(1)
        .filter { !it.isError && it.text.isNotBlank() }
        .map { AstraHistoryTurn(isUser = it.isUser, text = it.text) }

    val userMsgId = nextMsgId++
    val assistantMsgId = nextMsgId++
    val ts = timeFormatter.format(Date())

    _uiState.update { state ->
      state.copy(
        inputText = if (promptOverride == null) "" else state.inputText,
        isGenerating = true,
        messages =
          state.messages +
            AstraChatMessage(
              id = userMsgId,
              isUser = true,
              text = prompt,
              engineBadge = persona.label,
              timestamp = ts,
            ) +
            AstraChatMessage(
              id = assistantMsgId,
              isUser = false,
              text = "Menghubungkan ke $badge…",
              engineBadge = badge,
              timestamp = ts,
              isStreaming = true,
            ),
      )
    }

    streamJob?.cancel()
    streamJob =
      viewModelScope.launch {
        try {
          val frameBitmap =
            if (stateSnapshot.attachCanvasFrame) {
              StudioAiBridge.captureTargetPreviewBitmap(
                context = getApplication(),
                target = target,
                photoState = photoState,
                videoState = videoState,
              )
            } else {
              null
            }

          if (frameBitmap != null) {
            _uiState.update { state ->
              state.copy(
                messages =
                  state.messages.map { msg ->
                    if (msg.id == userMsgId) msg.copy(attachedPreview = frameBitmap) else msg
                  },
              )
            }
          }

          val rawResult =
            if (provider == AstraEngineProvider.OPENAI_ASTRA) {
              OpenAiAstraClient.streamOpenAiAstra(
                model = modelTier,
                reasoningEffort = effort,
                persona = persona,
                userPrompt = prompt,
                studioContext = studioContext,
                history = historyTurns,
                attachedBitmap = frameBitmap,
                onStreamDelta = { accumulated ->
                  val display = StudioAiBridge.stripIncompleteActionTagForStreaming(accumulated)
                  _uiState.update { state ->
                    state.copy(
                      messages =
                        state.messages.map { msg ->
                          if (msg.id == assistantMsgId) {
                            msg.copy(
                              text = display.ifBlank { "Menyusun respons Astra…" },
                              isStreaming = true,
                            )
                          } else {
                            msg
                          }
                        },
                    )
                  }
                },
              )
            } else {
              OpenAiAstraClient.streamGeminiBridgeAstra(
                persona = persona,
                userPrompt = prompt,
                studioContext = studioContext,
                history = historyTurns,
                attachedBitmap = frameBitmap,
                onStreamDelta = { accumulated ->
                  val display = StudioAiBridge.stripIncompleteActionTagForStreaming(accumulated)
                  _uiState.update { state ->
                    state.copy(
                      messages =
                        state.messages.map { msg ->
                          if (msg.id == assistantMsgId) {
                            msg.copy(
                              text = display.ifBlank { "Menyusun respons…" },
                              isStreaming = true,
                            )
                          } else {
                            msg
                          }
                        },
                    )
                  }
                },
              )
            }

          val extracted = StudioAiBridge.extractTaggedAction(rawResult, target)
          _uiState.update { state ->
            state.copy(
              isGenerating = false,
              messages =
                state.messages.map { msg ->
                  if (msg.id == assistantMsgId) {
                    msg.copy(
                      text = extracted.cleanDisplayText,
                      suggestedAction = extracted.action,
                      isStreaming = false,
                    )
                  } else {
                    msg
                  }
                },
            )
          }
        } catch (e: TimeoutCancellationException) {
          Log.e(TAG, "Astra request timed out", e)
          markMessageError(assistantMsgId, "Permintaan Astra melebihi batas waktu. Periksa koneksi Anda.")
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Astra request failed", e)
          markMessageError(assistantMsgId, e.localizedMessage ?: "Gagal menghubungi layanan Astra.")
        }
      }
  }

  private fun markMessageError(messageId: Long, errorMessage: String) {
    _uiState.update { state ->
      state.copy(
        isGenerating = false,
        messages =
          state.messages.map { msg ->
            if (msg.id == messageId) {
              msg.copy(text = errorMessage, isStreaming = false, isError = true)
            } else {
              msg
            }
          },
      )
    }
  }
}
