package com.mindorb.companion.nav

import android.app.Notification
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import android.widget.TextView
import kotlin.math.roundToInt

data class ParsedNavTurn(
    val source: String,
    val maneuver: String,
    val distance: String,
    val distM: Int,
    val road: String,
    val instruction: String,
    val eta: String,
    val rawSummary: String
)

object NavNotificationParser {
    const val PKG_AMAP = "com.autonavi.minimap"
    const val PKG_GMAPS = "com.google.android.apps.maps"
    const val PKG_BAIDU = "com.baidu.BaiduMap"
    const val PKG_WAZE = "com.waze"
    const val PKG_PETAL = "com.huawei.maps.app"

    private val distZhRegex = Regex("""(\d+(?:\.\d+)?)\s*(公里|千米|米)""")
    private val distEnRegex = Regex("""(\d+(?:\.\d+)?)\s*(km|m|mi|ft)\b""", RegexOption.IGNORE_CASE)
    private val etaNoiseRegex = Regex("""(?:预计)?(?:到达|抵达)时间[:：]?\s*\d{1,2}:\d{2}|ETA[:：]?\s*\d{1,2}:\d{2}""", RegexOption.IGNORE_CASE)
    private val etaRegex = Regex("""(\d{1,2}:\d{2}|(?:\d+\s*(?:小时|分钟|hr|hrs|min|mins))+|\d+(?:\.\d+)?\s*(?:公里|km|mi))""", RegexOption.IGNORE_CASE)

    fun sourceLabel(pkg: String, isNavCategory: Boolean = false): String = when (pkg) {
        PKG_AMAP -> "高德"
        PKG_GMAPS -> "Maps"
        PKG_BAIDU -> "百度"
        PKG_WAZE -> "Waze"
        PKG_PETAL -> "花瓣"
        else -> if (isNavCategory) "导航" else ""
    }

    fun parse(context: Context, pkg: String, notification: Notification, isOngoing: Boolean): ParsedNavTurn? {
        val isNavCategory = notification.category == Notification.CATEGORY_NAVIGATION
        val source = sourceLabel(pkg, isNavCategory)
        if (source.isEmpty()) return null

        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val titleBig = extras?.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val summaryText = extras?.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()?.trim().orEmpty()
        val infoText = extras?.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim().orEmpty()
        val shortCriticalText = extras?.getCharSequence("android.shortCriticalText")?.toString()?.trim().orEmpty()
        val lines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .orEmpty()
        val ticker = notification.tickerText?.toString()?.trim().orEmpty()

        // Strictly exclude subText (which holds "到达时间: 20:02") and ETA-noise strings from turn-keyword parsing
        val turnCandidates = mutableListOf<String>()
        listOf(title, titleBig, bigText, text, summaryText, infoText, shortCriticalText).forEach {
            if (it.isNotBlank() && !etaNoiseRegex.containsMatchIn(it)) {
                turnCandidates.add(it)
            }
        }
        lines.forEach {
            if (it.isNotBlank() && !etaNoiseRegex.containsMatchIn(it)) {
                turnCandidates.add(it)
            }
        }

        val allCollected = mutableListOf<String>()
        allCollected.addAll(turnCandidates)
        listOf(summaryText, infoText, shortCriticalText, subText, ticker).forEach {
            if (it.isNotBlank() && !allCollected.contains(it)) allCollected.add(it)
        }

        if (turnCandidates.size < 2 || !containsNavKeyword(turnCandidates.joinToString(" "))) {
            @Suppress("DEPRECATION")
            val rvTexts = extractRemoteViewTexts(context, notification.bigContentView) +
                extractRemoteViewTexts(context, notification.contentView)
            rvTexts.forEach {
                if (it.isNotBlank()) {
                    if (!allCollected.contains(it)) allCollected.add(it)
                    if (!turnCandidates.contains(it) && !etaNoiseRegex.containsMatchIn(it)) {
                        turnCandidates.add(it)
                    }
                }
            }
        }

        val combinedAll = allCollected.distinct().joinToString(" | ").trim()
        if (combinedAll.isBlank()) return null

        val cleanedTurnText = turnCandidates
            .distinct()
            .joinToString(" | ")
            .replace(etaNoiseRegex, "")
            .trim()

        // Filter out non-navigation promotional/background notifications
        val treatAsNav = isOngoing || isNavCategory
        if (!treatAsNav && !containsNavKeyword(cleanedTurnText)) {
            return null
        }
        if (combinedAll.contains("正在定位") && !containsNavKeyword(cleanedTurnText)) {
            return null
        }

        // Priority 1: Explicit maneuver keywords in turn text (without ETA subText)
        val textManeuver = parseManeuverFromText(cleanedTurnText)
        // Priority 2: Classify notification largeIcon / RemoteViews arrow bitmap
        val iconResult = if (textManeuver == null) {
            NavArrowBitmapClassifier.classify(context, notification)
        } else {
            null
        }
        val maneuver = textManeuver ?: iconResult?.maneuver ?: "straight"
        val iconDebug = iconResult?.debugInfo?.let { " | $it" } ?: " | text->$maneuver"

        val (distStr, distM) = parseDistance(cleanedTurnText.ifBlank { combinedAll })
        val eta = parseEta(subText, title, combinedAll)
        val instruction = buildInstruction(title, bigText, text, turnCandidates)
        val road = extractRoadName(title, text, bigText, distStr, maneuver)

        return ParsedNavTurn(
            source = source,
            maneuver = maneuver,
            distance = distStr,
            distM = distM,
            road = road,
            instruction = instruction,
            eta = eta,
            rawSummary = "[$source] $combinedAll$iconDebug"
        )
    }

