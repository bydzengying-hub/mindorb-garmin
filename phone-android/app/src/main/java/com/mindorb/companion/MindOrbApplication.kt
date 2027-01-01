package com.mindorb.companion

import android.app.Application
import com.mindorb.companion.data.prefs.SettingsRepository
import com.mindorb.companion.nav.NavNotificationListenerService
import com.mindorb.companion.worker.AudioCleanupWorker
import com.mindorb.companion.worker.DailyReviewWorker

class MindOrbApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val settings = SettingsRepository(this)
        if (settings.alertDailyReview) {
            DailyReviewWorker.scheduleDaily(this, settings.dailyReviewHour, settings.dailyReviewMinute)
        }
        AudioCleanupWorker.schedulePeriodic(this)
        NavNotificationListenerService.ensureComponentEnabled(this)
        NavNotificationListenerService.requestRebindIfNeeded(this)
    }
}
