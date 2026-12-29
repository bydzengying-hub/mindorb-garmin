package com.mindorb.companion.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mindorb.companion.ai.AudioProcessingCoordinator
import com.mindorb.companion.data.db.MindOrbDatabase
import com.mindorb.companion.data.prefs.SettingsRepository
import com.mindorb.companion.engine.ProactiveAlertEngine
import java.io.File
import java.util.Calendar
import java.util.concurrent.TimeUnit

class RetryTranscriptionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = MindOrbDatabase.getInstance(applicationContext)
        val settings = SettingsRepository(applicationContext)
        val alertEngine = ProactiveAlertEngine(applicationContext, db, settings)
        val coordinator = AudioProcessingCoordinator(applicationContext, db, settings, alertEngine)

        val pending = db.dao().getRetryableVoiceSessions()
        var anyFailed = false
        for (session in pending) {
            val path = session.audioPath ?: continue
            val file = File(path)
            if (!file.exists()) {
                db.dao().updateVoiceSession(session.copy(status = "done", audioDeleted = true, audioPath = null))
                continue
            }
            val res = coordinator.processRecordedSession(session.id, file)
            if (res.isFailure) {
                anyFailed = true
            }
        }
        return if (anyFailed) Result.retry() else Result.success()
    }
}

class AudioCleanupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = MindOrbDatabase.getInstance(applicationContext)
        val settings = SettingsRepository(applicationContext)
        cleanupExpiredAudio(applicationContext, db, settings)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "mindorb_audio_cleanup_worker"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<AudioCleanupWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        suspend fun cleanupExpiredAudio(
            context: Context,
            db: MindOrbDatabase,
            settings: SettingsRepository,
            nowMs: Long = System.currentTimeMillis()
        ): Int {
            val dao = db.dao()
            val retentionHours = settings.audioRetentionHours.coerceAtLeast(0)
            val retentionMs = retentionHours * 3600_000L
            val retained = dao.getRetainedAudioSessions()
            val activePaths = mutableSetOf<String>()
            var deletedCount = 0

            for (session in retained) {
                val path = session.audioPath ?: continue
                val file = File(path)
                val refTs = session.endTs ?: session.startTs
                val expired = retentionHours <= 0 || (nowMs - refTs >= retentionMs)
                if (expired) {
                    val deleted = if (file.exists()) file.delete() else true
                    if (deleted) {
                        dao.updateVoiceSession(session.copy(audioDeleted = true, audioPath = null))
                        deletedCount++
                    } else {
                        activePaths.add(file.absolutePath)
                    }
                } else if (!file.exists()) {
                    dao.updateVoiceSession(session.copy(audioDeleted = true, audioPath = null))
                    deletedCount++
                } else {
                    activePaths.add(file.absolutePath)
                }
            }

            // Also keep retryable session files untouched while cleaning orphaned .m4a files
            val retryPaths = dao.getRetryableVoiceSessions().mapNotNull { it.audioPath }.toSet()
            val keepPaths = activePaths + retryPaths
            val orphanCutoffMs = nowMs - retentionHours.coerceAtLeast(24) * 3600_000L
            val audioDir = File(context.filesDir, "pending_audio")
            audioDir.listFiles()?.forEach { file ->
                if (file.isFile &&
                    file.extension.equals("m4a", ignoreCase = true) &&
                    file.absolutePath !in keepPaths &&
                    file.lastModified() <= orphanCutoffMs
                ) {
                    if (file.delete()) {
                        deletedCount++
                    }
                }
            }

            return deletedCount
        }
    }
}

class DailyReviewWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = MindOrbDatabase.getInstance(applicationContext)
        val settings = SettingsRepository(applicationContext)
        if (!settings.alertDailyReview) return Result.success()

        val alertEngine = ProactiveAlertEngine(applicationContext, db, settings)
        alertEngine.generateAndNotifyDailyReview()
        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "mindorb_daily_review_worker"

        fun scheduleDaily(context: Context, hour: Int, minute: Int) {
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now.timeInMillis) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            val initialDelayMs = (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
            val request = PeriodicWorkRequestBuilder<DailyReviewWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
