package com.mindorb.companion.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.mindorb.companion.BuildConfig
import com.mindorb.companion.data.db.BookmarkEntity
import com.mindorb.companion.updater.GitHubReleaseUpdater
import com.mindorb.companion.updater.ReleaseUpdateInfo
import com.mindorb.companion.data.db.CommitmentEntity
import com.mindorb.companion.data.db.DailyReviewEntity
import com.mindorb.companion.data.db.MindOrbDatabase
import com.mindorb.companion.data.db.TelemetrySampleEntity
import com.mindorb.companion.data.db.VoiceSessionEntity
import com.mindorb.companion.data.prefs.AiMode
import com.mindorb.companion.data.prefs.SettingsRepository
import com.mindorb.companion.engine.EnergyScoreEngine
import com.mindorb.companion.engine.ProactiveAlertEngine
import com.mindorb.companion.nav.NavNotificationListenerService
import com.mindorb.companion.nav.NavStateStore
import com.mindorb.companion.nav.NavTurnState
import com.mindorb.companion.nav.NavWatchNotifier
import com.mindorb.companion.service.ActiveRecordingState
import com.mindorb.companion.service.MindOrbForegroundService
import com.mindorb.companion.worker.AudioCleanupWorker
import com.mindorb.companion.worker.DailyReviewWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private val ObsidianBg = Color(0xFF070A12)
private val ObsidianNavBg = Color(0xFF0B101B)
private val ObsidianSurface = Color(0xFF101624)
private val ObsidianElevated = Color(0xFF172033)
private val ObsidianBorder = Color(0xFF222D45)
private val TextPrimary = Color(0xFFF1F5F9)
private val TextSecondary = Color(0xFF94A3B8)
private val TextMuted = Color(0xFF64748B)
private val AccentCyan = Color(0xFF38BDF8)
private val AccentEmerald = Color(0xFF10B981)
private val AccentAmber = Color(0xFFF59E0B)
private val AccentRose = Color(0xFFF43F5E)

