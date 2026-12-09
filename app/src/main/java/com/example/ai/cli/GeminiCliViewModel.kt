package com.example.ai.cli

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.bridge.StudioAiBridge
import com.example.ai.bridge.StudioEditAction
import com.example.ai.bridge.StudioTargetMedia
import com.example.editor.model.OpuscarStyle
import com.example.editor.model.PhotoFilter
import com.example.editor.viewmodel.PhotoEditorUiState
import com.example.video.viewmodel.VideoEditorUiState
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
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

private const val TAG = "GeminiCliViewModel"

enum class CliLineKind {
  COMMAND,
  SYSTEM,
  TOOL,
  ASSISTANT,
  SUCCESS,
  ERROR,
}

@Immutable
data class CliTerminalLine(
  val id: Long,
  val kind: CliLineKind,
  val prefix: String,
  val text: String,
  val timestamp: String,
  val modelBadge: String? = null,
  val action: StudioEditAction? = null,
  val actionApplied: Boolean = false,
)

@Immutable
data class GeminiCliUiState(
  val lines: List<CliTerminalLine> = emptyList(),
  val inputText: String = "",
  val commandHistory: List<String> = emptyList(),
  val historyCursor: Int = -1,
  val targetMedia: StudioTargetMedia = StudioTargetMedia.PHOTO,
  val attachVisualFrame: Boolean = true,
  val autoExecuteAiActions: Boolean = false,
  val isRunning: Boolean = false,
  val activeModelLabel: String = "gemini-4-hydrogen",
  val pendingChars: Int = 0,
)

