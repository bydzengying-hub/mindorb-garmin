package com.mindorb.companion.nav

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

@Serializable
data class NavTurnState(
    val active: Boolean = false,
    val seq: Int = 0,
    val source: String = "",
    val maneuver: String = "idle", // idle | straight | left | right | slight_left | slight_right | sharp_left | sharp_right | uturn | roundabout | arrive
    val distance: String = "",
    val distM: Int = -1,
    val road: String = "",
    val instruction: String = "",
    val eta: String = "",
    val ts: Long = 0L
)

object NavStateStore {
    private val _state = MutableStateFlow(NavTurnState())
    val state: StateFlow<NavTurnState> = _state.asStateFlow()

    private val _lastRawDebug = MutableStateFlow("尚未收到导航通知")
    val lastRawDebug: StateFlow<String> = _lastRawDebug.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private val _listenerDiag = MutableStateFlow("")
    val listenerDiag: StateFlow<String> = _listenerDiag.asStateFlow()

    fun setListenerConnected(connected: Boolean) {
        _listenerConnected.value = connected
    }

    fun updateListenerDiag(diag: String) {
        _listenerDiag.value = diag
    }

    private var seqCounter = 0
    private var mockIdx = 0

    private val mockTurns = listOf(
        NavTurnState(
            active = true,
            source = "模拟",
            maneuver = "left",
            distance = "120米",
            distM = 120,
            road = "科技中二路",
            instruction = "120米后左转进入科技中二路",
            eta = "19:45 · 2.4km"
        ),
        NavTurnState(
            active = true,
            source = "模拟",
            maneuver = "right",
            distance = "30米",
            distM = 30,
            road = "深南大道",
            instruction = "30米后右转进入深南大道",
            eta = "19:44 · 2.1km"
        ),
        NavTurnState(
            active = true,
            source = "模拟",
            maneuver = "uturn",
            distance = "200米",
            distM = 200,
            road = "科苑北路",
            instruction = "前方200米路口掉头",
            eta = "19:42 · 1.6km"
        ),
        NavTurnState(
            active = true,
            source = "模拟",
            maneuver = "roundabout",
            distance = "80米",
            distM = 80,
            road = "第2出口",
            instruction = "80米后进入环岛第2出口",
            eta = "19:40 · 0.9km"
        ),
        NavTurnState(
            active = true,
            source = "模拟",
            maneuver = "arrive",
            distance = "到达",
            distM = 0,
            road = "目的地在右侧",
            instruction = "即将到达目的地，在道路右侧",
            eta = "已抵达"
        ),
        NavTurnState(active = false, maneuver = "idle")
    )

    @Synchronized
    fun updateRawDebug(debug: String) {
        _lastRawDebug.value = debug.take(260)
    }

    @Synchronized
    fun updateTurn(
        source: String,
        maneuver: String,
        distance: String,
        distM: Int,
        road: String,
        instruction: String,
        eta: String
    ) {
        val prev = _state.value
        val changed = !prev.active ||
            prev.source != source ||
            prev.maneuver != maneuver ||
            prev.road != road ||
            distanceBucket(prev.distM) != distanceBucket(distM)
        if (changed) {
            seqCounter++
        }
        _state.value = NavTurnState(
            active = true,
            seq = seqCounter,
            source = source,
            maneuver = maneuver,
            distance = distance,
            distM = distM,
            road = road.take(24),
            instruction = instruction.take(80),
            eta = eta.take(24),
            ts = System.currentTimeMillis() / 1000L
        )
    }

    @Synchronized
    fun clearNavigation(sourceFilter: String? = null) {
        val cur = _state.value
        if (sourceFilter != null && cur.source.isNotEmpty() && cur.source != sourceFilter) {
            return
        }
        seqCounter++
        _state.value = NavTurnState(
            active = false,
            seq = seqCounter,
            maneuver = "idle",
            ts = System.currentTimeMillis() / 1000L
        )
    }

    @Synchronized
    fun cycleMockTurn(): NavTurnState {
        val template = mockTurns[mockIdx % mockTurns.size]
        mockIdx++
        seqCounter++
        val next = template.copy(
            seq = seqCounter,
            ts = System.currentTimeMillis() / 1000L
        )
        _state.value = next
        _lastRawDebug.value = if (next.active) {
            "[模拟] ${next.instruction} | ${next.eta}"
        } else {
            "[模拟] 已重置为空闲状态"
        }
        return next
    }

    private fun distanceBucket(distM: Int): Int {
        return when {
            distM < 0 -> -1
            distM <= 30 -> 0
            distM <= 100 -> 1
            distM <= 300 -> 2
            distM <= 800 -> 3
            else -> 4
        }
    }
}
