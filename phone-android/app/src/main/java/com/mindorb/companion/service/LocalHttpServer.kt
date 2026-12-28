package com.mindorb.companion.service

import com.mindorb.companion.ai.AudioProcessingCoordinator
import com.mindorb.companion.data.db.BookmarkEntity
import com.mindorb.companion.data.db.MindOrbDatabase
import com.mindorb.companion.data.db.TelemetrySampleEntity
import com.mindorb.companion.data.db.VoiceSessionEntity
import com.mindorb.companion.data.prefs.SettingsRepository
import com.mindorb.companion.engine.EnergyScoreEngine
import com.mindorb.companion.engine.ProactiveAlertEngine
import com.mindorb.companion.nav.NavStateStore
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class TodoItemDto(val id: Long, val title: String)

@Serializable
data class WatchStatusResponse(
    val score: Int,
    val level: String,
    val bb: Int,
    val stress: Int,
    val recState: String,
    val recSec: Int,
    val focus: String,
    val todos: List<TodoItemDto>,
    val ts: Long
)

@Serializable
data class RecordToggleRequest(
    val action: String = "toggle", // "toggle" | "tag"
    val mode: String = "quick_memo", // "quick_memo" | "meeting" | "flow" | "drain" | "lesson" | "rest"
    val bb: Int = -1,
    val stress: Int = -1,
    val hr: Int = -1
)

@Serializable
data class RecordToggleResponse(
    val ok: Boolean,
    val recState: String,
    val sessionId: Long = -1L,
    val recSec: Int = 0,
    val msg: String = ""
)

@Serializable
data class BookmarkRequest(
    val sessionId: Long = -1L,
    val label: String = "重点标记",
    val bb: Int = -1,
    val stress: Int = -1
)

@Serializable
data class BookmarkResponse(
    val ok: Boolean,
    val offsetSec: Int,
    val count: Int,
    val msg: String = "已打标"
)

@Serializable
data class CommitmentAckRequest(val done: Boolean = true)

@Serializable
data class CommitmentAckResponse(val ok: Boolean, val remaining: Int, val msg: String = "已完成")

@Serializable
data class TelemetryRequest(
    val bb: Int = -1,
    val stressAvg: Int = -1,
    val stressMax: Int = -1,
    val hr: Int = -1,
    val ts: Long = 0L
)