private val MindOrbColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF031520),
    secondary = AccentEmerald,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = MindOrbDatabase.getInstance(this)
        val settings = SettingsRepository(this)
        val alertEngine = ProactiveAlertEngine(this, db, settings)
        val scoreEngine = EnergyScoreEngine(db.dao())

        setContent {
            MaterialTheme(colorScheme = MindOrbColorScheme) {
                MindOrbAppScreen(
                    db = db,
                    settings = settings,
                    alertEngine = alertEngine,
                    scoreEngine = scoreEngine
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        NavNotificationListenerService.requestRebindIfNeeded(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MindOrbAppScreen(
    db: MindOrbDatabase,
    settings: SettingsRepository,
    alertEngine: ProactiveAlertEngine,
    scoreEngine: EnergyScoreEngine
) {
    val context = LocalContext.current
    val dao = remember { db.dao() }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    val serviceRunning by MindOrbForegroundService.isRunning.collectAsState()
    val recState by MindOrbForegroundService.recordingState.collectAsState()

    val latestTelemetry by dao.observeLatestTelemetry().collectAsState(initial = null)
    val recentSessions by dao.observeRecentVoiceSessions().collectAsState(initial = emptyList())
    val recentBookmarks by dao.observeRecentBookmarks().collectAsState(initial = emptyList())
    val pendingCommitments by dao.observePendingCommitments().collectAsState(initial = emptyList())
    val dailyReviews by dao.observeDailyReviews().collectAsState(initial = emptyList())

    val requiredPerms = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.toTypedArray()
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.RECORD_AUDIO] == true && !serviceRunning) {
            MindOrbForegroundService.startService(context)
        }
    }

    LaunchedEffect(Unit) {
        val missing = requiredPerms.any {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing) {
            permLauncher.launch(requiredPerms)
        } else if (!serviceRunning) {
            MindOrbForegroundService.startService(context)
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianBg,
                        titleContentColor = TextPrimary
                    ),
                    title = {
                        Column {
                            Text(
                                text = "MindOrb",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (serviceRunning) AccentEmerald else AccentRose)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (serviceRunning) "本地桥梁 · 127.0.0.1:${settings.localPort}" else "服务未启动",
                                    fontSize = 11.sp,
                                    color = if (serviceRunning) AccentEmerald else AccentRose
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val res = scoreEngine.computeCurrentScore(76, 26)
                                    dao.insertTelemetry(
                                        TelemetrySampleEntity(
                                            timestamp = System.currentTimeMillis(),
                                            bodyBattery = res.bodyBattery,
                                            stressAvg = res.stress,
                                            stressMax = 38,
                                            heartRate = 68,
                                            compositeScore = res.score
                                        )
                                    )
                                    Toast.makeText(context, "已模拟生理遥测: 心力 ${res.score}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(
                                Icons.Default.Sync,
                                contentDescription = "模拟同步",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Surface(
                            onClick = {
                                if (serviceRunning) {
                                    MindOrbForegroundService.stopService(context)
                                } else {
                                    MindOrbForegroundService.startService(context)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = if (serviceRunning) AccentEmerald.copy(alpha = 0.14f) else ObsidianElevated,
                            border = BorderStroke(
                                1.dp,
                                if (serviceRunning) AccentEmerald.copy(alpha = 0.45f) else ObsidianBorder
                            ),
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text(
                                text = if (serviceRunning) "运行中" else "启动",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (serviceRunning) AccentEmerald else TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                )
                HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f), thickness = 0.5.dp)
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f), thickness = 0.5.dp)
                NavigationBar(containerColor = ObsidianNavBg, tonalElevation = 0.dp) {
                    val navColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AccentCyan,
                        selectedTextColor = AccentCyan,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted,
                        indicatorColor = AccentCyan.copy(alpha = 0.14f)
                    )
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        colors = navColors,
                        icon = { Icon(Icons.Default.Bolt, contentDescription = null) },
                        label = { Text("心力", fontSize = 12.sp) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        colors = navColors,
                        icon = { Icon(Icons.Default.Navigation, contentDescription = null) },
                        label = { Text("导航", fontSize = 12.sp) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        colors = navColors,
                        icon = { Icon(Icons.Default.History, contentDescription = null) },
                        label = { Text("记忆", fontSize = 12.sp) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        colors = navColors,
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text("配置", fontSize = 12.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> EnergyTimelineTab(
                    latestTelemetry = latestTelemetry,
                    recState = recState,
                    sessions = recentSessions,
                    bookmarks = recentBookmarks,
                    retentionHours = settings.audioRetentionHours,
                    onToggleRecord = { mode ->
                        MindOrbForegroundService.toggleLocalRecording(context, mode)
                    }
                )
                1 -> NavigationForwardTab(settings = settings)
                2 -> MemoryAndReviewTab(
                    pendingCommitments = pendingCommitments,
                    dailyReviews = dailyReviews,
                    onCompleteCommitment = { id ->
                        scope.launch { dao.markCommitmentDone(id, System.currentTimeMillis()) }
                    },
                    onGenerateReviewNow = {
                        scope.launch {
                            alertEngine.generateAndNotifyDailyReview()
                            Toast.makeText(context, "今日心力复盘已生成", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                3 -> SettingsTab(db = db, settings = settings)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnergyTimelineTab(
    latestTelemetry: TelemetrySampleEntity?,
    recState: ActiveRecordingState,
    sessions: List<VoiceSessionEntity>,
    bookmarks: List<BookmarkEntity>,
    retentionHours: Int,
    onToggleRecord: (String) -> Unit
) {
    val context = LocalContext.current
    var playingSessionId by remember { mutableStateOf<Long?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPlayback() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        playingSessionId = null
    }

    fun togglePlayback(session: VoiceSessionEntity) {
        if (playingSessionId == session.id) {
            stopPlayback()
            return
        }
        val path = session.audioPath ?: return
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(context, "原音频已到期清理或不存在", Toast.LENGTH_SHORT).show()
            return
        }
        stopPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { stopPlayback() }
                prepare()
                start()
            }
            mediaPlayer = mp
            playingSessionId = session.id
        }.onFailure { err ->
            stopPlayback()
            Toast.makeText(context, "播放失败: ${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopPlayback() }
    }
    val score = latestTelemetry?.compositeScore ?: 65
    val bb = latestTelemetry?.bodyBattery ?: -1
    val stress = latestTelemetry?.stressAvg ?: -1
    val (orbAccent, levelTitle, levelAdvice) = when {
        score >= 75 -> Triple(AccentEmerald, "充沛 · 心流状态", "精力饱满，适合攻克深度思考、方案设计与关键决策。")
        score >= 50 -> Triple(AccentCyan, "平稳 · 续航中段", "可用状态，适合日常推进与沟通；高强度用脑前留出短休。")
        score >= 25 -> Triple(AccentAmber, "偏低 · 注意减负", "精力消耗较明显，建议切换轻量任务并做 5 分钟放松。")
        else -> Triple(AccentRose, "预警 · 立即恢复", "处于高压低电透支状态，建议暂停重要决策先休息。")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Luminous Orb Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LuminousMindOrb(
                            score = score,
                            accent = if (recState.recState != "idle") AccentRose else orbAccent,
                            isRecording = recState.recState != "idle",
                            recSec = recState.elapsedSec
                        )
                        Spacer(Modifier.width(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = orbAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, orbAccent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = levelTitle,
                                    color = orbAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (latestTelemetry == null) {
                                    "尚未收到手表实时遥测（当前为估算值），同步后将展示真实生理心力。"
                                } else {
                                    levelAdvice
                                },
                                color = TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f), thickness = 0.5.dp)
                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        PhysioMetricBar(
                            label = "身体电量",
                            value = bb,
                            barColor = AccentEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        PhysioMetricBar(
                            label = "压力指数",
                            value = stress,
                            barColor = if (stress >= 60) AccentAmber else AccentCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Clean 2-Button Single-Line Primary Action Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val isQuick = recState.recState == "quick_memo"
                val isMeeting = recState.recState == "meeting"

                Button(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    onClick = { onToggleRecord("quick_memo") },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isQuick) AccentRose else AccentCyan,
                        contentColor = if (isQuick) Color.White else Color(0xFF041421)
                    )
                ) {
                    Icon(
                        imageVector = if (isQuick) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isQuick) "停止 ${formatSec(recState.elapsedSec)}" else "60s 速记",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    onClick = { onToggleRecord("meeting") },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isMeeting) AccentAmber else ObsidianBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isMeeting) AccentAmber.copy(alpha = 0.16f) else ObsidianElevated,
                        contentColor = if (isMeeting) AccentAmber else TextPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (isMeeting) Icons.Default.Stop else Icons.Default.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isMeeting) "结束 ${formatSec(recState.elapsedSec)}" else "会议录音",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (bookmarks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "近期状态标记",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bookmarks.take(8).forEach { b ->
                            val tagLabel = when (b.tagType) {
                                "flow" -> "高光心流"
                                "drain" -> "精力消耗"
                                "lesson" -> "踩坑复盘"
                                "rest" -> "需要休息"
                                "highlight" -> "会议重点"
                                else -> b.tagType
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = ObsidianElevated,
                                border = BorderStroke(1.dp, ObsidianBorder)
                            ) {
                                Text(
                                    text = "$tagLabel · ${formatShortTime(b.createdTs)}",
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "语音记忆时间线",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Text(
                    text = "共 ${sessions.size} 条",
                    fontSize = 12.sp,
                    color = TextMuted
                )
            }
        }

        if (sessions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Text(
                        text = "暂无语音记录。在手表按 START 或点上方「60s 速记」即可开始，原音默认保留 ${retentionHours} 小时后自动删除。",
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(sessions, key = { it.id }) { s ->
                VoiceSessionCard(
                    s = s,
                    retentionHours = retentionHours,
                    isPlaying = playingSessionId == s.id,
                    onTogglePlay = { togglePlayback(s) }
                )
            }
        }
    }
}

@Composable
private fun LuminousMindOrb(
    score: Int,
    accent: Color,
    isRecording: Boolean,
    recSec: Int
) {
    Box(
        modifier = Modifier.size(114.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f - 8.dp.toPx()

            // Ambient soft glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                    center = center,
                    radius = size.minDimension / 2f
                ),
                radius = size.minDimension / 2f,
                center = center
            )

            // Inner glass sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.22f), Color(0xFF0A101D)),
                    center = Offset(center.x - radius * 0.2f, center.y - radius * 0.25f),
                    radius = radius * 1.2f
                ),
                radius = radius - 5.dp.toPx(),
                center = center
            )

            // Track ring
            drawArc(
                color = Color(0xFF1E293B),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 7.dp.toPx())
            )

            // Sweeping gradient energy arc
            val sweep = if (isRecording) 360f else (score.coerceIn(0, 100) / 100f) * 360f
            if (sweep > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(accent.copy(alpha = 0.55f), accent, Color.White.copy(alpha = 0.9f), accent),
                        center = center
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isRecording) {
                Text("录音中", fontSize = 11.sp, color = AccentRose, fontWeight = FontWeight.Medium)
                Text(
                    text = formatSec(recSec),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            } else {
                Text(
                    text = score.toString(),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text("心力", fontSize = 11.sp, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun PhysioMetricBar(
    label: String,
    value: Int,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val progress = if (value in 0..100) value / 100f else 0f
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 12.sp, color = TextSecondary)
            Text(
                text = if (value >= 0) value.toString() else "--",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(50))
                .background(ObsidianElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun VoiceSessionCard(
    s: VoiceSessionEntity,
    retentionHours: Int,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit
) {
    val impactColor = when (s.energyImpact) {
        "positive" -> AccentEmerald
        "draining" -> AccentAmber
        else -> AccentCyan
    }
    val hasLocalAudio = !s.audioDeleted && !s.audioPath.isNullOrBlank() && File(s.audioPath).exists()
    val statusBadgeText = when {
        s.audioDeleted -> "原音已删"
        s.status == "done" && hasLocalAudio && retentionHours > 0 -> {
            val refTs = s.endTs ?: s.startTs
            val remainMs = (refTs + retentionHours * 3600_000L) - System.currentTimeMillis()
            if (remainMs <= 0L) "待清理" else "保留 · 剩${ceil(remainMs / 3600_000.0).toInt()}h"
        }
        else -> s.status
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(106.dp)
                    .background(impactColor.copy(alpha = 0.85f))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ObsidianElevated
                    ) {
                        Text(
                            text = "${if (s.mode == "quick_memo") "灵感速记" else "会议记录"} · ${s.durationSec}s",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (s.audioDeleted) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                tint = AccentEmerald,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(
                            text = statusBadgeText,
                            fontSize = 11.sp,
                            color = if (s.audioDeleted) AccentEmerald else AccentAmber
                        )
                    }
                }

                Text(
                    text = s.summary.ifBlank { "AI 提炼中..." },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    lineHeight = 21.sp
                )

                if (s.transcript.isNotBlank()) {
                    Text(
                        text = s.transcript,
                        fontSize = 13.sp,
                        color = TextSecondary,
                        lineHeight = 19.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTs(s.startTs),
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                    if (hasLocalAudio) {
                        Surface(
                            onClick = onTogglePlay,
                            shape = RoundedCornerShape(50),
                            color = if (isPlaying) AccentRose.copy(alpha = 0.16f) else AccentCyan.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, if (isPlaying) AccentRose.copy(alpha = 0.5f) else AccentCyan.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isPlaying) AccentRose else AccentCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = if (isPlaying) "停止" else "回听",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isPlaying) AccentRose else AccentCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationForwardTab(settings: SettingsRepository) {
    val context = LocalContext.current
    val navState by NavStateStore.state.collectAsState()
    val rawDebug by NavStateStore.lastRawDebug.collectAsState()
    val listenerConnected by NavStateStore.listenerConnected.collectAsState()
    val listenerDiag by NavStateStore.listenerDiag.collectAsState()
    var listenerEnabled by remember { mutableStateOf(NavNotificationListenerService.isEnabled(context)) }
    var ignoringBatteryOpt by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    var rebinding by remember { mutableStateOf(false) }
    var forwardToGenericWatch by remember { mutableStateOf(settings.navWatchNotifyForward) }
    var delayedTestPending by remember { mutableStateOf(false) }
    val navScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        listenerEnabled = NavNotificationListenerService.isEnabled(context)
        ignoringBatteryOpt = isIgnoringBatteryOptimizations(context)
        if (listenerEnabled && !listenerConnected) {
            NavNotificationListenerService.forceRebindSuspend(
                context = context,
                allowPmToggle = true,
                userTriggered = false
            )
            listenerEnabled = NavNotificationListenerService.isEnabled(context)
        } else if (listenerEnabled) {
            NavNotificationListenerService.requestRebindAndScan(context)
        } else {
            NavNotificationListenerService.refreshDiag(context)
        }
    }

    LaunchedEffect(navState.seq) {
        listenerEnabled = NavNotificationListenerService.isEnabled(context)
        ignoringBatteryOpt = isIgnoringBatteryOptimizations(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Permission banner
        val bannerReady = listenerEnabled && listenerConnected
        val bannerTitle = when {
            !listenerEnabled -> "需要开启「通知使用权」才能读取导航转向"
            !listenerConnected -> "通知使用权已勾选，但监听尚未连接（更新 App 后常见）"
            else -> "导航监听实时在线 · 支持 Google Maps / 高德 / 百度"
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (bannerReady) AccentEmerald.copy(alpha = 0.12f) else AccentAmber.copy(alpha = 0.14f)
            ),
            border = BorderStroke(
                1.dp,
                if (bannerReady) AccentEmerald.copy(alpha = 0.45f) else AccentAmber.copy(alpha = 0.45f)
            )
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = bannerTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (bannerReady) AccentEmerald else AccentAmber
                )
                if (listenerEnabled && !listenerConnected) {
                    Text(
                        text = "先点「强力重连」；若仍未连接，请点「应用保活设置」开自启动后，再点「系统设置」先关再开通知使用权。",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        lineHeight = 17.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (bannerReady) ObsidianElevated else AccentAmber,
                            contentColor = if (bannerReady) TextPrimary else Color(0xFF1F1300)
                        )
                    ) {
                        Text(if (listenerEnabled) "系统设置" else "去开启授权", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        enabled = !rebinding,
                        onClick = {
                            rebinding = true
                            navScope.launch {
                                val msg = NavNotificationListenerService.forceRebindSuspend(
                                    context = context,
                                    allowPmToggle = true,
                                    userTriggered = true
                                )
                                listenerEnabled = NavNotificationListenerService.isEnabled(context)
                                ignoringBatteryOpt = isIgnoringBatteryOptimizations(context)
                                rebinding = false
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Text(
                            text = when {
                                rebinding -> "重连中…"
                                bannerReady -> "立即扫描"
                                else -> "强力重连"
                            },
                            fontSize = 13.sp,
                            color = TextPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // ColorOS keep-alive shortcuts card
        if (!bannerReady || !ignoringBatteryOpt) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ColorOS 防断连保活（一次设置长期生效）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "开启「允许自启动」+「耗电管理 → 允许完全后台行为」，并在最近任务卡片下拉加锁。",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        lineHeight = 17.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }.onFailure {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (ignoringBatteryOpt) AccentEmerald.copy(alpha = 0.2f) else AccentAmber,
                                contentColor = if (ignoringBatteryOpt) AccentEmerald else Color(0xFF1F1300)
                            )
                        ) {
                            if (ignoringBatteryOpt) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                if (ignoringBatteryOpt) "电池已不限制" else "电池不限制",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Text("应用自启动/后台", fontSize = 12.sp, color = TextPrimary, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Live turn preview card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            border = BorderStroke(1.dp, ObsidianBorder)
        ) {
            val accent = when {
                !navState.active -> TextMuted
                navState.maneuver == "arrive" -> AccentEmerald
                navState.distM in 1..100 -> AccentAmber
                else -> AccentCyan
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.5.dp, accent.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    NavManeuverIcon(maneuver = navState.maneuver, color = accent, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ObsidianElevated
                        ) {
                            Text(
                                text = if (navState.active) navState.source.ifBlank { "导航中" } else "待命中",
                                fontSize = 11.sp,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (navState.eta.isNotBlank()) {
                            Text(navState.eta, fontSize = 11.sp, color = TextSecondary)
                        }
                    }
                    Text(
                        text = if (navState.active) navState.distance.ifBlank { "行驶中" } else "等待开始导航",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = if (navState.active) navState.road.ifBlank { navState.instruction } else "打开高德地图或 Google Maps 开始导航后，FR255S 会自动同步大箭头",
                        fontSize = 13.sp,
                        color = TextSecondary,
                        lineHeight = 19.sp
                    )
                }
            }
        }

        // Huawei GT 2 / generic watch notification forwarding toggle
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            border = BorderStroke(
                1.dp,
                if (forwardToGenericWatch) AccentCyan.copy(alpha = 0.55f) else ObsidianBorder
            )
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "华为 GT 2 / 通用手表通知转发",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = forwardToGenericWatch,
                        onCheckedChange = { enabled ->
                            forwardToGenericWatch = enabled
                            settings.navWatchNotifyForward = enabled
                            if (!enabled) {
                                NavWatchNotifier.clear(context)
                            } else if (navState.active) {
                                NavWatchNotifier.onTurnUpdated(context, navState, forceNotify = true)
                            }
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AccentCyan)
                    )
                }
                Text(
                    text = "仅在转向变化及距路口 100m / 30m 推送清晰文字通知（例: ← 左转 · 120米）；请在「华为运动健康 → 设备 → GT 2 → 消息通知」勾选开启 MindOrb。",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    lineHeight = 18.sp
                )
            }
        }

        // Mock test & reset controls
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = Color(0xFF041421)),
                onClick = {
                    val next = NavStateStore.cycleMockTurn()
                    NavWatchNotifier.onTurnUpdated(context, next, forceNotify = next.active)
                }
            ) {
                Text("模拟转向", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                modifier = Modifier.height(48.dp),
                enabled = !delayedTestPending,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.6f)),
                onClick = {
                    delayedTestPending = true
                    Toast.makeText(context, "请立即按电源键锁屏，5秒后发送转向通知…", Toast.LENGTH_SHORT).show()
                    navScope.launch {
                        delay(5000L)
                        val next = NavStateStore.cycleMockTurn()
                        NavWatchNotifier.onTurnUpdated(context, next, forceNotify = true)
                        delayedTestPending = false
                    }
                }
            ) {
                Text(
                    if (delayedTestPending) "5s中…" else "息屏5秒",
                    fontSize = 12.sp,
                    color = AccentAmber,
                    maxLines = 1,
                    softWrap = false
                )
            }
            OutlinedButton(
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                onClick = {
                    NavStateStore.clearNavigation()
                    NavWatchNotifier.clear(context)
                }
            ) {
                Text("重置", fontSize = 13.sp, color = TextPrimary, maxLines = 1, softWrap = false)
            }
        }

        // Debug & Tips card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            border = BorderStroke(1.dp, ObsidianBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("最近抓取的原始通知", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(rawDebug, fontSize = 12.sp, color = TextSecondary, lineHeight = 18.sp)
                if (listenerDiag.isNotBlank()) {
                    Text(
                        text = "监听状态: $listenerDiag",
                        fontSize = 11.sp,
                        color = TextMuted,
                        lineHeight = 15.sp
                    )
                }
                HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f), thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))
                Text("使用小贴士", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text("• 高德地图 / Google Maps 需允许发送导航通知，锁屏导航也会持续刷新。", fontSize = 12.sp, color = TextSecondary)
                Text("• 手表打开独立的「转向导航」小应用，转向变化与临近 100m/30m 时会自动震动提示（左1短/右2短/掉头1长）。", fontSize = 12.sp, color = TextSecondary)
            }
        }
    }
}

private fun isIgnoringBatteryOptimizations(context: android.content.Context): Boolean {
    return runCatching {
        val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }.getOrDefault(false)
}

@Composable
private fun NavManeuverIcon(maneuver: String, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (maneuver) {
            "left", "sharp_left" -> {
                val p = Path().apply {
                    moveTo(w * 0.62f, h * 0.85f)
                    lineTo(w * 0.62f, h * 0.34f)
                    lineTo(w * 0.22f, h * 0.34f)
                    moveTo(w * 0.36f, h * 0.18f)
                    lineTo(w * 0.20f, h * 0.34f)
                    lineTo(w * 0.36f, h * 0.50f)
                }
                drawPath(p, color = color, style = stroke)
            }
            "right", "sharp_right" -> {
                val p = Path().apply {
                    moveTo(w * 0.38f, h * 0.85f)
                    lineTo(w * 0.38f, h * 0.34f)
                    lineTo(w * 0.78f, h * 0.34f)
                    moveTo(w * 0.64f, h * 0.18f)
                    lineTo(w * 0.80f, h * 0.34f)
                    lineTo(w * 0.64f, h * 0.50f)
                }
                drawPath(p, color = color, style = stroke)
            }
            "uturn" -> {
                val p = Path().apply {
                    moveTo(w * 0.70f, h * 0.82f)
                    lineTo(w * 0.70f, h * 0.38f)
                }
                drawPath(p, color = color, style = stroke)
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.30f, h * 0.16f),
                    size = Size(w * 0.40f, h * 0.40f),
                    style = stroke
                )
                val head = Path().apply {
                    moveTo(w * 0.30f, h * 0.38f)
                    lineTo(w * 0.30f, h * 0.72f)
                    moveTo(w * 0.16f, h * 0.56f)
                    lineTo(w * 0.30f, h * 0.74f)
                    lineTo(w * 0.44f, h * 0.56f)
                }
                drawPath(head, color = color, style = stroke)
            }
            "roundabout" -> {
                drawCircle(color = color, radius = w * 0.22f, center = Offset(w * 0.5f, h * 0.52f), style = stroke)
                drawLine(color, Offset(w * 0.5f, h * 0.74f), Offset(w * 0.5f, h * 0.90f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.5f, h * 0.30f), Offset(w * 0.5f, h * 0.14f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
            }
            "arrive" -> {
                drawCircle(color = color, radius = w * 0.28f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawCircle(color = color, radius = w * 0.10f, center = Offset(w * 0.5f, h * 0.5f))
            }
            else -> {
                val p = Path().apply {
                    moveTo(w * 0.5f, h * 0.85f)
                    lineTo(w * 0.5f, h * 0.20f)
                    moveTo(w * 0.28f, h * 0.42f)
                    lineTo(w * 0.5f, h * 0.18f)
                    lineTo(w * 0.72f, h * 0.42f)
                }
                drawPath(p, color = color, style = stroke)
            }
        }
    }
}

@Composable
private fun MemoryAndReviewTab(
    pendingCommitments: List<CommitmentEntity>,
    dailyReviews: List<DailyReviewEntity>,
    onCompleteCommitment: (Long) -> Unit,
    onGenerateReviewNow: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "待办与承诺 (${pendingCommitments.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Button(
                    onClick = onGenerateReviewNow,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = Color(0xFF041421))
                ) {
                    Text("生成今日复盘", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (pendingCommitments.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Text(
                        "暂无待完成承诺，录音中提到的约定会自动提取到这里。",
                        fontSize = 13.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(pendingCommitments, key = { it.id }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = false,
                            onCheckedChange = { onCompleteCommitment(item.id) },
                            colors = CheckboxDefaults.colors(uncheckedColor = AccentCyan)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                            if (item.detail.isNotBlank() && item.detail != item.title) {
                                Text(item.detail, fontSize = 12.sp, color = TextSecondary)
                            }
                        }
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TextMuted)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text("每日心力复盘", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }

        items(dailyReviews, key = { it.dateKey }) { rev ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${rev.dateKey} · 均分 ${rev.avgScore} · 最低电量 ${rev.minBb}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentCyan
                    )
                    Text(rev.aiReviewMd, fontSize = 14.sp, lineHeight = 21.sp, color = TextPrimary)
                    Text("规律: ${rev.keyPatterns}", fontSize = 12.sp, color = AccentEmerald)
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(db: MindOrbDatabase, settings: SettingsRepository) {
    val context = LocalContext.current

    var aiMode by remember { mutableStateOf(settings.aiMode) }
    var geminiKey by remember { mutableStateOf(settings.geminiApiKey) }
    var geminiModel by remember { mutableStateOf(settings.geminiModel) }
    var asrUrl by remember { mutableStateOf(settings.asrBaseUrl) }
    var asrKey by remember { mutableStateOf(settings.asrApiKey) }
    var asrModel by remember { mutableStateOf(settings.asrModel) }
    var llmUrl by remember { mutableStateOf(settings.llmBaseUrl) }
    var llmKey by remember { mutableStateOf(settings.llmApiKey) }
    var llmModel by remember { mutableStateOf(settings.llmModel) }

    var portText by remember { mutableStateOf(settings.localPort.toString()) }
    var tokenText by remember { mutableStateOf(settings.authToken) }
    var preferBtMic by remember { mutableStateOf(settings.preferBluetoothMic) }
    var audioRetentionHours by remember { mutableIntStateOf(settings.audioRetentionHours) }

    var alertPostRec by remember { mutableStateOf(settings.alertPostRecording) }
    var alertDrain by remember { mutableStateOf(settings.alertEnergyDrain) }
    var alertDaily by remember { mutableStateOf(settings.alertDailyReview) }
    var pluginDue by remember { mutableStateOf(settings.pluginCommitmentDue) }
    var pluginPreMeeting by remember { mutableStateOf(settings.pluginPreMeetingBrief) }

    var githubRepo by remember { mutableStateOf(settings.githubRepo) }
    var githubToken by remember { mutableStateOf(settings.githubToken) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingApk by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var updateInfo by remember { mutableStateOf<ReleaseUpdateInfo?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }
    val updater = remember { GitHubReleaseUpdater(context) }
    val scope = rememberCoroutineScope()

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = AccentCyan,
        unfocusedBorderColor = ObsidianBorder,
        focusedLabelColor = AccentCyan,
        unfocusedLabelColor = TextSecondary
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("AI 语音与记忆大脑配置", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = aiMode == AiMode.GEMINI_AUDIO,
                onClick = { aiMode = AiMode.GEMINI_AUDIO },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                    selectedLabelColor = AccentCyan
                ),
                label = { Text("Gemini 原生音频") }
            )
            FilterChip(
                selected = aiMode == AiMode.ASR_PLUS_LLM,
                onClick = { aiMode = AiMode.ASR_PLUS_LLM },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                    selectedLabelColor = AccentCyan
                ),
                label = { Text("ASR + OpenAI 兼容") }
            )
        }

        if (aiMode == AiMode.GEMINI_AUDIO) {
            OutlinedTextField(
                value = geminiKey,
                onValueChange = { geminiKey = it },
                label = { Text("Gemini API Key") },
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = geminiModel,
                onValueChange = { geminiModel = it },
                label = { Text("Gemini 模型") },
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors,
                singleLine = true
            )
        } else {
            OutlinedTextField(
                value = asrUrl,
                onValueChange = { asrUrl = it },
                label = { Text("ASR Base URL") },
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = asrKey,
                onValueChange = { asrKey = it },
                label = { Text("ASR API Key") },
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = asrModel,
                onValueChange = { asrModel = it },
                label = { Text("ASR 模型 (如 whisper-1)") },
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = llmUrl,
                onValueChange = { llmUrl = it },
                label = { Text("LLM Base URL (如 DeepSeek / 通义)") },
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = llmKey,
                onValueChange = { llmKey = it },
                label = { Text("LLM API Key") },
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors,
                singleLine = true
            )
            OutlinedTextField(
                value = llmModel,
                onValueChange = { llmModel = it },
                label = { Text("LLM 模型") },
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors,
                singleLine = true
            )
        }

        Text("本地蓝牙桥接 (127.0.0.1)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        OutlinedTextField(
            value = portText,
            onValueChange = { portText = it },
            label = { Text("本地端口 (需与手表设置一致)") },
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors,
            singleLine = true
        )
        OutlinedTextField(
            value = tokenText,
            onValueChange = { tokenText = it },
            label = { Text("共享密钥 X-MindOrb-Token") },
            modifier = Modifier.fillMaxWidth(),
            colors = fieldColors,
            singleLine = true
        )

        SettingToggleRow("优先使用蓝牙耳机麦克风", preferBtMic) { preferBtMic = it }

        Text("录音原音保留时长", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "立即删除", 24 to "保留 1 天", 72 to "保留 3 天").forEach { (hrs, label) ->
                FilterChip(
                    selected = audioRetentionHours == hrs,
                    onClick = { audioRetentionHours = hrs },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = AccentCyan
                    ),
                    label = { Text(label) }
                )
            }
        }
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, ObsidianBorder),
            onClick = {
                settings.audioRetentionHours = audioRetentionHours
                scope.launch {
                    val count = AudioCleanupWorker.cleanupExpiredAudio(context, db, settings)
                    Toast.makeText(context, "已清理 $count 条到期原音", Toast.LENGTH_SHORT).show()
                }
            }
        ) {
            Text("立即清理到期原音", color = TextSecondary)
        }

        Text("主动提醒策略", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        SettingToggleRow("一期：录音结束秒出摘要推送", alertPostRec) { alertPostRec = it }
        SettingToggleRow("一期：高压力+低电量心力预警", alertDrain) { alertDrain = it }
        SettingToggleRow("一期：每日 21:30 心力复盘推送", alertDaily) { alertDaily = it }
        SettingToggleRow("二期预留：承诺到期主动提醒", pluginDue) { pluginDue = it }
        SettingToggleRow("二期预留：会前历史记忆简报", pluginPreMeeting) { pluginPreMeeting = it }

        Button(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = Color(0xFF041421)),
            onClick = {
                settings.aiMode = aiMode
                settings.geminiApiKey = geminiKey
                settings.geminiModel = geminiModel
                settings.asrBaseUrl = asrUrl
                settings.asrApiKey = asrKey
                settings.asrModel = asrModel
                settings.llmBaseUrl = llmUrl
                settings.llmApiKey = llmKey
                settings.llmModel = llmModel
                settings.localPort = portText.toIntOrNull() ?: 18765
                settings.authToken = tokenText
                settings.preferBluetoothMic = preferBtMic
                settings.audioRetentionHours = audioRetentionHours
                settings.alertPostRecording = alertPostRec
                settings.alertEnergyDrain = alertDrain
                settings.alertDailyReview = alertDaily
                settings.pluginCommitmentDue = pluginDue
                settings.pluginPreMeetingBrief = pluginPreMeeting
                settings.githubRepo = githubRepo
                settings.githubToken = githubToken
                if (alertDaily) {
                    DailyReviewWorker.scheduleDaily(context, settings.dailyReviewHour, settings.dailyReviewMinute)
                }
                Toast.makeText(context, "配置已保存", Toast.LENGTH_SHORT).show()
            }
        ) {
            Text("保存配置", fontWeight = FontWeight.SemiBold)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            border = BorderStroke(1.dp, ObsidianBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("应用更新 (GitHub Release)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("v${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = AccentCyan)
                }
                OutlinedTextField(
                    value = githubRepo,
                    onValueChange = { githubRepo = it },
                    label = { Text("GitHub 仓库 (例: owner/mindorb)") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors,
                    singleLine = true
                )
                OutlinedTextField(
                    value = githubToken,
                    onValueChange = { githubToken = it },
                    label = { Text("GitHub Token (私有库选填，公开留空)") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors,
                    singleLine = true
                )
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isCheckingUpdate && !isDownloadingApk,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.5f)),
                    onClick = {
                        settings.githubRepo = githubRepo
                        settings.githubToken = githubToken
                        isCheckingUpdate = true
                        updateError = null
                        updateInfo = null
                        scope.launch {
                            val res = updater.checkLatestRelease(githubRepo, githubToken)
                            isCheckingUpdate = false
                            res.onSuccess { updateInfo = it }
                                .onFailure { updateError = it.message ?: "检查失败" }
                        }
                    }
                ) {
                    Text(
                        text = if (isCheckingUpdate) "正在检查 GitHub Release…" else "从 GitHub Release 检查更新",
                        color = AccentCyan,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (updateError != null) {
                    Text(updateError!!, fontSize = 12.sp, color = AccentRose)
                }

                updateInfo?.let { info ->
                    if (!info.hasUpdate) {
                        Text(
                            "已是最新版本（当前 v${info.currentVersion}，最新 v${info.latestVersion}）",
                            fontSize = 12.sp,
                            color = AccentEmerald
                        )
                    } else {
                        val sizeMb = String.format(Locale.US, "%.1f MB", info.apkSizeBytes / 1048576.0)
                        Text(
                            "发现新版本 v${info.latestVersion} · ${info.apkName} ($sizeMb)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentEmerald
                        )
                        if (info.releaseNotes.isNotBlank()) {
                            Text(
                                info.releaseNotes.take(240),
                                fontSize = 12.sp,
                                color = TextSecondary,
                                lineHeight = 18.sp
                            )
                        }
                        if (isDownloadingApk) {
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = AccentCyan,
                                trackColor = ObsidianElevated
                            )
                            Text(
                                "正在下载… ${(downloadProgress * 100).toInt()}%",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        } else {
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentEmerald,
                                    contentColor = Color(0xFF041A12)
                                ),
                                onClick = {
                                    isDownloadingApk = true
                                    downloadProgress = 0f
                                    updateError = null
                                    scope.launch {
                                        val dlRes = updater.downloadApk(info, githubToken) { p ->
                                            downloadProgress = p
                                        }
                                        isDownloadingApk = false
                                        dlRes.onSuccess { file ->
                                            val started = updater.launchApkInstaller(file)
                                            if (!started) {
                                                Toast.makeText(
                                                    context,
                                                    "请开启「允许安装未知应用」后再次点击下载安装",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }.onFailure { err ->
                                            updateError = err.message ?: "下载失败"
                                        }
                                    }
                                }
                            ) {
                                Text("下载并安装 v${info.latestVersion}", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            border = BorderStroke(1.dp, ObsidianBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("手机端必做防杀检查清单", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text("1. 将 MindOrb 心力球 与 Garmin Connect 同时加入系统电池优化白名单（不受限制）。", fontSize = 12.sp, color = TextSecondary)
                Text("2. 在 Garmin Connect → 设置 → 通知 → 应用通知 中勾选开启 MindOrb 心力球。", fontSize = 12.sp, color = TextSecondary)
                Text("3. 手表 Connect IQ 设置里的端口与 Token 必须与上方保持一致。", fontSize = 12.sp, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
            .background(ObsidianSurface)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AccentCyan)
        )
    }
}

private fun formatSec(sec: Int): String {
    val m = sec / 60
    val s = sec % 60
    return "%02d:%02d".format(m, s)
}

private fun formatTs(ts: Long): String {
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
}

private fun formatShortTime(ts: Long): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
}
