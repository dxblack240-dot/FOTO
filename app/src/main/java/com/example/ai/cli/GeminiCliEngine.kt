package com.example.ai.cli

import android.graphics.Bitmap
import android.util.Log
import com.example.ai.bridge.StudioAiBridge
import com.example.ai.bridge.StudioTargetMedia
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiCliEngine"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
  "unavailable",
  "overloaded",
  "high demand",
  "resource exhausted",
  "resource_exhausted",
  "quota",
  "rate limit",
  "too many requests",
  "deadline exceeded",
)

object GeminiCliEngine {

  private val systemInstruction = content {
    text(
      """
      You are Gemini CLI inside Lumina Studio (an interactive terminal agent for Photo & Video editing + Lemo Opuscar).
      Respond concisely in clean terminal style (Indonesian with crisp technical formatting, short bullets, no bloated markdown).
      ${StudioAiBridge.STUDIO_CAPABILITIES_PROMPT}

      Whenever the user asks to apply, change, style, color-grade, trim, speed up, or caption their photo/video, include ONE compact JSON block at the very end wrapped strictly in:
      <lumina_exec>{"target":"PHOTO|VIDEO","summary":"...","opuscarStyle":"...","opuscarIntensity":0.85,"photoFilter":"...","brightness":0,"contrast":0,"saturation":0,"captionText":"...","videoSpeed":1.0}</lumina_exec>
      Omit unused keys inside <lumina_exec>. If the user only asks an informational/analysis question without requesting edits, do NOT include <lumina_exec>.
      """.trimIndent(),
    )
  }

  private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      },
      systemInstruction = systemInstruction,
    )

  private val primaryModel by lazy {
    createModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW)
  }

  private val fallbackModel by lazy {
    createModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL)
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  suspend fun streamCommandPrompt(
    promptText: String,
    target: StudioTargetMedia,
    studioContext: String,
    attachedBitmap: Bitmap?,
    history: List<Content>,
    onStreamChunk: (accumulatedRaw: String, activeModel: String) -> Unit,
  ): Pair<String, String> {
    val enrichedPromptText = "[Konteks Studio: $studioContext]\nPerintah pengguna: $promptText"
    val userContent = content("user") {
      if (attachedBitmap != null) {
        image(attachedBitmap)
      }
      text(enrichedPromptText)
    }

    suspend fun executeOn(model: GenerativeModel, modelLabel: String): String {
      val chat = model.startChat(history = history)
      val buffer = StringBuilder()
      chat.sendMessageStream(userContent).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          buffer.append(delta)
          onStreamChunk(buffer.toString(), modelLabel)
        }
      }
      return buffer.toString()
    }

    return try {
      val text = withTimeout(PRIMARY_TIMEOUT_MS) { executeOn(primaryModel, PRIMARY_MODEL_NAME) }
      text to PRIMARY_MODEL_NAME
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary CLI model timed out; falling back to $FALLBACK_MODEL_NAME", e)
      val text = withTimeout(FALLBACK_TIMEOUT_MS) { executeOn(fallbackModel, FALLBACK_MODEL_NAME) }
      text to FALLBACK_MODEL_NAME
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary CLI model hit transient error; falling back to $FALLBACK_MODEL_NAME", e)
      val text = withTimeout(FALLBACK_TIMEOUT_MS) { executeOn(fallbackModel, FALLBACK_MODEL_NAME) }
      text to FALLBACK_MODEL_NAME
    }
  }
}
