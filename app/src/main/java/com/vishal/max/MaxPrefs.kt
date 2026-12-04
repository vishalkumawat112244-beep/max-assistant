package com.vishal.max

import android.content.Context
import android.content.SharedPreferences

class MaxPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("max_assistant_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_GROQ_API = "groq_api_key"
        private const val KEY_CARTESIA_API = "cartesia_api_key"
        private const val KEY_CARTESIA_VOICE_ID = "cartesia_voice_id"
        private const val KEY_THEME_COLOR = "theme_color_hex"

        private const val KEY_SCREEN_READING = "screen_reading"
        private const val KEY_SCREEN_CONTROL = "screen_control"
        private const val KEY_CALL_ASSISTANT = "call_assistant"
        private const val KEY_NOTIFICATION_ACCESS = "notification_access"
        private const val KEY_BUBBLE_ENABLED = "bubble_enabled"
        private const val KEY_IS_MUTED = "is_muted"
        private const val KEY_MEMORY_NOTES = "memory_notes"

        const val DEFAULT_CARTESIA_VOICE_ID = "79a125e8-cd45-4c13-8a67-188112f4dd22"
        const val DEFAULT_THEME_COLOR = "#00B4FF"
    }

    var userName: String
        get() = prefs.getString(KEY_USER_NAME, "Vishal") ?: "Vishal"
        set(value) = prefs.edit().putString(KEY_USER_NAME, value.trim().ifEmpty { "Vishal" }).apply()

    var groqApiKey: String
        get() = prefs.getString(KEY_GROQ_API, "") ?: ""
        set(value) = prefs.edit().putString(KEY_GROQ_API, value.trim()).apply()

    var cartesiaApiKey: String
        get() = prefs.getString(KEY_CARTESIA_API, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CARTESIA_API, value.trim()).apply()

    var cartesiaVoiceId: String
        get() = prefs.getString(KEY_CARTESIA_VOICE_ID, DEFAULT_CARTESIA_VOICE_ID) ?: DEFAULT_CARTESIA_VOICE_ID
        set(value) = prefs.edit().putString(
            KEY_CARTESIA_VOICE_ID,
            value.trim().ifEmpty { DEFAULT_CARTESIA_VOICE_ID }
        ).apply()

    var themeColorHex: String
        get() = prefs.getString(KEY_THEME_COLOR, DEFAULT_THEME_COLOR) ?: DEFAULT_THEME_COLOR
        set(value) = prefs.edit().putString(KEY_THEME_COLOR, value).apply()

    var isScreenReadingEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCREEN_READING, true)
        set(value) = prefs.edit().putBoolean(KEY_SCREEN_READING, value).apply()

    var isScreenControlEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCREEN_CONTROL, true)
        set(value) = prefs.edit().putBoolean(KEY_SCREEN_CONTROL, value).apply()

    var isCallAssistantEnabled: Boolean
        get() = prefs.getBoolean(KEY_CALL_ASSISTANT, false)
        set(value) = prefs.edit().putBoolean(KEY_CALL_ASSISTANT, value).apply()

    var isNotificationAccessEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATION_ACCESS, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATION_ACCESS, value).apply()

    var isBubbleEnabled: Boolean
        get() = prefs.getBoolean(KEY_BUBBLE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_BUBBLE_ENABLED, value).apply()

    var isMuted: Boolean
        get() = prefs.getBoolean(KEY_IS_MUTED, false)
        set(value) = prefs.edit().putBoolean(KEY_IS_MUTED, value).apply()

    var memoryNotes: String
        get() = prefs.getString(KEY_MEMORY_NOTES, "") ?: ""
        set(value) = prefs.edit().putString(KEY_MEMORY_NOTES, value.trim()).apply()
}
