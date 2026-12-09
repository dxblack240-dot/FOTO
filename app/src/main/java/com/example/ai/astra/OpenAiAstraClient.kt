package com.example.ai.astra

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.ai.bridge.StudioAiBridge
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
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "OpenAiAstraClient"
private const val OPENAI_CHAT_URL = "https://api.openai.com/v1/chat/completions"
private const val GEMINI_PRIMARY_MODEL = "gemini-4-hydrogen"
private const val GEMINI_FALLBACK_MODEL = "gemini-3.5-flash-lite"

enum class AstraEngineProvider(val label: String, val badge: String) {
  OPENAI_ASTRA("OpenAI Astra", "OpenAI API"),
  GEMINI_BRIDGE("Gemini Bridge", "Firebase AI (Tanpa Kunci)"),
}

enum class AstraModelTier(
  val modelId: String,
  val label: String,
  val subtitle: String,
  val isReasoningModel: Boolean,
) {
  GPT_5_4("gpt-5.4", "GPT-5.4 Astra", "Multimodal & direksi kreatif utama", false),
  GPT_4_1("gpt-4.1", "GPT-4.1 Studio", "Presisi instruksi & warna", false),
  GPT_4O("gpt-4o", "GPT-4o Omni", "Visi real-time serbaguna", false),
  O4_MINI("o4-mini", "o4-mini Astra", "Penalaran visual bertahap", true),
}

enum class AstraReasoningEffort(val apiValue: String, val label: String) {
  LOW("low", "Cepat"),
  MEDIUM("medium", "Seimbang"),
  HIGH("high", "Mendalam"),
}

enum class AstraQuickPersona(val label: String, val promptHint: String) {
  VISUAL_DIRECTOR("Sutradara", "Evaluasi pencahayaan, komposisi, dan atmosfer visual media ini."),
  OPUSCAR_CURATOR("Kurator Opuscar", "Pilih gaya Lemo Opuscar paling artistik dan jelaskan alasannya."),
  COLORIST_PRO("Colorist Pro", "Berikan resep koreksi eksposur, kontras, saturasi, dan tone sinematik."),
  SOCIAL_CAPTION("Caption & Ide", "Rekomendasikan konsep postingan serta caption singkat yang berkarakter."),
}

data class AstraHistoryTurn(
  val isUser: Boolean,
  val text: String,
)