class GeminiCliViewModel(application: Application) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(GeminiCliUiState())
  val uiState: StateFlow<GeminiCliUiState> = _uiState.asStateFlow()

  private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
  private val conversationHistory = mutableListOf<Content>()
  private var nextLineId = 1L
  private var runningJob: Job? = null

  init {
    appendLine(
      kind = CliLineKind.SYSTEM,
      prefix = "SYSTEM",
      text =
        "Gemini CLI Terminal v1.0 siap • Engine: Firebase AI Logic (gemini-4-hydrogen + App Check).\n" +
          "Ketik /help untuk daftar perintah slash, atau ketik instruksi langsung (mis. \"buat gaya anime kontras tajam\").",
    )
  }

  fun updateInput(text: String) {
    _uiState.update { it.copy(inputText = text, historyCursor = -1) }
  }

  fun setTargetMedia(target: StudioTargetMedia) {
    _uiState.update { it.copy(targetMedia = target) }
    appendLine(
      kind = CliLineKind.TOOL,
      prefix = "TARGET",
      text = "Target media aktif diubah ke ${target.label}.",
    )
  }

  fun toggleAttachVisualFrame() {
    val next = !_uiState.value.attachVisualFrame
    _uiState.update { it.copy(attachVisualFrame = next) }
  }

  fun toggleAutoExecute() {
    val next = !_uiState.value.autoExecuteAiActions
    _uiState.update { it.copy(autoExecuteAiActions = next) }
  }

  fun navigateHistoryUp() {
    val state = _uiState.value
    if (state.commandHistory.isEmpty()) return
    val nextCursor =
      if (state.historyCursor < 0) state.commandHistory.lastIndex else (state.historyCursor - 1).coerceAtLeast(0)
    _uiState.update {
      it.copy(
        inputText = state.commandHistory[nextCursor],
        historyCursor = nextCursor,
      )
    }
  }

  fun navigateHistoryDown() {
    val state = _uiState.value
    if (state.commandHistory.isEmpty() || state.historyCursor < 0) return
    val nextCursor = state.historyCursor + 1
    if (nextCursor >= state.commandHistory.size) {
      _uiState.update { it.copy(inputText = "", historyCursor = -1) }
    } else {
      _uiState.update {
        it.copy(
          inputText = state.commandHistory[nextCursor],
          historyCursor = nextCursor,
        )
      }
    }
  }

  fun cancelCurrentRun() {
    runningJob?.cancel()
    runningJob = null
    _uiState.update { it.copy(isRunning = false, pendingChars = 0) }
    appendLine(kind = CliLineKind.SYSTEM, prefix = "ABORT", text = "Eksekusi perintah dibatalkan.")
  }

  fun submitCommand(
    commandOverride: String? = null,
    photoStateProvider: () -> PhotoEditorUiState,
    videoStateProvider: () -> VideoEditorUiState?,
    onExecuteAction: (StudioEditAction) -> String,
  ) {
    val rawInput = (commandOverride ?: _uiState.value.inputText).trim()
    if (rawInput.isEmpty() || _uiState.value.isRunning) return

    _uiState.update { state ->
      val updatedHistory =
        if (state.commandHistory.lastOrNull() == rawInput) {
          state.commandHistory
        } else {
          (state.commandHistory + rawInput).takeLast(40)
        }
      state.copy(
        inputText = if (commandOverride == null) "" else state.inputText,
        commandHistory = updatedHistory,
        historyCursor = -1,
      )
    }

    appendLine(
      kind = CliLineKind.COMMAND,
      prefix = "lumina@gemini:~#",
      text = rawInput,
    )

    if (rawInput.startsWith("/")) {
      handleSlashCommand(
        raw = rawInput,
        photoStateProvider = photoStateProvider,
        videoStateProvider = videoStateProvider,
        onExecuteAction = onExecuteAction,
      )
    } else {
      runAiPrompt(
        prompt = rawInput,
        forceAutoExecute = _uiState.value.autoExecuteAiActions,
        forceVisualFrame = _uiState.value.attachVisualFrame,
        photoStateProvider = photoStateProvider,
        videoStateProvider = videoStateProvider,
        onExecuteAction = onExecuteAction,
      )
    }
  }

  fun applyLineAction(lineId: Long, onExecuteAction: (StudioEditAction) -> String) {
    val targetLine = _uiState.value.lines.firstOrNull { it.id == lineId } ?: return
    val action = targetLine.action ?: return
    val resultMsg = onExecuteAction(action)
    _uiState.update { state ->
      state.copy(
        lines =
          state.lines.map { line ->
            if (line.id == lineId) line.copy(actionApplied = true) else line
          },
      )
    }
    appendLine(kind = CliLineKind.SUCCESS, prefix = "EXEC", text = resultMsg)
  }

  private fun handleSlashCommand(
    raw: String,
    photoStateProvider: () -> PhotoEditorUiState,
    videoStateProvider: () -> VideoEditorUiState?,
    onExecuteAction: (StudioEditAction) -> String,
  ) {
    val parts = raw.trim().split(Regex("\\s+"))
    val cmd = parts.first().lowercase()
    val argLine = raw.removePrefix(parts.first()).trim()

    when (cmd) {
      "/help", "/h" -> {
        appendLine(
          kind = CliLineKind.SYSTEM,
          prefix = "HELP",
          text =
            """
            Perintah Slash Lokal (Instan):
            • /status                     Lihat info lengkap Foto & Video saat ini
            • /target <foto|video>        Pindah target perintah CLI
            • /opuscar <gaya|list> [0..1] Terapkan gaya Lemo Opuscar (mis: /opuscar ukiyoe 0.85)
            • /filter <nama|list> [0..1]  Terapkan filter foto (mis: /filter cinema_teal)
            • /adjust k=v ...             brightness= contrast= saturation= warmth= vignette=
            • /trim <mulaiDtk> <akhirDtk> Pangkas durasi video (mis: /trim 0.5 3.5)
            • /speed <0.5..2.0>           Ubah kecepatan video (mis: /speed 1.5)
            • /caption <teks>             Tambah teks judul ke Foto/Video aktif
            • /reset                      Reset semua editan pada target aktif
            • /clear                      Bersihkan layar terminal

            Perintah Agen Gemini AI:
            • /inspect                    Analisis visual mendalam foto/frame video aktif
            • /do <instruksi>             Minta Gemini merancang & langsung mengeksekusi editan
            • <teks bebas>                Chat & instruksi interaktif ke Gemini
            """.trimIndent(),
        )
      }

      "/clear", "/cls" -> {
        conversationHistory.clear()
        _uiState.update { it.copy(lines = emptyList()) }
        appendLine(kind = CliLineKind.SYSTEM, prefix = "CLEAR", text = "Buffer terminal dibersihkan.")
      }

      "/status" -> {
        val summary =
          StudioAiBridge.buildContextSummary(
            target = _uiState.value.targetMedia,
            photoState = photoStateProvider(),
            videoState = videoStateProvider(),
          )
        appendLine(kind = CliLineKind.TOOL, prefix = "STATUS", text = summary)
      }

      "/target" -> {
        when {
          argLine.contains("video", ignoreCase = true) -> setTargetMedia(StudioTargetMedia.VIDEO)
          argLine.contains("foto", ignoreCase = true) || argLine.contains("photo", ignoreCase = true) ->
            setTargetMedia(StudioTargetMedia.PHOTO)
          else ->
            appendLine(
              kind = CliLineKind.ERROR,
              prefix = "ARG",
              text = "Gunakan: /target foto atau /target video",
            )
        }
      }

      "/opuscar" -> {
        val sub = parts.getOrNull(1).orEmpty()
        if (sub.isEmpty() || sub.equals("list", ignoreCase = true)) {
          val listStr = OpuscarStyle.entries.joinToString("\n") { "• ${it.name.lowercase()} (${it.label}) — ${it.subtitle}" }
          appendLine(kind = CliLineKind.SYSTEM, prefix = "OPUSCAR", text = "Daftar gaya Lemo Opuscar:\n$listStr")
          return
        }
        val style = StudioAiBridge.resolveOpuscarStyle(sub)
        if (style == null) {
          appendLine(
            kind = CliLineKind.ERROR,
            prefix = "OPUSCAR",
            text = "Gaya \"$sub\" tidak ditemukan. Ketik /opuscar list untuk daftar lengkap.",
          )
          return
        }
        val intensity = parts.getOrNull(2)?.toFloatOrNull()?.coerceIn(0.05f, 1f) ?: 0.85f
        val action =
          StudioEditAction(
            target = _uiState.value.targetMedia,
            summary = "Opuscar ${style.label} ${(intensity * 100).toInt()}%",
            opuscarStyle = style,
            opuscarIntensity = intensity,
          )
        val msg = onExecuteAction(action)
        appendLine(kind = CliLineKind.SUCCESS, prefix = "EXEC", text = msg)
      }

      "/filter" -> {
        val sub = parts.getOrNull(1).orEmpty()
        if (sub.isEmpty() || sub.equals("list", ignoreCase = true)) {
          val listStr = PhotoFilter.entries.joinToString(", ") { "${it.name.lowercase()} (${it.label})" }
          appendLine(kind = CliLineKind.SYSTEM, prefix = "FILTER", text = "Filter Foto tersedia:\n$listStr")
          return
        }
        val filter = StudioAiBridge.resolvePhotoFilter(sub)
        if (filter == null) {
          appendLine(
            kind = CliLineKind.ERROR,
            prefix = "FILTER",
            text = "Filter \"$sub\" tidak ditemukan. Ketik /filter list.",
          )
          return
        }
        val intensity = parts.getOrNull(2)?.toFloatOrNull()?.coerceIn(0.1f, 1f) ?: 0.85f
        val action =
          StudioEditAction(
            target = StudioTargetMedia.PHOTO,
            summary = "Filter ${filter.label}",
            photoFilter = filter,
            filterIntensity = intensity,
          )
        val msg = onExecuteAction(action)
        appendLine(kind = CliLineKind.SUCCESS, prefix = "EXEC", text = msg)
      }

      "/adjust" -> {
        if (argLine.isEmpty()) {
          appendLine(
            kind = CliLineKind.ERROR,
            prefix = "ADJUST",
            text = "Contoh: /adjust brightness=15 contrast=12 saturation=-10",
          )
          return
        }
        var brightness: Float? = null
        var contrast: Float? = null
        var saturation: Float? = null
        var warmth: Float? = null
        var fade: Float? = null
        var vignette: Float? = null
        var sharpen: Float? = null

        argLine.split(Regex("\\s+")).forEach { token ->
          val kv = token.split("=")
          if (kv.size == 2) {
            val v = kv[1].toFloatOrNull()
            if (v != null) {
              when (kv[0].lowercase()) {
                "brightness", "kecerahan", "b" -> brightness = v
                "contrast", "kontras", "c" -> contrast = v
                "saturation", "saturasi", "s" -> saturation = v
                "warmth", "hangat", "w" -> warmth = v
                "fade", "pudar", "f" -> fade = v
                "vignette", "vinyet", "v" -> vignette = v
                "sharpen", "tajam" -> sharpen = v
              }
            }
          }
        }
        val action =
          StudioEditAction(
            target = _uiState.value.targetMedia,
            summary = "Penyesuaian warna CLI",
            brightness = brightness,
            contrast = contrast,
            saturation = saturation,
            warmth = warmth,
            fade = fade,
            vignette = vignette,
            sharpen = sharpen,
          )
        if (!action.hasAnyEffect) {
          appendLine(kind = CliLineKind.ERROR, prefix = "ADJUST", text = "Format parameter tidak dikenali.")
        } else {
          val msg = onExecuteAction(action)
          appendLine(kind = CliLineKind.SUCCESS, prefix = "EXEC", text = msg)
        }
      }

      "/trim" -> {
        val start = parts.getOrNull(1)?.toFloatOrNull()
        val end = parts.getOrNull(2)?.toFloatOrNull()
        if (start == null && end == null) {
          appendLine(kind = CliLineKind.ERROR, prefix = "TRIM", text = "Contoh: /trim 0.5 3.5")
          return
        }
        val action =
          StudioEditAction(
            target = StudioTargetMedia.VIDEO,
            summary = "Pangkas video",
            videoTrimStartSec = start,
            videoTrimEndSec = end,
          )
        val msg = onExecuteAction(action)
        appendLine(kind = CliLineKind.SUCCESS, prefix = "EXEC", text = msg)
      }

      "/speed" -> {
        val spd = parts.getOrNull(1)?.toFloatOrNull()
        if (spd == null) {
          appendLine(kind = CliLineKind.ERROR, prefix = "SPEED", text = "Contoh: /speed 1.5")
          return
        }
        val action =
          StudioEditAction(
            target = StudioTargetMedia.VIDEO,
            summary = "Kecepatan video ${spd}x",
            videoSpeed = spd,
          )
        val msg = onExecuteAction(action)
        appendLine(kind = CliLineKind.SUCCESS, prefix = "EXEC", text = msg)
      }

      "/caption" -> {
        if (argLine.isEmpty()) {
          appendLine(kind = CliLineKind.ERROR, prefix = "CAPTION", text = "Contoh: /caption Senja Jakarta")
          return
        }
        val action =
          StudioEditAction(
            target = _uiState.value.targetMedia,
            summary = "Tambah caption \"$argLine\"",
            captionText = argLine,
          )
        val msg = onExecuteAction(action)
        appendLine(kind = CliLineKind.SUCCESS, prefix = "EXEC", text = msg)
      }

      "/reset" -> {
        val msg =
          onExecuteAction(
            StudioEditAction(
              target = _uiState.value.targetMedia,
              summary = "Reset semua editan",
              resetAll = true,
            ),
          )
        appendLine(kind = CliLineKind.SUCCESS, prefix = "RESET", text = msg)
      }

      "/inspect" -> {
        val prompt =
          argLine.ifEmpty {
            "Lakukan inspeksi teknis mendalam pada media ini (eksposur, kontras, warna, komposisi) dan rekomendasikan 1 gaya Lemo Opuscar terbaik."
          }
        runAiPrompt(
          prompt = prompt,
          forceAutoExecute = false,
          forceVisualFrame = true,
          photoStateProvider = photoStateProvider,
          videoStateProvider = videoStateProvider,
          onExecuteAction = onExecuteAction,
        )
      }

      "/do" -> {
        if (argLine.isEmpty()) {
          appendLine(kind = CliLineKind.ERROR, prefix = "DO", text = "Contoh: /do ubah jadi anime kontras tinggi dan tambah judul Neon")
          return
        }
        runAiPrompt(
          prompt = argLine,
          forceAutoExecute = true,
          forceVisualFrame = _uiState.value.attachVisualFrame,
          photoStateProvider = photoStateProvider,
          videoStateProvider = videoStateProvider,
          onExecuteAction = onExecuteAction,
        )
      }

      "/ask" -> {
        if (argLine.isEmpty()) {
          appendLine(kind = CliLineKind.ERROR, prefix = "ASK", text = "Ketik pertanyaan setelah /ask.")
          return
        }
        runAiPrompt(
          prompt = argLine,
          forceAutoExecute = false,
          forceVisualFrame = _uiState.value.attachVisualFrame,
          photoStateProvider = photoStateProvider,
          videoStateProvider = videoStateProvider,
          onExecuteAction = onExecuteAction,
        )
      }

      else -> {
        appendLine(
          kind = CliLineKind.ERROR,
          prefix = "CLI",
          text = "Perintah \"$cmd\" tidak dikenal. Ketik /help untuk melihat daftar perintah.",
        )
      }
    }
  }

  private fun runAiPrompt(
    prompt: String,
    forceAutoExecute: Boolean,
    forceVisualFrame: Boolean,
    photoStateProvider: () -> PhotoEditorUiState,
    videoStateProvider: () -> VideoEditorUiState?,
    onExecuteAction: (StudioEditAction) -> String,
  ) {
    val target = _uiState.value.targetMedia
    val photoState = photoStateProvider()
    val videoState = videoStateProvider()
    val contextSummary = StudioAiBridge.buildContextSummary(target, photoState, videoState)

    val streamLineId = nextLineId++
    val ts = timeFormatter.format(Date())
    _uiState.update { state ->
      state.copy(
        isRunning = true,
        pendingChars = 0,
        lines =
          state.lines +
            CliTerminalLine(
              id = streamLineId,
              kind = CliLineKind.ASSISTANT,
              prefix = "GEMINI",
              text = "Memproses konteks ${target.label}…",
              timestamp = ts,
              modelBadge = state.activeModelLabel,
            ),
      )
    }

    runningJob?.cancel()
    runningJob =
      viewModelScope.launch {
        try {
          val visualBitmap =
            if (forceVisualFrame) {
              StudioAiBridge.captureTargetPreviewBitmap(
                context = getApplication(),
                target = target,
                photoState = photoState,
                videoState = videoState,
              )
            } else {
              null
            }

          val (rawResponse, usedModel) =
            GeminiCliEngine.streamCommandPrompt(
              promptText = prompt,
              target = target,
              studioContext = contextSummary,
              attachedBitmap = visualBitmap,
              history = conversationHistory.toList(),
              onStreamChunk = { accumulatedRaw, activeModel ->
                val cleanStream = StudioAiBridge.stripIncompleteActionTagForStreaming(accumulatedRaw)
                _uiState.update { state ->
                  state.copy(
                    activeModelLabel = activeModel,
                    pendingChars = accumulatedRaw.length,
                    lines =
                      state.lines.map { line ->
                        if (line.id == streamLineId) {
                          line.copy(
                            text = cleanStream.ifBlank { "Menyusun respons CLI…" },
                            modelBadge = activeModel,
                          )
                        } else {
                          line
                        }
                      },
                  )
                }
              },
            )

          val extracted = StudioAiBridge.extractTaggedAction(rawResponse, target)
          var appliedImmediately = false
          var execMessage: String? = null
          if (extracted.action != null && forceAutoExecute) {
            execMessage = onExecuteAction(extracted.action)
            appliedImmediately = true
          }

          conversationHistory.add(content("user") { text(prompt) })
          conversationHistory.add(content("model") { text(extracted.cleanDisplayText) })
          if (conversationHistory.size > 16) {
            repeat(2) { if (conversationHistory.isNotEmpty()) conversationHistory.removeAt(0) }
          }

          _uiState.update { state ->
            state.copy(
              isRunning = false,
              pendingChars = 0,
              activeModelLabel = usedModel,
              lines =
                state.lines.map { line ->
                  if (line.id == streamLineId) {
                    line.copy(
                      text = extracted.cleanDisplayText,
                      modelBadge = usedModel,
                      action = extracted.action,
                      actionApplied = appliedImmediately,
                    )
                  } else {
                    line
                  }
                },
            )
          }

          if (execMessage != null) {
            appendLine(kind = CliLineKind.SUCCESS, prefix = "AUTO-EXEC", text = execMessage)
          }
        } catch (e: TimeoutCancellationException) {
          Log.e(TAG, "Gemini CLI timed out after fallback", e)
          updateLineError(streamLineId, "Permintaan Gemini CLI melebihi batas waktu. Coba lagi.")
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Gemini CLI failed", e)
          updateLineError(streamLineId, e.localizedMessage ?: "Gagal terhubung ke Gemini CLI.")
        }
      }
  }

  private fun updateLineError(lineId: Long, errorText: String) {
    _uiState.update { state ->
      state.copy(
        isRunning = false,
        pendingChars = 0,
        lines =
          state.lines.map { line ->
            if (line.id == lineId) {
              line.copy(kind = CliLineKind.ERROR, prefix = "ERROR", text = errorText)
            } else {
              line
            }
          },
      )
    }
  }

  private fun appendLine(
    kind: CliLineKind,
    prefix: String,
    text: String,
    modelBadge: String? = null,
    action: StudioEditAction? = null,
  ) {
    val line =
      CliTerminalLine(
        id = nextLineId++,
        kind = kind,
        prefix = prefix,
        text = text,
        timestamp = timeFormatter.format(Date()),
        modelBadge = modelBadge,
        action = action,
      )
    _uiState.update { state ->
      state.copy(lines = (state.lines + line).takeLast(120))
    }
  }
}
