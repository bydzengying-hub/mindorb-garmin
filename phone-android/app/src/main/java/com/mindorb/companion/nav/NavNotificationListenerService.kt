package com.mindorb.companion.nav

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NavNotificationListenerService : NotificationListenerService() {

    private val watchedPackages = setOf(
        NavNotificationParser.PKG_AMAP,
        NavNotificationParser.PKG_GMAPS
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching {
            activeNotifications?.forEach { sbn ->
                if (sbn.packageName in watchedPackages) {
                    handleNotification(sbn)
                }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        if (item.packageName !in watchedPackages) return
        handleNotification(item)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        if (item.packageName !in watchedPackages) return

        val stillActive = runCatching {
            activeNotifications?.any { other ->
                other.packageName == item.packageName &&
                    other.key != item.key &&
                    ((other.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0)
            } == true
        }.getOrDefault(false)

        if (!stillActive) {
            NavStateStore.clearNavigation(NavNotificationParser.sourceLabel(item.packageName))
            NavWatchNotifier.clear(applicationContext)
        }
    }

    private fun handleNotification(sbn: StatusBarNotification) {
        val isOngoing = (sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val parsed = NavNotificationParser.parse(applicationContext, sbn.packageName, sbn.notification, isOngoing)
        if (parsed != null) {
            NavStateStore.updateRawDebug(parsed.rawSummary)
            NavStateStore.updateTurn(
                source = parsed.source,
                maneuver = parsed.maneuver,
                distance = parsed.distance,
                distM = parsed.distM,
                road = parsed.road,
                instruction = parsed.instruction,
                eta = parsed.eta
            )
            NavWatchNotifier.onTurnUpdated(applicationContext, NavStateStore.state.value)
        }
    }

    companion object {
        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, NavNotificationListenerService::class.java).flattenToString()
            val shortTarget = "${context.packageName}/.nav.NavNotificationListenerService"
            return flat.contains(target) || flat.contains(shortTarget)
        }
    }
}
