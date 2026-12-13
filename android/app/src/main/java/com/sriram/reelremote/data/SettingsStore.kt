package com.sriram.reelremote.data

import android.content.Context
import android.content.SharedPreferences
import com.sriram.reelremote.network.LanAddressValidator

data class UserPreferences(
    val keepAwake: Boolean = true,
    val hapticFeedback: Boolean = true,
    val reducedMotion: Boolean = false,
    val lastHost: String = "",
    val lastPort: String = LanAddressValidator.DEFAULT_PORT.toString()
)

/**
 * Lightweight local preference store using private SharedPreferences so
 * interface settings and last-used LAN endpoint persist across app restarts.
 */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun load(): UserPreferences = UserPreferences(
        keepAwake = prefs.getBoolean(KEY_KEEP_AWAKE, true),
        hapticFeedback = prefs.getBoolean(KEY_HAPTIC_FEEDBACK, true),
        reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false),
        lastHost = prefs.getString(KEY_LAST_HOST, "") ?: "",
        lastPort = prefs.getString(KEY_LAST_PORT, LanAddressValidator.DEFAULT_PORT.toString())
            ?: LanAddressValidator.DEFAULT_PORT.toString()
    )

    fun setKeepAwake(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_AWAKE, enabled).apply()
    }

    fun setHapticFeedback(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTIC_FEEDBACK, enabled).apply()
    }

    fun setReducedMotion(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCED_MOTION, enabled).apply()
    }

    fun setLastEndpoint(host: String, port: String) {
        prefs.edit()
            .putString(KEY_LAST_HOST, host.trim())
            .putString(KEY_LAST_PORT, port.trim())
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "lazy_ram_solutions_prefs"
        const val KEY_KEEP_AWAKE = "keep_awake"
        const val KEY_HAPTIC_FEEDBACK = "haptic_feedback"
        const val KEY_REDUCED_MOTION = "reduced_motion"
        const val KEY_LAST_HOST = "last_host"
        const val KEY_LAST_PORT = "last_port"
    }
}