    private fun containsNavKeyword(s: String): Boolean {
        val lower = s.lowercase()
        val zh = listOf("左转", "右转", "掉头", "调头", "直行", "前行", "向北", "向南", "向东", "向西", "前往", "驶入", "到达时间", "靠左", "靠右", "环岛", "已到达", "即将到达", "到达目的地", "进入", "出口", "导航", "米后", "公里后", "向左", "向右", "前方", "目的地")
        val en = listOf("turn ", "left", "right", "u-turn", "uturn", "straight", "continue", "merge", "exit", "roundabout", "arrived", "destination", "head ", "keep ", "onto ", "toward", "towards", "north", "south", "east", "west", "in ")
        return zh.any { s.contains(it) } || en.any { lower.contains(it) }
    }

    fun parseManeuverFromText(raw: String): String? {
        val s = raw.replace(etaNoiseRegex, "")
        val lower = s.lowercase()
        return when {
            s.contains("已到达") || s.contains("即将到达") || s.contains("到达目的地") || s.contains("目的地在") ||
                lower.contains("you have arrived") || lower.contains("arrived at") || lower.contains("destination is on") -> "arrive"
            s.contains("掉头") || s.contains("调头") || lower.contains("u-turn") || lower.contains("uturn") -> "uturn"
            s.contains("环岛") || lower.contains("roundabout") || lower.contains("rotary") -> "roundabout"
            s.contains("左后") || s.contains("急左") || lower.contains("sharp left") -> "sharp_left"
            s.contains("右后") || s.contains("急右") || lower.contains("sharp right") -> "sharp_right"
            s.contains("左前") || s.contains("靠左") || s.contains("稍向左") || lower.contains("slight left") || lower.contains("keep left") || lower.contains("bear left") -> "slight_left"
            s.contains("右前") || s.contains("靠右") || s.contains("稍向右") || lower.contains("slight right") || lower.contains("keep right") || lower.contains("bear right") -> "slight_right"
            s.contains("左转") || s.contains("向左") || lower.contains("turn left") || Regex("""\bleft\b""").containsMatchIn(lower) -> "left"
            s.contains("右转") || s.contains("向右") || lower.contains("turn right") || Regex("""\bright\b""").containsMatchIn(lower) -> "right"
            s.contains("直行") || lower.contains("straight") || lower.contains("continue") -> "straight"
            else -> null
        }
    }

