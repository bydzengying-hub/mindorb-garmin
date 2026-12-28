package com.mindorb.companion.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "telemetry_samples",
    indices = [Index(value = ["timestamp"])]
)
data class TelemetrySampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    @ColumnInfo(name = "body_battery") val bodyBattery: Int?,
    @ColumnInfo(name = "stress_avg") val stressAvg: Int?,
    @ColumnInfo(name = "stress_max") val stressMax: Int?,
    @ColumnInfo(name = "heart_rate") val heartRate: Int?,
    @ColumnInfo(name = "composite_score") val compositeScore: Int
)

@Entity(
    tableName = "voice_sessions",
    indices = [Index(value = ["start_ts"])]
)
data class VoiceSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: String, // "quick_memo" | "meeting"
    @ColumnInfo(name = "start_ts") val startTs: Long,
    @ColumnInfo(name = "end_ts") val endTs: Long? = null,
    @ColumnInfo(name = "duration_sec") val durationSec: Int = 0,
    @ColumnInfo(name = "audio_deleted") val audioDeleted: Boolean = false,
    @ColumnInfo(name = "audio_path") val audioPath: String? = null,
    val transcript: String = "",
    val summary: String = "",
    @ColumnInfo(name = "energy_impact") val energyImpact: String = "neutral", // "positive" | "neutral" | "draining"
    @ColumnInfo(name = "start_bb") val startBb: Int? = null,
    @ColumnInfo(name = "end_bb") val endBb: Int? = null,
    val status: String = "recording" // "recording" | "pending_ai" | "done" | "failed_retry"
)

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["created_ts"])]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long? = null,
    @ColumnInfo(name = "tag_type") val tagType: String, // "highlight" | "flow" | "drain" | "lesson" | "rest"
    @ColumnInfo(name = "offset_sec") val offsetSec: Int? = null,
    @ColumnInfo(name = "created_ts") val createdTs: Long,
    val bb: Int? = null,
    val stress: Int? = null,
    val note: String? = null
)

@Entity(
    tableName = "commitments",
    indices = [Index(value = ["status"])]
)
data class CommitmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long? = null,
    val title: String,
    val detail: String = "",
    @ColumnInfo(name = "due_ts") val dueTs: Long? = null,
    val status: String = "pending", // "pending" | "done" | "dismissed"
    @ColumnInfo(name = "created_ts") val createdTs: Long,
    @ColumnInfo(name = "completed_ts") val completedTs: Long? = null
)

@Entity(
    tableName = "memory_notes",
    indices = [Index(value = ["created_ts"])]
)
data class MemoryNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "topic_tags") val topicTags: String, // JSON array string
    val content: String,
    @ColumnInfo(name = "related_session_ids") val relatedSessionIds: String, // JSON array string
    @ColumnInfo(name = "created_ts") val createdTs: Long
)

@Entity(tableName = "daily_reviews")
data class DailyReviewEntity(
    @PrimaryKey @ColumnInfo(name = "date_key") val dateKey: String, // YYYY-MM-DD
    @ColumnInfo(name = "avg_score") val avgScore: Int,
    @ColumnInfo(name = "min_bb") val minBb: Int,
    @ColumnInfo(name = "total_voice_min") val totalVoiceMin: Int,
    @ColumnInfo(name = "ai_review_md") val aiReviewMd: String,
    @ColumnInfo(name = "key_patterns") val keyPatterns: String,
    @ColumnInfo(name = "created_ts") val createdTs: Long
)
