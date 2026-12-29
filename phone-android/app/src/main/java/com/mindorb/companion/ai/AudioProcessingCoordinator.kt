package com.mindorb.companion.ai

import android.content.Context
import androidx.room.withTransaction
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.mindorb.companion.data.db.CommitmentEntity
import com.mindorb.companion.data.db.MemoryNoteEntity
import com.mindorb.companion.data.db.MindOrbDatabase
import com.mindorb.companion.data.db.VoiceSessionEntity
import com.mindorb.companion.data.prefs.SettingsRepository
import com.mindorb.companion.engine.ProactiveAlertEngine
import com.mindorb.companion.worker.AudioCleanupWorker
import com.mindorb.companion.worker.RetryTranscriptionWorker
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class AudioProcessingCoordinator(
    private val context: Context,
    private val db: MindOrbDatabase,
    private val settings: SettingsRepository,
    private val alertEngine: ProactiveAlertEngine
) {
    private val dao = db.dao()
    private val processorFactory = AiProcessorFactory(settings)

    suspend fun processRecordedSession(sessionId: Long, audioFile: File): Result<AiAnalysisResult> {
        val session = dao.getVoiceSessionById(sessionId)
            ?: return Result.failure(IllegalArgumentException("Session $sessionId not found"))

        return try {
            val recentMemories = dao.getRecentMemoryNotes(limit = 5).map { it.content }
            val bookmarks = dao.getBookmarksSince(session.startTs)
                .filter { it.sessionId == sessionId }
                .mapNotNull { it.offsetSec }

            val ctx = VoiceContextSnapshot(
                mode = session.mode,
                startBb = session.startBb,
                endBb = session.endBb,
                recentMemories = recentMemories,
                bookmarkOffsetsSec = bookmarks
            )

            val result = processorFactory.create().analyzeVoiceSession(audioFile, ctx)
            val nowMs = System.currentTimeMillis()

            // Privacy Safety Gate: commit DB transaction BEFORE deleting raw audio
            db.withTransaction {
                dao.updateVoiceSession(
                    session.copy(
                        transcript = result.transcript,
                        summary = result.summary,
                        energyImpact = result.energyImpact,
                        status = "done"
                    )
                )

                if (result.commitments.isNotEmpty()) {
                    val commitmentRows = result.commitments
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .map { title ->
                            CommitmentEntity(
                                sessionId = sessionId,
                                title = title.take(24),
                                detail = title,
                                status = "pending",
                                createdTs = nowMs
                            )
                        }
                    if (commitmentRows.isNotEmpty()) {
                        dao.insertCommitments(commitmentRows)
                    }
                }

                if (result.summary.isNotBlank()) {
                    dao.insertMemoryNote(
                        MemoryNoteEntity(
                            topicTags = Json.encodeToString(result.topicTags),
                            content = result.summary,
                            relatedSessionIds = Json.encodeToString(listOf(sessionId)),
                            createdTs = nowMs
                        )
                    )
                }
            }

            // Privacy Safety Gate: apply configured retention policy after DB commit
            val retentionHours = settings.audioRetentionHours.coerceAtLeast(0)
            val updated = dao.getVoiceSessionById(sessionId)
            if (retentionHours <= 0) {
                val deleted = if (audioFile.exists()) audioFile.delete() else true
                if (updated != null) {
                    dao.updateVoiceSession(
                        updated.copy(
                            audioDeleted = deleted,
                            audioPath = if (deleted) null else updated.audioPath
                        )
                    )
                }
            } else {
                if (updated != null) {
                    dao.updateVoiceSession(
                        updated.copy(
                            audioDeleted = !audioFile.exists(),
                            audioPath = if (audioFile.exists()) audioFile.absolutePath else null
                        )
                    )
                }
                AudioCleanupWorker.schedulePeriodic(context)
                AudioCleanupWorker.cleanupExpiredAudio(context, db, settings, nowMs)
            }

            alertEngine.notifyPostRecordingSummary(
                mode = session.mode,
                summary = result.summary,
                commitmentCount = result.commitments.size
            )

            Result.success(result)
        } catch (e: Exception) {
            dao.updateVoiceSession(
                session.copy(
                    status = "failed_retry",
                    audioPath = audioFile.absolutePath,
                    summary = "待联网/配置Key后重试: ${e.message?.take(40) ?: "失败"}"
                )
            )
            scheduleRetryWorker()
            Result.failure(e)
        }
    }

    private fun scheduleRetryWorker() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<RetryTranscriptionWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "mindorb_retry_transcription",
            ExistingWorkPolicy.REPLACE,
            req
        )
    }
}
