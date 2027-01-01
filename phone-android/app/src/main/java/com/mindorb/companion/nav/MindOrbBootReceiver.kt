package com.mindorb.companion.nav

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mindorb.companion.service.MindOrbForegroundService

class MindOrbBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            NavNotificationListenerService.ensureComponentEnabled(context)
            NavNotificationListenerService.requestRebindIfNeeded(context)
            runCatching {
                MindOrbForegroundService.startService(context)
            }
        }
    }
}