class LocalHttpServer(
    private val db: MindOrbDatabase,
    private val settings: SettingsRepository,
    private val scoreEngine: EnergyScoreEngine,
    private val alertEngine: ProactiveAlertEngine,
    private val recorder: AudioRecorderManager,
    private val coordinator: AudioProcessingCoordinator,
    private val serviceScope: CoroutineScope
) {
    private val dao = db.dao()
    private var engine: ApplicationEngine? = null

    fun start(port: Int) {
        stop()
        engine = embeddedServer(CIO, port = port, host = "127.0.0.1") {
            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    encodeDefaults = true
                })
            }

            routing {
                get("/api/v1/status") {
                    if (!checkToken(call)) return@get
                    call.respond(buildStatusResponse())
                }

                post("/api/v1/record/toggle") {
                    if (!checkToken(call)) return@post
                    val req = call.receive<RecordToggleRequest>()
                    val nowMs = System.currentTimeMillis()
                    val recState = recorder.state.value

                    if (req.action == "tag") {
                        dao.insertBookmark(
                            BookmarkEntity(
                                sessionId = recState.sessionId.takeIf { it > 0 },
                                tagType = req.mode,
                                offsetSec = recState.elapsedSec.takeIf { recState.recState != "idle" },
                                createdTs = nowMs,
                                bb = req.bb.takeIf { it >= 0 },
                                stress = req.stress.takeIf { it >= 0 }
                            )
                        )
                        call.respond(
                            RecordToggleResponse(
                                ok = true,
                                recState = recState.recState,
                                sessionId = recState.sessionId,
                                recSec = recState.elapsedSec,
                                msg = "已记录状态"
                            )
                        )
                        return@post
                    }

                    // action == "toggle"
                    if (recState.recState == "idle") {
                        val targetMode = if (req.mode == "meeting") "meeting" else "quick_memo"
                        val newSessionId = dao.insertVoiceSession(
                            VoiceSessionEntity(
                                mode = targetMode,
                                startTs = nowMs,
                                startBb = req.bb.takeIf { it >= 0 },
                                status = "recording"
                            )
                        )
                        val started = recorder.startRecording(
                            sessionId = newSessionId,
                            mode = targetMode,
                            preferBtMic = settings.preferBluetoothMic
                        )
                        if (!started) {
                            dao.updateVoiceSession(
                                dao.getVoiceSessionById(newSessionId)!!.copy(
                                    endTs = System.currentTimeMillis(),
                                    status = "failed_retry",
                                    summary = "录音启动失败（请检查麦克风权限）"
                                )
                            )
                            call.respond(
                                RecordToggleResponse(
                                    ok = false,
                                    recState = "idle",
                                    msg = "麦克风无权限"
                                )
                            )
                            return@post
                        }

                        val msg = if (targetMode == "quick_memo") "速记已开始" else "会议录音中"
                        call.respond(
                            RecordToggleResponse(
                                ok = true,
                                recState = targetMode,
                                sessionId = newSessionId,
                                recSec = 0,
                                msg = msg
                            )
                        )
                    } else {
                        val stopped = recorder.stopRecording()
                        if (stopped != null) {
                            val (sid, file, durationSec) = stopped
                            finalizeAndProcessAsync(sid, file, durationSec, req.bb.takeIf { it >= 0 })
                        }
                        call.respond(
                            RecordToggleResponse(
                                ok = true,
                                recState = "idle",
                                sessionId = -1L,
                                recSec = 0,
                                msg = "已停止，AI转写中"
                            )
                        )
                    }
                }

                post("/api/v1/bookmark") {
                    if (!checkToken(call)) return@post
                    val req = call.receive<BookmarkRequest>()
                    val rec = recorder.state.value
                    val targetSessionId = req.sessionId.takeIf { it > 0 } ?: rec.sessionId.takeIf { it > 0 }
                    val offsetSec = if (rec.recState != "idle") rec.elapsedSec else 0

                    dao.insertBookmark(
                        BookmarkEntity(
                            sessionId = targetSessionId,
                            tagType = "highlight",
                            offsetSec = offsetSec,
                            createdTs = System.currentTimeMillis(),
                            bb = req.bb.takeIf { it >= 0 },
                            stress = req.stress.takeIf { it >= 0 },
                            note = req.label
                        )
                    )
                    val count = if (targetSessionId != null) dao.countHighlightsForSession(targetSessionId) else 1
                    call.respond(BookmarkResponse(ok = true, offsetSec = offsetSec, count = count, msg = "重点标记 #$count"))
                }

                post("/api/v1/commitments/{id}/ack") {
                    if (!checkToken(call)) return@post
                    val id = call.parameters["id"]?.toLongOrNull()
                    if (id == null) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("ok" to false))
                        return@post
                    }
                    dao.markCommitmentDone(id, System.currentTimeMillis())
                    val remaining = dao.countPendingCommitments()
                    call.respond(CommitmentAckResponse(ok = true, remaining = remaining))
                }

                post("/api/v1/telemetry") {
                    if (!checkToken(call)) return@post
                    val req = call.receive<TelemetryRequest>()
                    val nowMs = System.currentTimeMillis()
                    val scoreRes = scoreEngine.computeCurrentScore(
                        latestBb = req.bb.takeIf { it >= 0 },
                        latestStress = req.stressAvg.takeIf { it >= 0 },
                        nowMs = nowMs
                    )
                    dao.insertTelemetry(
                        TelemetrySampleEntity(
                            timestamp = nowMs,
                            bodyBattery = req.bb.takeIf { it >= 0 },
                            stressAvg = req.stressAvg.takeIf { it >= 0 },
                            stressMax = req.stressMax.takeIf { it >= 0 },
                            heartRate = req.hr.takeIf { it >= 0 },
                            compositeScore = scoreRes.score
                        )
                    )
                    alertEngine.evaluateTelemetryAlerts(nowMs)
                    call.respond(buildStatusResponse())
                }

                get("/api/v1/nav") {
                    if (!checkToken(call)) return@get
                    call.respond(NavStateStore.state.value)
                }

                post("/api/v1/nav/mock") {
                    if (!checkToken(call)) return@post
                    val next = NavStateStore.cycleMockTurn()
                    call.respond(next)
                }
            }
        }.start(wait = false)
    }

    fun stop() {
        runCatching { engine?.stop(300, 1000) }
        engine = null
    }

    fun finalizeAndProcessAsync(sessionId: Long, audioFile: File, durationSec: Int, endBb: Int?) {
        serviceScope.launch {
            val existing = dao.getVoiceSessionById(sessionId)
            if (existing != null) {
                dao.updateVoiceSession(
                    existing.copy(
                        endTs = System.currentTimeMillis(),
                        durationSec = durationSec,
                        endBb = endBb ?: existing.endBb,
                        audioPath = audioFile.absolutePath,
                        status = "pending_ai"
                    )
                )
            }
            coordinator.processRecordedSession(sessionId, audioFile)
        }
    }

    private suspend fun checkToken(call: ApplicationCall): Boolean {
        val header = call.request.headers["X-MindOrb-Token"]
        if (header != settings.authToken) {
            call.respond(HttpStatusCode.Unauthorized, mapOf("ok" to false, "msg" to "Invalid token"))
            return false
        }
        return true
    }

    private suspend fun buildStatusResponse(): WatchStatusResponse {
        val latest = dao.getLatestTelemetry()
        val scoreRes = scoreEngine.computeCurrentScore(
            latestBb = latest?.bodyBattery,
            latestStress = latest?.stressAvg
        )
        val pending = dao.getPendingCommitments(limit = 3)
        val focus = pending.firstOrNull()?.title?.take(18)
            ?: dao.getRecentMemoryNotes(limit = 1).firstOrNull()?.content?.take(18)
            ?: "按 START 速记灵感"
        val rec = recorder.state.value

        return WatchStatusResponse(
            score = scoreRes.score,
            level = scoreRes.level,
            bb = scoreRes.bodyBattery,
            stress = scoreRes.stress,
            recState = rec.recState,
            recSec = rec.elapsedSec,
            focus = focus,
            todos = pending.map { TodoItemDto(it.id, it.title.take(18)) },
            ts = System.currentTimeMillis() / 1000L
        )
    }
}
