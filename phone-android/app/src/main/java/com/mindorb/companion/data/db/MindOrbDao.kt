package com.mindorb.companion.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MindOrbDao {

    // Telemetry
    @Insert
    suspend fun insertTelemetry(sample: TelemetrySampleEntity): Long

    @Query("SELECT * FROM telemetry_samples ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestTelemetry(): TelemetrySampleEntity?

    @Query("SELECT * FROM telemetry_samples ORDER BY timestamp DESC LIMIT 1")
    fun observeLatestTelemetry(): Flow<TelemetrySampleEntity?>

    @Query("SELECT * FROM telemetry_samples WHERE timestamp >= :sinceTs ORDER BY timestamp DESC")
    suspend fun getTelemetrySince(sinceTs: Long): List<TelemetrySampleEntity>

    // Voice Sessions
    @Insert
    suspend fun insertVoiceSession(session: VoiceSessionEntity): Long

    @Update
    suspend fun updateVoiceSession(session: VoiceSessionEntity)

    @Query("SELECT * FROM voice_sessions WHERE id = :id")
    suspend fun getVoiceSessionById(id: Long): VoiceSessionEntity?

    @Query("SELECT * FROM voice_sessions WHERE status = 'failed_retry' AND audio_deleted = 0")
    suspend fun getRetryableVoiceSessions(): List<VoiceSessionEntity>

    @Query("SELECT * FROM voice_sessions WHERE status = 'done' AND audio_deleted = 0 AND audio_path IS NOT NULL")
    suspend fun getRetainedAudioSessions(): List<VoiceSessionEntity>

    @Query("SELECT * FROM voice_sessions WHERE start_ts >= :sinceTs ORDER BY start_ts DESC")
    suspend fun getVoiceSessionsSince(sinceTs: Long): List<VoiceSessionEntity>

    @Query("SELECT * FROM voice_sessions ORDER BY start_ts DESC LIMIT 30")
    fun observeRecentVoiceSessions(): Flow<List<VoiceSessionEntity>>

    // Bookmarks & Subjective Tags
    @Insert
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("SELECT COUNT(*) FROM bookmarks WHERE session_id = :sessionId AND tag_type = 'highlight'")
    suspend fun countHighlightsForSession(sessionId: Long): Int

    @Query("SELECT * FROM bookmarks WHERE created_ts >= :sinceTs ORDER BY created_ts DESC")
    suspend fun getBookmarksSince(sinceTs: Long): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks ORDER BY created_ts DESC LIMIT 40")
    fun observeRecentBookmarks(): Flow<List<BookmarkEntity>>

    // Commitments
    @Insert
    suspend fun insertCommitments(items: List<CommitmentEntity>)

    @Query("SELECT * FROM commitments WHERE status = 'pending' ORDER BY created_ts DESC LIMIT :limit")
    suspend fun getPendingCommitments(limit: Int = 10): List<CommitmentEntity>

    @Query("SELECT * FROM commitments WHERE status = 'pending' ORDER BY created_ts DESC")
    fun observePendingCommitments(): Flow<List<CommitmentEntity>>

    @Query("UPDATE commitments SET status = 'done', completed_ts = :doneTs WHERE id = :id")
    suspend fun markCommitmentDone(id: Long, doneTs: Long): Int

    @Query("SELECT COUNT(*) FROM commitments WHERE status = 'pending'")
    suspend fun countPendingCommitments(): Int

    // Memory Notes
    @Insert
    suspend fun insertMemoryNote(note: MemoryNoteEntity): Long

    @Query("SELECT * FROM memory_notes ORDER BY created_ts DESC LIMIT :limit")
    suspend fun getRecentMemoryNotes(limit: Int = 10): List<MemoryNoteEntity>

    @Query("SELECT * FROM memory_notes ORDER BY created_ts DESC LIMIT 20")
    fun observeRecentMemoryNotes(): Flow<List<MemoryNoteEntity>>

    // Daily Reviews
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyReview(review: DailyReviewEntity)

    @Query("SELECT * FROM daily_reviews ORDER BY date_key DESC LIMIT 14")
    fun observeDailyReviews(): Flow<List<DailyReviewEntity>>

    @Query("SELECT * FROM daily_reviews WHERE date_key = :dateKey LIMIT 1")
    suspend fun getDailyReviewByDate(dateKey: String): DailyReviewEntity?
}
