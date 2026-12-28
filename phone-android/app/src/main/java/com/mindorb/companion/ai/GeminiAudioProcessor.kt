package com.mindorb.companion.ai

import android.util.Base64
import com.mindorb.companion.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

class GeminiAudioProcessor(
    private val settings: SettingsRepository,
    private val client: OkHttpClient
) : AiProcessor {

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    override suspend fun analyzeVoiceSession(audioFile: File, ctx: VoiceContextSnapshot): AiAnalysisResult =
        withContext(Dispatchers.IO) {
            val apiKey = settings.geminiApiKey
            require(apiKey.isNotBlank()) { "未配置 Gemini API Key" }
            require(audioFile.exists() && audioFile.length() > 0) { "音频文件不存在或为空" }

            val audioBase64 = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
            val prompt = AiJsonParser.buildSessionPrompt(ctx)

            val payload = buildJsonObject {
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", prompt) })
                            add(buildJsonObject {
                                put("inline_data", buildJsonObject {
                                    put("mime_type", "audio/mp4")
                                    put("data", audioBase64)
                                })
                            })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("responseMimeType", "application/json")
                    put("temperature", 0.2)
                })
            }

            val rawText = callGemini(apiKey, settings.geminiModel, payload.toString())
            AiJsonParser.parseAnalysis(rawText)
        }

    override suspend fun generateDailyReview(promptInput: String): DailyReviewAiResult =
        withContext(Dispatchers.IO) {
            val apiKey = settings.geminiApiKey
            require(apiKey.isNotBlank()) { "未配置 Gemini API Key" }

            val payload = buildJsonObject {
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", promptInput) })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("responseMimeType", "application/json")
                    put("temperature", 0.3)
                })
            }

            val rawText = callGemini(apiKey, settings.geminiModel, payload.toString())
            AiJsonParser.parseDailyReview(rawText)
        }

    private fun callGemini(apiKey: String, model: String, bodyJson: String): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody(jsonType))
            .build()

        client.newCall(request).execute().use { resp ->
            val respBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gemini API 错误 (${resp.code}): ${respBody.take(240)}")
            }
            val root = Json.parseToJsonElement(respBody).jsonObject
            val candidates: JsonArray = root["candidates"]?.jsonArray
                ?: throw IllegalStateException("Gemini 响应缺少 candidates")
            val parts = candidates[0].jsonObject["content"]?.jsonObject?.get("parts")?.jsonArray
                ?: throw IllegalStateException("Gemini 响应缺少 parts")
            return parts[0].jsonObject["text"]?.jsonPrimitive?.content
                ?: throw IllegalStateException("Gemini 响应文本为空")
        }
    }
}
