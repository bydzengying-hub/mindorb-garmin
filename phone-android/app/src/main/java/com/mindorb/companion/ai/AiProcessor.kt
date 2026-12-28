package com.mindorb.companion.ai

import com.mindorb.companion.data.prefs.AiMode
import com.mindorb.companion.data.prefs.SettingsRepository
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

interface AiProcessor {
    suspend fun analyzeVoiceSession(audioFile: File, ctx: VoiceContextSnapshot): AiAnalysisResult
    suspend fun generateDailyReview(promptInput: String): DailyReviewAiResult
}

object AiJsonParser {
    private val json = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun stripCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("```")) {
            val firstNewline = trimmed.indexOf('\n')
            val lastFence = trimmed.lastIndexOf("```")
            if (firstNewline > 0 && lastFence > firstNewline) {
                return trimmed.substring(firstNewline + 1, lastFence).trim()
            }
        }
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return trimmed.substring(firstBrace, lastBrace + 1)
        }
        return trimmed
    }

    fun parseAnalysis(raw: String): AiAnalysisResult {
        val cleaned = stripCodeFences(raw)
        return json.decodeFromString(AiAnalysisResult.serializer(), cleaned)
    }

    fun parseDailyReview(raw: String): DailyReviewAiResult {
        val cleaned = stripCodeFences(raw)
        return json.decodeFromString(DailyReviewAiResult.serializer(), cleaned)
    }

    fun buildSessionPrompt(ctx: VoiceContextSnapshot): String {
        val memoryBlock = if (ctx.recentMemories.isEmpty()) {
            "无近期历史记录"
        } else {
            ctx.recentMemories.joinToString("\n- ", prefix = "- ")
        }
        val marks = if (ctx.bookmarkOffsetsSec.isEmpty()) {
            "无"
        } else {
            ctx.bookmarkOffsetsSec.joinToString(", ") { "${it}s" }
        }
        return """
            你是用户的个人认知成长教练「MindOrb 心力球」。
            录音模式: ${ctx.mode} (quick_memo=灵感速记, meeting=会议/对话)。
            录音前后身体电量: ${ctx.startBb ?: "未知"} -> ${ctx.endBb ?: "未知"}。
            用户在手表上按下的重点时间戳(秒): $marks。
            近期记忆上下文:
            $memoryBlock

            请基于音频/转写内容，严格输出合法 JSON（不要 markdown 代码块之外的文字）：
            {
              "transcript": "完整中文转写文本",
              "summary": "不超过28字的一句话核心摘要（适合手表端弹窗）",
              "commitments": ["提取的待办或对他人的承诺，每条不超过20字"],
              "topic_tags": ["主题标签1", "主题标签2"],
              "energy_impact": "positive 或 neutral 或 draining"
            }
        """.trimIndent()
    }
}

class AiProcessorFactory(private val settings: SettingsRepository) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    fun create(): AiProcessor {
        return when (settings.aiMode) {
            AiMode.GEMINI_AUDIO -> GeminiAudioProcessor(settings, httpClient)
            AiMode.ASR_PLUS_LLM -> OpenAiCompatProcessor(settings, httpClient)
        }
    }
}
