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
        NavNotificationParser.PKG_GMAPS,
        NavNotificationParser.PKG_BAIDU,
        NavNotificationParser.PKG_WAZE,
        NavNotificationParser.PKG_PETAL
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        NavStateStore.setListenerConnected(true)
        scanActiveNotifications(userTriggered = false)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NavStateStore.setListenerConnected(false)
        if (activeInstance === this) {
            activeInstance = null
        }
        runCatching {
            requestRebind(ComponentName(applicationContext, NavNotificationListenerService::class.java))
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        NavStateStore.setListenerConnected(false)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        if (!isWatchedNavNotification(item)) return
        handleNotification(item)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        if (!isWatchedNavNotification(item)) return

        val removedWasNav = isPersistentNavNotification(item.notification) ||
            NavNotificationParser.parse(applicationContext, item.packageName, item.notification, false) != null
        if (!removedWasNav) return

        val stillActive = runCatching {
            activeNotifications?.any { other ->
                other.packageName == item.packageName &&
                    other.key != item.key &&
                    (isPersistentNavNotification(other.notification) ||
                        NavNotificationParser.parse(applicationContext, other.packageName, other.notification, false) != null)
            } == true
        }.getOrDefault(false)

        if (!stillActive) {
            val isNavCategory = item.notification.category == Notification.CATEGORY_NAVIGATION
            NavStateStore.clearNavigation(NavNotificationParser.sourceLabel(item.packageName, isNavCategory))
            NavWatchNotifier.clear(applicationContext)
        }
    }

    private fun isWatchedNavNotification(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName == applicationContext.packageName) return false
        return sbn.packageName in watchedPackages ||
            sbn.notification.category == Notification.CATEGORY_NAVIGATION
    }

    private fun isPersistentNavNotification(notification: Notification): Boolean {
        val persistentFlags = Notification.FLAG_ONGOING_EVENT or
            Notification.FLAG_NO_CLEAR or
            Notification.FLAG_FOREGROUND_SERVICE
        return (notification.flags and persistentFlags) != 0 ||
            notification.category == Notification.CATEGORY_NAVIGATION
    }

    fun scanActiveNotifications(userTriggered: Boolean): String {
        val all = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val matched = all.filter { isWatchedNavNotification(it) }
        matched.forEach { sbn -> handleNotification(sbn) }
        return if (matched.isEmpty()) {
            if (userTriggered) {
                NavStateStore.updateRawDebug(
                    "监听已连接 · 当前系统通知共 ${all.size} 条，其中地图导航通知 0 条。请确认 Google Maps / 高德地图 的系统通知权限与「导航」通知类别已开启。"
                )
            }
            "监听已连接，未发现进行中的导航通知（共扫 ${all.size} 条）"
        } else {
            "已扫描到 ${matched.size} 条地图通知"
        }
    }

    private fun handleNotification(sbn: StatusBarNotification) {
        val isPersistent = isPersistentNavNotification(sbn.notification)
        val parsed = NavNotificationParser.parse(applicationContext, sbn.packageName, sbn.notification, isPersistent)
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
        } else if (!NavStateStore.state.value.active) {
            val extras = sbn.notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            NavStateStore.updateRawDebug(
                "[已过滤:${sbn.packageName}] flags=0x${sbn.notification.flags.toString(16)} cat=${sbn.notification.category ?: "-"} title=$title text=$text"
            )
        }
    }

    companion object {
        @Volatile
        private var activeInstance: NavNotificationListenerService? = null

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, NavNotificationListenerService::class.java).flattenToString()
            val shortTarget = "${context.packageName}/.nav.NavNotificationListenerService"
            return flat.contains(target) || flat.contains(shortTarget)
        }

        fun isConnected(): Boolean =
            activeInstance != null && NavStateStore.listenerConnected.value

        fun requestRebindIfNeeded(context: Context) {
            if (isEnabled(context) && !isConnected()) {
                runCatching {
                    requestRebind(ComponentName(context, NavNotificationListenerService::class.java))
                }
            }
        }

        fun requestRebindAndScan(context: Context): String {
            if (!isEnabled(context)) {
                return "尚未开启系统「通知使用权」"
            }
            val instance = activeInstance
            if (instance != null) {
                return instance.scanActiveNotifications(userTriggered = true)
            }
            runCatching {
                requestRebind(ComponentName(context, NavNotificationListenerService::class.java))
            }
            NavStateStore.updateRawDebug(
                "权限已勾选但监听服务未绑定（更新 App 后常见）。已请求系统重连；若 3 秒后仍未变为绿色在线，请点「系统设置」关闭再重新打开 MindOrb 通知使用权。"
            )
            return "已请求系统重连通知监听，请稍候 2 秒"
        }
    }
}