    fun parseDistance(raw: String): Pair<String, Int> {
        distZhRegex.find(raw)?.let { m ->
            val num = m.groupValues[1].toDoubleOrNull() ?: return "" to -1
            val unit = m.groupValues[2]
            return if (unit == "公里" || unit == "千米") {
                val formatted = if (num >= 10) "${num.roundToInt()}km" else "${m.groupValues[1]}km"
                formatted to (num * 1000.0).roundToInt()
            } else {
                "${num.roundToInt()}米" to num.roundToInt()
            }
        }
        distEnRegex.find(raw)?.let { m ->
            val num = m.groupValues[1].toDoubleOrNull() ?: return "" to -1
            val unit = m.groupValues[2].lowercase()
            return when (unit) {
                "km" -> "${m.groupValues[1]}km" to (num * 1000.0).roundToInt()
                "m" -> "${num.roundToInt()}米" to num.roundToInt()
                "mi" -> "${m.groupValues[1]}mi" to (num * 1609.34).roundToInt()
                "ft" -> "${num.roundToInt()}ft" to (num * 0.3048).roundToInt()
                else -> "" to -1
            }
        }
        return "" to -1
    }

    private fun parseEta(subText: String, title: String, combined: String): String {
        val candidate = subText.trim()
        if (candidate.isNotBlank() && candidate.length <= 24) {
            return candidate
        }
        val matches = etaRegex.findAll(combined).map { it.value.trim() }.distinct().toList()
        if (matches.isEmpty()) return ""
        val filtered = matches.filterNot { it == title }.take(2)
        return filtered.joinToString(" · ").take(24)
    }

    private fun buildInstruction(title: String, bigText: String, text: String, collected: List<String>): String {
        val best = listOf(bigText, text, title).firstOrNull { it.isNotBlank() && containsNavKeyword(it) }
            ?: collected.firstOrNull().orEmpty()
        return best.replace('\n', ' ').trim().take(80)
    }

    private fun extractRoadName(title: String, text: String, bigText: String, distStr: String, maneuver: String): String {
        val full = listOf(title, bigText, text)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .replace(etaNoiseRegex, "")
        val quotedRoad = Regex("""(?:前行到|前往|进入|驶入|沿|往)\s*[“"]([^”"]{1,24})[”"]""")
            .find(full)?.groupValues?.getOrNull(1)?.trim()
        if (!quotedRoad.isNullOrBlank()) {
            return quotedRoad
        }
        val zhRoad = Regex("""(?:前行到|进入|驶入|上|沿|往|前往|toward|onto|on)\s*([^\s,，。|]+)""", RegexOption.IGNORE_CASE)
            .find(full)?.groupValues?.getOrNull(1)?.trim(' ', '“', '”', '"', '\'')
        if (!zhRoad.isNullOrBlank() && zhRoad.length <= 18) {
            return zhRoad
        }
        val candidate = listOf(text, title)
            .map {
                it.replace(etaNoiseRegex, "")
                    .replace(distZhRegex, "")
                    .replace(distEnRegex, "")
                    .trim(' ', '-', '·', '，', ',', '|')
            }
            .firstOrNull { it.isNotBlank() && it != distStr && it.length in 2..20 }
        if (!candidate.isNullOrBlank()) {
            return candidate
        }
        return when (maneuver) {
            "left" -> "左转"
            "right" -> "右转"
            "slight_left" -> "左前方"
            "slight_right" -> "右前方"
            "sharp_left" -> "急左转"
            "sharp_right" -> "急右转"
            "uturn" -> "前方掉头"
            "roundabout" -> "进入环岛"
            "arrive" -> "目的地"
            else -> "继续直行"
        }
    }

    private fun extractRemoteViewTexts(context: Context, rv: RemoteViews?): List<String> {
        if (rv == null) return emptyList()
        return runCatching {
            val view = rv.apply(context, null)
            val result = mutableListOf<String>()
            collectTextViews(view, result)
            result
        }.getOrDefault(emptyList())
    }

    private fun collectTextViews(view: View?, out: MutableList<String>) {
        if (view == null || out.size >= 10) return
        if (view is TextView) {
            val s = view.text?.toString()?.trim()
            if (!s.isNullOrBlank()) out.add(s)
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectTextViews(view.getChildAt(i), out)
            }
        }
    }
}
