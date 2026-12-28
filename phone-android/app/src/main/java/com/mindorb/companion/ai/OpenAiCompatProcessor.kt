package com.mindorb.companion.ai

import com.mindorb.companion.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

class OpenAiCompatProcessor(
    private val settings: SettingsRepository,
    private val client: OkHttpClient
) : AiProcessor {

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val audioType = "audio/mp4".toMediaType()

    override suspend fun analyzeVoiceSession(audioFile: File, ctx: VoiceContextSnapshot): AiAnalysisResult =
        withContext(Dispatchers.IO) {
            val transcript = transcribeAudio(audioFile)
            val llmKey = settings.llmApiKey
            require(llmKey.isNotBlank()) { "未配置 LLM API Key" }

            val systemPrompt = AiJsonParser.buildSessionPrompt(ctx)
            val userContent = "以下是语音转写文本，请完成结构化提炼并保留完整 transcript：\n\n$transcript"

            val rawJson = callChatCompletion(
                baseUrl = settings.llmBaseUrl,
                apiKey = llmKey,
                model = settings.llmModel,
                systemPrompt = systemPrompt,
                userPrompt = userContent
            )
            val parsed = AiJsonParser.parseAnalysis(rawJson)
            if (parsed.transcript.isBlank()) parsed.copy(transcript = transcript) else parsed
        }

    override suspend fun generateDailyReview(promptInput: String): DailyReviewAiResult =
        withContext(Dispatchers.IO) {
            val llmKey = settings.llmApiKey
            require(llmKey.isNotBlank()) { "未配置 LLM API Key" }

            val rawJson = callChatCompletion(
                baseUrl = settings.llmBaseUrl,
                apiKey = llmKey,
                model = settings.llmModel,
                systemPrompt = "你是个人心力与成长复盘教练，请严格输出合法 JSON。",
                userPrompt = promptInput
            )
            AiJsonParser.parseDailyReview(rawJson)
        }

    private fun transcribeAudio(audioFile: File): String {
        val asrKey = settings.asrApiKey
        require(asrKey.isNotBlank()) { "未配置语音转写 (ASR) API Key" }
        require(audioFile.exists() && audioFile.length() > 0) { "音频文件不存在或为空" }

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", audioFile.name, audioFile.asRequestBody(audioType))
            .addFormDataPart("model", settings.asrModel)
            .addFormDataPart("language", "zh")
            .build()

        val request = Request.Builder()
            .url("${settings.asrBaseUrl}/audio/transcriptions")
            .header("Authorization", "Bearer $asrKey")
            .post(multipart)
            .build()

        client.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("ASR 错误 (${resp.code}): ${body.take(240)}")
            }
            val obj = Json.parseToJsonElement(body).jsonObject
            return obj["text"]?.jsonPrimitive?.content?.trim().orEmpty()
        }
    }

    private fun callChatCompletion(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("response_format", buildJsonObject { put("type", "json_object") })
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }

        val request = Request.Builder()
            .url("$baseUrl/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(jsonType))
            .build()

        client.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("LLM 错误 (${resp.code}): ${body.take(240)}")
            }
            val root = Json.parseToJsonElement(body).jsonObject
            val choices = root["choices"]?.jsonArray
                ?: throw IllegalStateException("LLM 响应缺少 choices")
            return choices[0].jsonObject["message"]?.jsonObject?.get("content")?.jsonPrimitive?.content
                ?: throw IllegalStateException("LLM 响应内容为空")
        }
    }
}
