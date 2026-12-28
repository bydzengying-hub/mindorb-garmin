package com.mindorb.companion.engine

import com.mindorb.companion.data.db.MindOrbDao
import java.util.Calendar
import kotlin.math.min
import kotlin.math.roundToInt

data class CompositeEnergyResult(
    val score: Int,
    val level: String, // "flow" | "steady" | "low" | "critical"
    val bodyBattery: Int,
    val stress: Int
)

class EnergyScoreEngine(private val dao: MindOrbDao) {

    suspend fun computeCurrentScore(
        latestBb: Int?,
        latestStress: Int?,
        nowMs: Long = System.currentTimeMillis()
    ): CompositeEnergyResult {
        val bb = (latestBb?.takeIf { it in 0..100 }) ?: 60
        val stress = (latestStress?.takeIf { it in 0..100 }) ?: 30

        val dayStartMs = startOfTodayMs(nowMs)
        val oneHourAgoMs = nowMs - 3600_000L
        val twoHoursAgoMs = nowMs - 2 * 3600_000L

        // Recent 1h stress average if available
        val recentSamples = dao.getTelemetrySince(oneHourAgoMs)
        val validStresses = recentSamples.mapNotNull { it.stressAvg?.takeIf { s -> s in 0..100 } }
        val avgStress1h = if (validStresses.isNotEmpty()) {
            validStresses.average()
        } else {
            stress.toDouble()
        }

        val physioBaseline = 0.70 * bb + 0.30 * (100.0 - avgStress1h)

        // Meeting load penalty: -4 per full 60 min today, max -15
        val todaySessions = dao.getVoiceSessionsSince(dayStartMs)
        val totalMeetingMin = todaySessions
            .filter { it.mode == "meeting" }
            .sumOf { it.durationSec } / 60
        val meetingPenalty = min((totalMeetingMin / 60) * 4, 15)

        // Overdue / pending commitment penalty: -3 per overdue item (older than 24h), max -10
        val pending = dao.getPendingCommitments(limit = 30)
        val overdueCount = pending.count { (it.dueTs != null && it.dueTs < nowMs) || (nowMs - it.createdTs > 24 * 3600_000L) }
        val commitmentPenalty = min(overdueCount * 3, 10)

        // Subjective tag adjustment from last 2 hours
        val recentTags = dao.getBookmarksSince(twoHoursAgoMs)
        val latestMoodTag = recentTags.firstOrNull { it.tagType in setOf("flow", "drain", "rest") }
        val moodDelta = when (latestMoodTag?.tagType) {
            "flow" -> 5
            "drain", "rest" -> -8
            else -> 0
        }

        val raw = (physioBaseline - meetingPenalty - commitmentPenalty + moodDelta).roundToInt()
        val score = raw.coerceIn(0, 100)
        val level = when {
            score >= 75 -> "flow"
            score >= 50 -> "steady"
            score >= 25 -> "low"
            else -> "critical"
        }

        return CompositeEnergyResult(
            score = score,
            level = level,
            bodyBattery = bb,
            stress = avgStress1h.roundToInt().coerceIn(0, 100)
        )
    }

    private fun startOfTodayMs(nowMs: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
