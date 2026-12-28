package com.mindorb.companion.service

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class ActiveRecordingState(
    val recState: String = "idle", // "idle" | "quick_memo" | "meeting"
    val sessionId: Long = -1L,
    val elapsedSec: Int = 0
)

class AudioRecorderManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onAutoFinished: suspend (sessionId: Long, mode: String, file: File, durationSec: Int) -> Unit
) {
    private val _state = MutableStateFlow(ActiveRecordingState())
    val state: StateFlow<ActiveRecordingState> = _state.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var timerJob: Job? = null
    private var btScoStarted = false

    @Synchronized
    fun startRecording(sessionId: Long, mode: String, preferBtMic: Boolean): Boolean {
        if (_state.value.recState != "idle") return false

        val dir = File(context.filesDir, "pending_audio").apply { mkdirs() }
        val outFile = File(dir, "session_${sessionId}_${System.currentTimeMillis()}.m4a")

        if (preferBtMic) {
            tryEnableBluetoothSco()
        }

        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(44100)
            mr.setAudioEncodingBitRate(64000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
        } catch (e: Exception) {
            runCatching { mr.release() }
            stopBluetoothSco()
            outFile.delete()
            return false
        }

        recorder = mr
        currentFile = outFile
        _state.value = ActiveRecordingState(recState = mode, sessionId = sessionId, elapsedSec = 0)

        timerJob?.cancel()
        timerJob = scope.launch {
            while (_state.value.recState != "idle") {
                delay(1000L)
                val cur = _state.value
                if (cur.recState == "idle") break
                val nextSec = cur.elapsedSec + 1
                _state.value = cur.copy(elapsedSec = nextSec)
                if (cur.recState == "quick_memo" && nextSec >= 60) {
                    val stopped = stopRecordingInternal()
                    if (stopped != null) {
                        onAutoFinished(stopped.first, cur.recState, stopped.second, stopped.third)
                    }
                    break
                }
            }
        }
        return true
    }

    @Synchronized
    fun stopRecording(): Triple<Long, File, Int>? = stopRecordingInternal()

    private fun stopRecordingInternal(): Triple<Long, File, Int>? {
        val cur = _state.value
        if (cur.recState == "idle") return null

        timerJob?.cancel()
        timerJob = null

        val mr = recorder
        recorder = null
        runCatching {
            mr?.stop()
        }
        runCatching {
            mr?.release()
        }
        stopBluetoothSco()

        val file = currentFile
        currentFile = null
        val duration = cur.elapsedSec.coerceAtLeast(1)
        _state.value = ActiveRecordingState()

        return if (file != null && file.exists()) {
            Triple(cur.sessionId, file, duration)
        } else {
            null
        }
    }

    private fun tryEnableBluetoothSco() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val hasBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.getDevices(AudioManager.GET_DEVICES_INPUTS).any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
        } else {
            @Suppress("DEPRECATION")
            am.isBluetoothScoAvailableOffCall
        }
        if (hasBt) {
            runCatching {
                @Suppress("DEPRECATION")
                am.startBluetoothSco()
                @Suppress("DEPRECATION")
                am.isBluetoothScoOn = true
                btScoStarted = true
            }
        }
    }

    private fun stopBluetoothSco() {
        if (!btScoStarted) return
        btScoStarted = false
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching {
            @Suppress("DEPRECATION")
            am.isBluetoothScoOn = false
            @Suppress("DEPRECATION")
            am.stopBluetoothSco()
        }
    }
}