object OpenAiAstraClient {

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .writeTimeout(25, TimeUnit.SECONDS)
      .build()
  }

  private val geminiPrimary by lazy {
    createGeminiBridgeModel(GEMINI_PRIMARY_MODEL, ThinkingLevel.LOW)
  }

  private val geminiFallback by lazy {
    createGeminiBridgeModel(GEMINI_FALLBACK_MODEL, ThinkingLevel.MINIMAL)
  }

  private fun createGeminiBridgeModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
      },
      systemInstruction = content { text(buildSystemPrompt("Astra Multimodal Studio (Gemini Bridge)")) },
    )

  fun isOpenAiKeyConfigured(): Boolean {
    val key = BuildConfig.OPENAI_API_KEY.trim()
    if (key.isEmpty()) return false
    if (key.startsWith("YOUR_", ignoreCase = true) || key.startsWith("MY_", ignoreCase = true)) {
      return false
    }
    return true
  }

  private fun buildSystemPrompt(identityLabel: String): String =
    """
    You are $identityLabel inside Lumina Studio (Photo & Video Editor with Lemo Opuscar).
    Speak warmly, sharply, and insightfully in Indonesian. Give structured creative guidance on lighting, framing, color grading, and Lemo Opuscar styling.
    ${StudioAiBridge.STUDIO_CAPABILITIES_PROMPT}

    Whenever your advice includes concrete studio edits for the user's Photo or Video, append ONE compact JSON block at the very end wrapped strictly in:
    <studio_action>{"target":"PHOTO|VIDEO","summary":"...","opuscarStyle":"...","opuscarIntensity":0.85,"photoFilter":"...","brightness":0,"contrast":0,"saturation":0,"captionText":"...","videoSpeed":1.0}</studio_action>
    Omit unused keys inside <studio_action>. If only answering a question without edits, omit <studio_action>.
    """.trimIndent()

  suspend fun streamOpenAiAstra(
    model: AstraModelTier,
    reasoningEffort: AstraReasoningEffort,
    persona: AstraQuickPersona,
    userPrompt: String,
    studioContext: String,
    history: List<AstraHistoryTurn>,
    attachedBitmap: Bitmap?,
    onStreamDelta: (accumulatedText: String) -> Unit,
  ): String =
    withContext(Dispatchers.IO) {
      val apiKey = BuildConfig.OPENAI_API_KEY.trim()
      if (!isOpenAiKeyConfigured()) {
        throw IllegalStateException(
          "OPENAI_API_KEY belum diatur di panel Secrets AI Studio. Tambahkan OPENAI_API_KEY atau alihkan ke Gemini Bridge untuk mencoba langsung.",
        )
      }

      val messagesJson = JSONArray()
      messagesJson.put(
        JSONObject().apply {
          put("role", "system")
          put("content", buildSystemPrompt("ChatGPT Astra (${model.label})"))
        },
      )

      history.takeLast(10).forEach { turn ->
        messagesJson.put(
          JSONObject().apply {
            put("role", if (turn.isUser) "user" else "assistant")
            put("content", turn.text)
          },
        )
      }

      val userText = "[Mode: ${persona.label}] [Konteks Studio: $studioContext]\n$userPrompt"
      val userMessageObj = JSONObject().put("role", "user")
      if (attachedBitmap != null) {
        val base64Jpeg = encodeBitmapBase64(attachedBitmap)
        val contentParts =
          JSONArray().apply {
            put(JSONObject().put("type", "text").put("text", userText))
            put(
              JSONObject().apply {
                put("type", "image_url")
                put(
                  "image_url",
                  JSONObject().apply {
                    put("url", "data:image/jpeg;base64,$base64Jpeg")
                    put("detail", "auto")
                  },
                )
              },
            )
          }
        userMessageObj.put("content", contentParts)
      } else {
        userMessageObj.put("content", userText)
      }
      messagesJson.put(userMessageObj)

      val payload =
        JSONObject().apply {
          put("model", model.modelId)
          put("messages", messagesJson)
          put("stream", true)
          if (model.isReasoningModel) {
            put("reasoning_effort", reasoningEffort.apiValue)
          }
        }

      val request =
        Request.Builder()
          .url(OPENAI_CHAT_URL)
          .addHeader("Authorization", "Bearer $apiKey")
          .addHeader("Content-Type", "application/json")
          .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
          .build()

      val buffer = StringBuilder()
      httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val errBody = response.body?.string().orEmpty()
          val parsedErr =
            runCatching {
              JSONObject(errBody).optJSONObject("error")?.optString("message").orEmpty()
            }.getOrDefault("")
          val msg =
            parsedErr.ifBlank { "OpenAI Astra error HTTP ${response.code}: ${response.message}" }
          throw IOException(msg)
        }

        val source = response.body?.source() ?: throw IOException("Respons streaming OpenAI kosong.")
        while (!source.exhausted()) {
          currentCoroutineContext().ensureActive()
          val line = source.readUtf8Line() ?: break
          if (!line.startsWith("data:")) continue
          val dataPart = line.removePrefix("data:").trim()
          if (dataPart == "[DONE]") break
          if (dataPart.isEmpty()) continue

          val chunkJson = runCatching { JSONObject(dataPart) }.getOrNull() ?: continue
          val deltaText =
            chunkJson
              .optJSONArray("choices")
              ?.optJSONObject(0)
              ?.optJSONObject("delta")
              ?.optString("content", "")
              .orEmpty()
          if (deltaText.isNotEmpty()) {
            buffer.append(deltaText)
            onStreamDelta(buffer.toString())
          }
        }
      }

      if (buffer.isBlank()) {
        throw IOException("OpenAI Astra mengembalikan respons kosong.")
      }
      buffer.toString()
    }

  suspend fun streamGeminiBridgeAstra(
    persona: AstraQuickPersona,
    userPrompt: String,
    studioContext: String,
    history: List<AstraHistoryTurn>,
    attachedBitmap: Bitmap?,
    onStreamDelta: (accumulatedText: String) -> Unit,
  ): String {
    val geminiHistory: List<Content> =
      history.takeLast(10).map { turn ->
        content(if (turn.isUser) "user" else "model") { text(turn.text) }
      }
    val userContent =
      content("user") {
        if (attachedBitmap != null) image(attachedBitmap)
        text("[Mode Astra: ${persona.label}] [Konteks Studio: $studioContext]\n$userPrompt")
      }

    suspend fun runModel(model: GenerativeModel): String {
      val chat = model.startChat(history = geminiHistory)
      val buffer = StringBuilder()
      chat.sendMessageStream(userContent).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          buffer.append(delta)
          onStreamDelta(buffer.toString())
        }
      }
      return buffer.toString()
    }

    return try {
      withTimeout(25_000L) { runModel(geminiPrimary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Gemini Bridge primary timed out; falling back", e)
      withTimeout(35_000L) { runModel(geminiFallback) }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val isTransient =
        e is RequestTimeoutException ||
          e is QuotaExceededException ||
          (e is ServerException && !"app check".let { it in e.message.orEmpty().lowercase() } &&
            Regex("\\b(?:429|503|504)\\b").containsMatchIn(e.message.orEmpty()))
      if (!isTransient) throw e
      Log.w(TAG, "Gemini Bridge primary transient failure; falling back", e)
      withTimeout(35_000L) { runModel(geminiFallback) }
    }
  }

  private fun encodeBitmapBase64(bitmap: Bitmap): String {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
  }
}
