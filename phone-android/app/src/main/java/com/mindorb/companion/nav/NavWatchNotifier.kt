package com.mindorb.companion.nav

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mindorb.companion.data.prefs.SettingsRepository
import com.mindorb.companion.ui.MainActivity

object NavWatchNotifier {
    const val CHANNEL_ID = "mindorb_nav_msg_v2"
    private const val GROUP_KEY = "mindorb_nav_alerts"
    private const val BASE_NOTIFICATION_ID = 3100

    private var lastPostedId: Int? = null
    private var postCounter = 0
    private var lastNotifiedSeq = -1
    private var notified100 = false
    private var notified30 = false

    @Synchronized
    fun onTurnUpdated(context: Context, state: NavTurnState, forceNotify: Boolean = false) {
        val settings = SettingsRepository(context)
        if (!settings.navWatchNotifyForward) {
            return
        }

        if (!state.active) {
            clear(context)
            return
        }

        val shouldAlert = when {
            forceNotify -> {
                lastNotifiedSeq = state.seq
                notified100 = state.distM in 1..100
                notified30 = state.distM in 1..30
                true
            }
            state.seq != lastNotifiedSeq -> {
                lastNotifiedSeq = state.seq
                notified100 = state.distM in 1..100
                notified30 = state.distM in 1..30
                true
            }
            state.distM in 1..30 && !notified30 -> {
                notified30 = true
                true
            }
            state.distM in 31..100 && !notified100 -> {
                notified100 = true
                true
            }
            else -> false
        }

        if (!shouldAlert) return

        val (glyph, label) = maneuverDisplay(state.maneuver)
        val distPart = state.distance.takeIf { it.isNotBlank() && state.maneuver != "arrive" }?.let { " · $it" }.orEmpty()
        val title = "$glyph $label$distPart"

        val bodyParts = buildList {
            if (state.road.isNotBlank()) add(state.road)
            if (state.eta.isNotBlank()) add(state.eta)
            if (isEmpty() && state.instruction.isNotBlank()) add(state.instruction)
            if (isEmpty()) add("来自 ${state.source.ifBlank { "导航" }}")
        }
        val body = bodyParts.joinToString(" · ")

        postNotification(context, title, body)
    }

    @Synchronized
    fun clear(context: Context) {
        lastNotifiedSeq = -1
        notified100 = false
        notified30 = false
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        lastPostedId?.let { nm.cancel(it) }
        nm.cancel(3001)
        lastPostedId = null
    }

    private fun maneuverDisplay(maneuver: String): Pair<String, String> = when (maneuver) {
        "left" -> "←" to "左转"
        "sharp_left" -> "↙" to "急左转"
        "slight_left" -> "↖" to "左前方"
        "right" -> "→" to "右转"
        "sharp_right" -> "↘" to "急右转"
        "slight_right" -> "↗" to "右前方"
        "uturn" -> "↶" to "掉头"
        "roundabout" -> "↻" to "环岛"
        "arrive" -> "◎" to "到达目的地"
        else -> "↑" to "直行"
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "导航转向消息推送",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "将高德 / Google Maps 关键转向与 100m/30m 提醒转发至华为 GT 2 等通用手表"
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun postNotification(context: Context, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val nextId = BASE_NOTIFICATION_ID + (postCounter++ % 20)
        val prevId = lastPostedId

        val pi = PendingIntent.getActivity(
            context,
            nextId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setTicker("$title - $body")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setGroup(GROUP_KEY)
            .setLocalOnly(false)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(pi)
            .build()

        // Post new rotating ID first, then cancel previous to avoid cancel/notify race in listeners
        nm.notify(nextId, notification)
        if (prevId != null && prevId != nextId) {
            nm.cancel(prevId)
        }
        nm.cancel(3001)
        lastPostedId = nextId
    }
}
