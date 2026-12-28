package com.mindorb.companion.engine

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mindorb.companion.ai.AiProcessorFactory
import com.mindorb.companion.data.db.DailyReviewEntity
import com.mindorb.companion.data.db.MindOrbDatabase
import com.mindorb.companion.data.prefs.SettingsRepository
import com.mindorb.companion.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

interface ReminderPlugin {
    val id: String
    val name: String
    fun isEnabled(settings: SettingsRepository): Boolean
    suspend fun evaluate(context: Context, db: MindOrbDatabase, settings: SettingsRepository)
}

class CommitmentDuePlugin : ReminderPlugin {
    override val id: String = "commitment_due"
    override val name: String = "承诺到期主动提醒 (二期)"
    override fun isEnabled(settings: SettingsRepository): Boolean = settings.pluginCommitmentDue
    override suspend fun evaluate(context: Context, db: MindOrbDatabase, settings: SettingsRepository) {
        // Phase 2 slot: check commitments with dueTs approaching and notify wrist
    }
}

class PreMeetingBriefPlugin : ReminderPlugin {
    override val id: String = "pre_meeting_brief"
    override val name: String = "会前历史记忆简报 (二期)"
    override fun isEnabled(settings: SettingsRepository): Boolean = settings.pluginPreMeetingBrief
    override suspend fun evaluate(context: Context, db: MindOrbDatabase, settings: SettingsRepository) {
        // Phase 2 slot: inspect calendar events and push related memory_notes before meetings
    }
}

class ProactiveAlertEngine(
    private val context: Context,
    private val db: MindOrbDatabase,
    private val settings: SettingsRepository
) {
    companion object {
        const val CHANNEL_ALERTS = "mindorb_wrist_alerts"
        private const val DRAIN_COOLDOWN_MS = 3 * 3600_000L
    }

    private val dao = db.dao()
    private val plugins: List<ReminderPlugin> = listOf(
        CommitmentDuePlugin(),
        PreMeetingBriefPlugin()
    )

    init {
        ensureNotificationChannel()
    }

    fun notifyPostRecordingSummary(mode: String, summary: String, commitmentCount: Int) {
        if (!settings.alertPostRecording) return
        val title = if (mode == "quick_memo") "灵感速记摘要" else "会议录音摘要"
        val suffix = if (commitmentCount > 0) "（提取 ${commitmentCount} 条待办）" else ""
        val text = (summary.ifBlank { "已完成转写并删除原音频" }) + suffix
        postWristNotification(id = (System.currentTimeMillis() % 100000).toInt() + 2000, title = title, body = text)
    }

    suspend fun evaluateTelemetryAlerts(nowMs: Long = System.currentTimeMillis()) {
        if (settings.alertEnergyDrain && !isQuietHours(nowMs)) {
            if (nowMs - settings.lastDrainAlertTs >= DRAIN_COOLDOWN_MS) {
                val recent = dao.getTelemetrySince(nowMs - 45 * 60_000L).take(2)
                if (recent.size >= 2 && recent.all {
                        (it.stressAvg ?: 0) >= 65 && (it.bodyBattery ?: 100) <= 25
                    }
                ) {
                    settings.lastDrainAlertTs = nowMs
                    postWristNotification(
                        id = 1002,
                        title = "心力预警：压力持续偏高",
                        body = "连续压力>=65 且电量<=25，建议起身喝水、深呼吸3分钟或暂缓高风险决策。"
                    )
                }
            }
        }

        // Evaluate Phase 2 optional plugins if toggled on
        for (plugin in plugins) {
            if (plugin.isEnabled(settings)) {
                plugin.evaluate(context, db, settings)
            }
        }
    }

    suspend fun generateAndNotifyDailyReview(nowMs: Long = System.currentTimeMillis()): DailyReviewEntity {
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(nowMs))
        val dayStartMs = startOfTodayMs(nowMs)

        val telemetry = dao.getTelemetrySince(dayStartMs)
        val sessions = dao.getVoiceSessionsSince(dayStartMs)
        val bookmarks = dao.getBookmarksSince(dayStartMs)
        val pending = dao.getPendingCommitments(limit = 10)

        val avgScore = if (telemetry.isNotEmpty()) telemetry.map { it.compositeScore }.average().toInt() else 60
        val minBb = telemetry.mapNotNull { it.bodyBattery?.takeIf { b -> b >= 0 } }.minOrNull() ?: 0
        val totalVoiceMin = sessions.sumOf { it.durationSec } / 60

        val prompt = buildString {
            appendLine("日期: $dateKey")
            appendLine("今日平均心力分: $avgScore，最低身体电量: $minBb，录音总时长: ${totalVoiceMin} 分钟。")
            appendLine("今日语音记录摘要:")
            if (sessions.isEmpty()) appendLine("- 无语音记录")
            sessions.forEach { appendLine("- [${it.mode}] ${it.summary.ifBlank { it.transcript.take(60) }} (能量影响:${it.energyImpact})") }
            appendLine("今日状态标记:")
            if (bookmarks.isEmpty()) appendLine("- 无标记")
            bookmarks.forEach { appendLine("- ${it.tagType} (BB:${it.bb ?: "-"}, 压:${it.stress ?: "-"})") }
            appendLine("当前未完成承诺(${pending.size}条):")
            pending.forEach { appendLine("- ${it.title}") }
            appendLine()
            appendLine("""请输出严格 JSON：{"review_md":"3句精炼中文复盘（结合生理耗能与今日产出，并给明天1条建议）","key_patterns":"一句话关键规律"}""")
        }

        val aiResult = runCatching {
            AiProcessorFactory(settings).create().generateDailyReview(prompt)
        }.getOrNull()

        val reviewMd = aiResult?.reviewMd?.takeIf { it.isNotBlank() }
            ?: "今日平均心力 $avgScore 分（最低电量 $minBb），完成 ${sessions.size} 段语音记录，当前待办 ${pending.size} 项。注意在高压时段保留恢复窗口。"
        val patterns = aiResult?.keyPatterns?.takeIf { it.isNotBlank() }
            ?: "生理基准与认知记录已同步归档"

        val entity = DailyReviewEntity(
            dateKey = dateKey,
            avgScore = avgScore,
            minBb = minBb,
            totalVoiceMin = totalVoiceMin,
            aiReviewMd = reviewMd,
            keyPatterns = patterns,
            createdTs = nowMs
        )
        dao.upsertDailyReview(entity)

        if (settings.alertDailyReview) {
            postWristNotification(
                id = 1003,
                title = "今日心力复盘 (均分 $avgScore)",
                body = reviewMd.take(120)
            )
        }
        return entity
    }

    private fun isQuietHours(nowMs: Long): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return hour >= 23 || hour < 7 || (hour == 7 && minute < 30)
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

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ALERTS,
                "心力球手腕提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "录音摘要、心力耗竭预警与每日复盘通知（可在 Garmin Connect 开启同步）"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun postWristNotification(id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, notification)
    }
}
