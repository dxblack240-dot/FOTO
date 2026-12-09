package com.example.editor.ai

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.editor.model.Adjustments
import com.example.editor.model.PhotoFilter
import com.example.editor.model.TextFontStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiPhotoAdvisor"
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

@Immutable
data class AiEditRecipe(
  val styleTitle: String,
  val analysisSummary: String,
  val filter: PhotoFilter,
  val filterIntensity: Float,
  val adjustments: Adjustments,
  val suggestedCaption: String,
  val suggestedFontStyle: TextFontStyle,
)

sealed interface AiAdvisorUiState {
  data object Idle : AiAdvisorUiState
  data class Loading(val promptLabel: String) : AiAdvisorUiState
  data class Streaming(val promptLabel: String, val partialChars: Int) : AiAdvisorUiState
  data class Success(val recipe: AiEditRecipe) : AiAdvisorUiState
  data class Error(val message: String) : AiAdvisorUiState
}

object GeminiPhotoAdvisor {

  private val recipeSchema = Schema.obj(
    properties = mapOf(
      "styleTitle" to Schema.string(description = "Short 2-4 word style name in Indonesian"),
      "analysisSummary" to Schema.string(
        description = "1-2 concise sentences in Indonesian evaluating lighting, color, and mood of the photo",
      ),
      "filterName" to Schema.enumeration(
        values = PhotoFilter.entries.map { it.name },
        description = "Exact PhotoFilter enum name matching the desired look",
      ),
      "filterIntensity" to Schema.double(
        description = "Recommended filter strength between 0.35 and 1.0",
      ),
      "brightness" to Schema.integer(description = "Brightness offset from -40 to 40"),
      "contrast" to Schema.integer(description = "Contrast offset from -35 to 45"),
      "saturation" to Schema.integer(description = "Saturation offset from -50 to 45"),
      "warmth" to Schema.integer(description = "Color temperature warmth offset from -45 to 45"),
      "tint" to Schema.integer(description = "Green-magenta tint offset from -25 to 25"),
      "sharpen" to Schema.integer(description = "Sharpen amount from 0 to 45"),
      "fade" to Schema.integer(description = "Matte fade amount from 0 to 40"),
      "vignette" to Schema.integer(description = "Edge vignette amount from 0 to 50"),
      "suggestedCaption" to Schema.string(
        description = "Short aesthetic caption (2-6 words) in Indonesian or English suited for photo overlay",
      ),
      "suggestedFontStyle" to Schema.enumeration(
        values = TextFontStyle.entries.map { it.name },
        description = "Exact TextFontStyle enum name matching the caption tone",
      ),
    ),
  )

  private val systemPrompt = content {
    text(
      "You are an expert colorist and creative photo director inside the Lumina Photo mobile editor. " +
        "Inspect the submitted photo's exposure, shadows, highlights, skin tones, and atmosphere, plus the user's goal. " +
        "Recommend tasteful, cohesive adjustments (never blow out highlights or crush blacks excessively) " +
        "and a short stylish overlay caption.",
    )
  }

  private fun createRecipeConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = recipeSchema
    maxOutputTokens = 4096
    thinkingConfig = thinkingConfig {
      thinkingLevel = level
    }
  }

  private val primaryModel: GenerativeModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL_NAME,
      generationConfig = createRecipeConfig(ThinkingLevel.LOW),
      systemInstruction = systemPrompt,
    )
  }

  private val fallbackModel: GenerativeModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL_NAME,
      generationConfig = createRecipeConfig(ThinkingLevel.MINIMAL),
      systemInstruction = systemPrompt,
    )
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

  private suspend fun <T> runWithFallback(
    block: suspend (GenerativeModel) -> T,
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient failure; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
  }

  suspend fun analyzeAndSuggestRecipe(
    bitmap: Bitmap,
    userGoal: String,
    onStreamingChunk: (partialCharCount: Int) -> Unit,
  ): AiEditRecipe {
    val prepared = withContext(Dispatchers.Default) { scaleDownForGemini(bitmap, maxSide = 768) }
    val cleanGoal = userGoal.trim().ifEmpty { "Tingkatkan pencahayaan, warna, dan mood terbaik untuk foto ini." }
    val prompt = content {
      image(prepared)
      text(
        "Tujuan edit pengguna: \"$cleanGoal\".\n" +
          "Analisis foto ini dan berikan resep edit foto terstruktur beserta 1 saran teks caption singkat.",
      )
    }

    val jsonString = runWithFallback { model ->
      val buffer = StringBuilder()
      model.generateContentStream(prompt).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          buffer.append(delta)
          onStreamingChunk(buffer.length)
        }
      }
      buffer.toString()
    }

    if (jsonString.isBlank()) {
      throw IllegalStateException("Model mengembalikan respons kosong.")
    }

    return parseRecipeJson(jsonString)
  }

  private fun parseRecipeJson(rawJson: String): AiEditRecipe {
    val obj = JSONObject(rawJson)
    val filterEnum = runCatching {
      PhotoFilter.valueOf(obj.optString("filterName", PhotoFilter.VIVID.name))
    }.getOrDefault(PhotoFilter.VIVID)

    val fontEnum = runCatching {
      TextFontStyle.valueOf(obj.optString("suggestedFontStyle", TextFontStyle.MODERN.name))
    }.getOrDefault(TextFontStyle.MODERN)

    val adjustments = Adjustments(
      brightness = obj.optDouble("brightness", 0.0).toFloat().coerceIn(-50f, 50f),
      contrast = obj.optDouble("contrast", 0.0).toFloat().coerceIn(-50f, 50f),
      saturation = obj.optDouble("saturation", 0.0).toFloat().coerceIn(-60f, 60f),
      warmth = obj.optDouble("warmth", 0.0).toFloat().coerceIn(-60f, 60f),
      tint = obj.optDouble("tint", 0.0).toFloat().coerceIn(-35f, 35f),
      sharpen = obj.optDouble("sharpen", 0.0).toFloat().coerceIn(0f, 60f),
      fade = obj.optDouble("fade", 0.0).toFloat().coerceIn(0f, 50f),
      vignette = obj.optDouble("vignette", 0.0).toFloat().coerceIn(0f, 60f),
    )

    return AiEditRecipe(
      styleTitle = obj.optString("styleTitle", "Rekomendasi Studio").ifBlank { "Rekomendasi Studio" },
      analysisSummary = obj.optString("analysisSummary", "Penyesuaian warna dan pencahayaan seimbang.").ifBlank {
        "Penyesuaian warna dan pencahayaan seimbang."
      },
      filter = filterEnum,
      filterIntensity = obj.optDouble("filterIntensity", 0.78).toFloat().coerceIn(0.35f, 1f),
      adjustments = adjustments,
      suggestedCaption = obj.optString("suggestedCaption", "Lumina Moment").ifBlank { "Lumina Moment" },
      suggestedFontStyle = fontEnum,
    )
  }

  private fun scaleDownForGemini(source: Bitmap, maxSide: Int): Bitmap {
    val w = source.width.coerceAtLeast(1)
    val h = source.height.coerceAtLeast(1)
    val longest = maxOf(w, h)
    val scaled =
      if (longest > maxSide) {
        val ratio = maxSide.toFloat() / longest.toFloat()
        Bitmap.createScaledBitmap(
          source,
          (w * ratio).toInt().coerceAtLeast(1),
          (h * ratio).toInt().coerceAtLeast(1),
          true,
        )
      } else {
        source
      }
    return if (scaled.config != Bitmap.Config.ARGB_8888) {
      scaled.copy(Bitmap.Config.ARGB_8888, false)
    } else {
      scaled
    }
  }
}
