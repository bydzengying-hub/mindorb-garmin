package com.mindorb.companion.nav

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.mindorb.companion.data.prefs.SettingsRepository
import kotlinx.coroutines.delay

class NavNotificationListenerService : NotificationListenerService() {

    private val watchedPackages = setOf(
        NavNotificationParser.PKG_AMAP,
        NavNotificationParser.PKG_GMAPS,
        NavNotificationParser.PKG_BAIDU,
        NavNotificationParser.PKG_WAZE,
        NavNotificationParser.PKG_PETAL
    )

    override fun onCreate() {
        super.onCreate()
        createdCount++
        refreshDiag(applicationContext)
    }

    override fun onBind(intent: Intent?): IBinder? {
        boundCount++
        refreshDiag(applicationContext)
        return super.onBind(intent)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        NavStateStore.setListenerConnected(true)
        SettingsRepository(applicationContext).navPmToggleRevoked = false
        refreshDiag(applicationContext)
        scanActiveNotifications(userTriggered = false)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (activeInstance === this) {
            activeInstance = null
            NavStateStore.setListenerConnected(false)
        }
        refreshDiag(applicationContext)
        runCatching {
            requestRebind(componentName(applicationContext))
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
            NavStateStore.setListenerConnected(false)
        }
        refreshDiag(applicationContext)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        if (activeInstance !== this || !NavStateStore.listenerConnected.value) {
            activeInstance = this
            NavStateStore.setListenerConnected(true)
            refreshDiag(applicationContext)
        }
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

        @Volatile
        private var createdCount = 0

        @Volatile
        private var boundCount = 0

        @Volatile
        private var lastRebindAction = "none"

        @Volatile
        private var lastPmToggleTs = 0L

        private fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, NavNotificationListenerService::class.java)

        fun isNmGranted(context: Context): Boolean {
            return runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.isNotificationListenerAccessGranted(componentName(context)) == true
            }.getOrDefault(false)
        }

        fun isSecureEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = componentName(context).flattenToString()
            val shortTarget = "${context.packageName}/.nav.NavNotificationListenerService"
            return flat.contains(target) || flat.contains(shortTarget)
        }

        fun isEnabled(context: Context): Boolean =
            isNmGranted(context) || isSecureEnabled(context)

        fun isConnected(): Boolean =
            activeInstance != null && NavStateStore.listenerConnected.value

        fun ensureComponentEnabled(context: Context) {
            runCatching {
                val pm = context.packageManager
                val cn = componentName(context)
                if (pm.getComponentEnabledSetting(cn) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(
                        cn,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        }

        fun refreshDiag(context: Context): String {
            val compState = runCatching {
                context.packageManager.getComponentEnabledSetting(componentName(context))
            }.getOrDefault(-1)
            val compStr = when (compState) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> "DEFAULT"
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> "ENABLED"
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> "DISABLED"
                else -> compState.toString()
            }
            val diag = "nm=${isNmGranted(context)} | secure=${isSecureEnabled(context)} | comp=$compStr | create=$createdCount | bind=$boundCount | conn=${isConnected()} | last=$lastRebindAction"
            NavStateStore.updateListenerDiag(diag)
            return diag
        }

        fun requestRebindIfNeeded(context: Context) {
            val appCtx = context.applicationContext
            ensureComponentEnabled(appCtx)
            if (isEnabled(appCtx) && !isConnected()) {
                lastRebindAction = "requestRebind"
                runCatching {
                    requestRebind(componentName(appCtx))
                }
            }
            refreshDiag(appCtx)
        }

        fun requestRebindAndScan(context: Context): String {
            val appCtx = context.applicationContext
            ensureComponentEnabled(appCtx)
            if (!isEnabled(appCtx)) {
                refreshDiag(appCtx)
                return "尚未开启系统「通知使用权」"
            }
            val instance = activeInstance
            if (instance != null) {
                refreshDiag(appCtx)
                return instance.scanActiveNotifications(userTriggered = true)
            }
            lastRebindAction = "requestRebind"
            runCatching {
                requestRebind(componentName(appCtx))
            }
            refreshDiag(appCtx)
            return "已请求系统重连通知监听，请稍候 2 秒"
        }

        suspend fun forceRebindSuspend(
            context: Context,
            allowPmToggle: Boolean,
            userTriggered: Boolean
        ): String {
            val appCtx = context.applicationContext
            ensureComponentEnabled(appCtx)
            if (!isEnabled(appCtx)) {
                refreshDiag(appCtx)
                return "尚未开启系统「通知使用权」"
            }
            activeInstance?.let { inst ->
                refreshDiag(appCtx)
                return inst.scanActiveNotifications(userTriggered = userTriggered)
            }

            val cn = componentName(appCtx)
            val pm = appCtx.packageManager
            val settings = SettingsRepository(appCtx)

            // Stage 1: standard requestRebind
            lastRebindAction = "requestRebind"
            runCatching { requestRebind(cn) }
            refreshDiag(appCtx)
            delay(1200L)

            activeInstance?.let { inst ->
                refreshDiag(appCtx)
                return "已重连 · " + inst.scanActiveNotifications(userTriggered = userTriggered)
            }

            // Stage 2: guarded PackageManager component toggle (forces ManagedServices.onPackagesChanged())
            val now = System.currentTimeMillis()
            val cooldownOk = userTriggered || (now - lastPmToggleTs >= 30_000L)
            if (allowPmToggle && !settings.navPmToggleRevoked && cooldownOk) {
                lastPmToggleTs = now
                lastRebindAction = "pmToggle+rebind"
                runCatching {
                    try {
                        pm.setComponentEnabledSetting(
                            cn,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    } finally {
                        pm.setComponentEnabledSetting(
                            cn,
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                }
                delay(300L)
                runCatching { requestRebind(cn) }
                delay(1500L)
                refreshDiag(appCtx)

                activeInstance?.let { inst ->
                    return "强力重连成功 · " + inst.scanActiveNotifications(userTriggered = userTriggered)
                }

                if (!isEnabled(appCtx)) {
                    settings.navPmToggleRevoked = true
                    NavStateStore.updateRawDebug(
                        "检测到当前系统重置组件后会取消通知使用权，已自动禁用组件重置。请点「系统设置」重新勾选 MindOrb，并在「应用保活设置」开启自启动与允许后台活动。"
                    )
                    return "系统已重置权限，请点「系统设置」重新开启一次"
                }
            }

            val diag = refreshDiag(appCtx)
            if (userTriggered) {
                NavStateStore.updateRawDebug(
                    "重连未触发系统绑定（$diag）。ColorOS 需同时满足：①在「应用保活设置」开启「允许自启动」和「耗电管理 → 允许完全后台行为」；②点「系统设置」先关再开 MindOrb 通知使用权。"
                )
            }
            return "系统仍未绑定监听，请先检查「应用保活设置」并重开一次通知使用权"
        }
    }
}
