package com.mindorb.companion.data.prefs

import android.content.Context
import android.content.SharedPreferences

enum class AiMode(val id: String) {
    GEMINI_AUDIO("gemini_audio"),
    ASR_PLUS_LLM("asr_llm");

    companion object {
        fun fromId(raw: String?): AiMode = entries.firstOrNull { it.id == raw } ?: GEMINI_AUDIO
    }
}

class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("mindorb_settings", Context.MODE_PRIVATE)

    var localPort: Int
        get() = prefs.getInt("local_port", 18765)
        set(value) = prefs.edit().putInt("local_port", value.coerceIn(1024, 65535)).apply()

    var authToken: String
        get() = prefs.getString("auth_token", "mindorb-local-token") ?: "mindorb-local-token"
        set(value) = prefs.edit().putString("auth_token", value.trim().ifEmpty { "mindorb-local-token" }).apply()

    var aiMode: AiMode
        get() = AiMode.fromId(prefs.getString("ai_mode", AiMode.GEMINI_AUDIO.id))
        set(value) = prefs.edit().putString("ai_mode", value.id).apply()

    // Mode A: Gemini native multimodal audio
    var geminiApiKey: String
        get() = prefs.getString("gemini_api_key", "") ?: ""
        set(value) = prefs.edit().putString("gemini_api_key", value.trim()).apply()

    var geminiModel: String
        get() = prefs.getString("gemini_model", "gemini-2.5-flash") ?: "gemini-2.5-flash"
        set(value) = prefs.edit().putString("gemini_model", value.trim().ifEmpty { "gemini-2.5-flash" }).apply()

    // Mode B: Whisper/Paraformer ASR + OpenAI-compatible LLM
    var asrBaseUrl: String
        get() = prefs.getString("asr_base_url", "https://api.openai.com/v1") ?: "https://api.openai.com/v1"
        set(value) = prefs.edit().putString("asr_base_url", value.trim().trimEnd('/')).apply()

    var asrApiKey: String
        get() = prefs.getString("asr_api_key", "") ?: ""
        set(value) = prefs.edit().putString("asr_api_key", value.trim()).apply()

    var asrModel: String
        get() = prefs.getString("asr_model", "whisper-1") ?: "whisper-1"
        set(value) = prefs.edit().putString("asr_model", value.trim().ifEmpty { "whisper-1" }).apply()

    var llmBaseUrl: String
        get() = prefs.getString("llm_base_url", "https://api.deepseek.com/v1") ?: "https://api.deepseek.com/v1"
        set(value) = prefs.edit().putString("llm_base_url", value.trim().trimEnd('/')).apply()

    var llmApiKey: String
        get() = prefs.getString("llm_api_key", "") ?: ""
        set(value) = prefs.edit().putString("llm_api_key", value.trim()).apply()

    var llmModel: String
        get() = prefs.getString("llm_model", "deepseek-chat") ?: "deepseek-chat"
        set(value) = prefs.edit().putString("llm_model", value.trim().ifEmpty { "deepseek-chat" }).apply()

    // Audio routing
    var preferBluetoothMic: Boolean
        get() = prefs.getBoolean("prefer_bt_mic", true)
        set(value) = prefs.edit().putBoolean("prefer_bt_mic", value).apply()

    // Phase 1 restrained alerts (default enabled)
    var alertPostRecording: Boolean
        get() = prefs.getBoolean("alert_post_rec", true)
        set(value) = prefs.edit().putBoolean("alert_post_rec", value).apply()

    var alertEnergyDrain: Boolean
        get() = prefs.getBoolean("alert_energy_drain", true)
        set(value) = prefs.edit().putBoolean("alert_energy_drain", value).apply()

    var alertDailyReview: Boolean
        get() = prefs.getBoolean("alert_daily_review", true)
        set(value) = prefs.edit().putBoolean("alert_daily_review", value).apply()

    var dailyReviewHour: Int
        get() = prefs.getInt("daily_review_hour", 21)
        set(value) = prefs.edit().putInt("daily_review_hour", value.coerceIn(0, 23)).apply()

    var dailyReviewMinute: Int
        get() = prefs.getInt("daily_review_minute", 30)
        set(value) = prefs.edit().putInt("daily_review_minute", value.coerceIn(0, 59)).apply()

    // Phase 2 pre-wired plugin slots (default disabled)
    var pluginCommitmentDue: Boolean
        get() = prefs.getBoolean("plugin_commitment_due", false)
        set(value) = prefs.edit().putBoolean("plugin_commitment_due", value).apply()

    var pluginPreMeetingBrief: Boolean
        get() = prefs.getBoolean("plugin_pre_meeting", false)
        set(value) = prefs.edit().putBoolean("plugin_pre_meeting", value).apply()

    var lastDrainAlertTs: Long
        get() = prefs.getLong("last_drain_alert_ts", 0L)
        set(value) = prefs.edit().putLong("last_drain_alert_ts", value).apply()

    // GitHub Release OTA updater
    var githubRepo: String
        get() = prefs.getString("github_repo", "bydzengying-hub/mindorb-garmin") ?: "bydzengying-hub/mindorb-garmin"
        set(value) = prefs.edit().putString("github_repo", value.trim().trim('/')).apply()

    var githubToken: String
        get() = prefs.getString("github_token", "") ?: ""
        set(value) = prefs.edit().putString("github_token", value.trim()).apply()

    // Generic / Huawei Watch GT 2 notification forwarding for navigation turns
    var navWatchNotifyForward: Boolean
        get() = prefs.getBoolean("nav_watch_notify_forward", false)
        set(value) = prefs.edit().putBoolean("nav_watch_notify_forward", value).apply()

    // Self-adaptive guard: set true if OEM ROM revokes listener grant when toggling component state
    var navPmToggleRevoked: Boolean
        get() = prefs.getBoolean("nav_pm_toggle_revoked", false)
        set(value) = prefs.edit().putBoolean("nav_pm_toggle_revoked", value).apply()

    // Raw audio retention after transcription commits (hours: 0 = immediate delete, 24 = 1 day, 72 = 3 days)
    var audioRetentionHours: Int
        get() = prefs.getInt("audio_retention_hours", 24)
        set(value) = prefs.edit().putInt("audio_retention_hours", value.coerceAtLeast(0)).apply()
}
