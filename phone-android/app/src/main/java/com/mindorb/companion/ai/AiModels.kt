package com.mindorb.companion.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AiAnalysisResult(
    val transcript: String = "",
    val summary: String = "",
    val commitments: List<String> = emptyList(),
    @SerialName("topic_tags") val topicTags: List<String> = emptyList(),
    @SerialName("energy_impact") val energyImpact: String = "neutral" // "positive" | "neutral" | "draining"
)

@Serializable
data class DailyReviewAiResult(
    @SerialName("review_md") val reviewMd: String = "",
    @SerialName("key_patterns") val keyPatterns: String = ""
)

data class VoiceContextSnapshot(
    val mode: String,
    val startBb: Int?,
    val endBb: Int?,
    val recentMemories: List<String>,
    val bookmarkOffsetsSec: List<Int>
)
