package com.mindorb.companion.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.mindorb.companion.ai.AudioProcessingCoordinator
import com.mindorb.companion.data.db.MindOrbDatabase
import com.mindorb.companion.data.db.VoiceSessionEntity
import com.mindorb.companion.data.prefs.SettingsRepository
import com.mindorb.companion.engine.EnergyScoreEngine
import com.mindorb.companion.engine.ProactiveAlertEngine
import com.mindorb.companion.nav.NavNotificationListenerService
import com.mindorb.companion.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MindOrbForegroundService : LifecycleService() {

    companion object {
        const val ACTION_START = "com.mindorb.companion.ACTION_START"
        const val ACTION_STOP = "com.mindorb.companion.ACTION_STOP"
        const val ACTION_TOGGLE_RECORD = "com.mindorb.companion.ACTION_TOGGLE_RECORD"
        const val EXTRA_MODE = "mode"

        private const val CHANNEL_SERVICE = "mindorb_service_channel"
        private const val NOTIFICATION_ID = 101

        private val _running = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _running.asStateFlow()

        private val _recordingState = MutableStateFlow(ActiveRecordingState())
        val recordingState: StateFlow<ActiveRecordingState> = _recordingState.asStateFlow()

        fun startService(context: Context) {
            val intent = Intent(context, MindOrbForegroundService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, MindOrbForegroundService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }

        fun toggleLocalRecording(context: Context, mode: String) {
            val intent = Intent(context, MindOrbForegroundService::class.java)
                .setAction(ACTION_TOGGLE_RECORD)
                .putExtra(EXTRA_MODE, mode)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var db: MindOrbDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var recorder: AudioRecorderManager
    private lateinit var localServer: LocalHttpServer

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        db = MindOrbDatabase.getInstance(this)
        settings = SettingsRepository(this)
        val scoreEngine = EnergyScoreEngine(db.dao())
        val alertEngine = ProactiveAlertEngine(this, db, settings)
        val coordinator = AudioProcessingCoordinator(this, db, settings, alertEngine)

        recorder = AudioRecorderManager(this, scope) { sessionId, _, file, durationSec ->
            val latest = db.dao().getLatestTelemetry()
            localServer.finalizeAndProcessAsync(sessionId, file, durationSec, latest?.bodyBattery)
        }

        localServer = LocalHttpServer(
            db = db,
            settings = settings,
            scoreEngine = scoreEngine,
            alertEngine = alertEngine,
            recorder = recorder,
            coordinator = coordinator,
            serviceScope = scope
        )

        startAsForeground("监听 127.0.0.1:${settings.localPort} · 等待 FR255S 连接")
        localServer.start(settings.localPort)
        _running.value = true
        NavNotificationListenerService.requestRebindIfNeeded(this)

        scope.launch {
            var attempt = 0
            while (isActive) {
                if (NavNotificationListenerService.isEnabled(this@MindOrbForegroundService) &&
                    !NavNotificationListenerService.isConnected()
                ) {
                    NavNotificationListenerService.forceRebindSuspend(
                        context = this@MindOrbForegroundService,
                        allowPmToggle = (attempt == 0 || attempt == 2),
                        userTriggered = false
                    )
                    val waitMs = when (attempt) {
                        0 -> 10_000L
                        1 -> 30_000L
                        2 -> 90_000L
                        else -> 300_000L
                    }
                    attempt++
                    delay(waitMs)
                } else {
                    attempt = 0
                    delay(20_000L)
                }
            }
        }

        scope.launch {
            recorder.state.collect { st ->
                _recordingState.value = st
                val text = when (st.recState) {
                    "quick_memo" -> "灵感速记中 (${st.elapsedSec}s / 60s)"
                    "meeting" -> "会议录音中 (${st.elapsedSec}s)"
                    else -> "本地桥梁运行中 · 127.0.0.1:${settings.localPort}"
                }
                updateNotification(text)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                recorder.stopRecording()
                localServer.stop()
                _running.value = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_TOGGLE_RECORD -> {
                val mode = intent.getStringExtra(EXTRA_MODE) ?: "quick_memo"
                scope.launch { handleManualToggle(mode) }
            }
        }
        return START_STICKY
    }

    private suspend fun handleManualToggle(mode: String) {
        val cur = recorder.state.value
        if (cur.recState == "idle") {
            val latest = db.dao().getLatestTelemetry()
            val sid = db.dao().insertVoiceSession(
                VoiceSessionEntity(
                    mode = mode,
                    startTs = System.currentTimeMillis(),
                    startBb = latest?.bodyBattery,
                    status = "recording"
                )
            )
            recorder.startRecording(sid, mode, settings.preferBluetoothMic)
        } else {
            val stopped = recorder.stopRecording()
            if (stopped != null) {
                val latest = db.dao().getLatestTelemetry()
                localServer.finalizeAndProcessAsync(stopped.first, stopped.second, stopped.third, latest?.bodyBattery)
            }
        }
    }

    override fun onDestroy() {
        _running.value = false
        recorder.stopRecording()
        localServer.stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground(statusText: String) {
        val notification = buildNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasMic = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val fgsType = if (hasMic) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            try {
                startForeground(NOTIFICATION_ID, notification, fgsType)
            } catch (_: SecurityException) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(statusText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    private fun buildNotification(statusText: String): Notification {
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_SERVICE)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("MindOrb 心力球服务运行中")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_SERVICE,
                "MindOrb 后台桥接服务",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }
}
