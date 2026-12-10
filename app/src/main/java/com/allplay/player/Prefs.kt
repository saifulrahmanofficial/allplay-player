package com.allplay.player

import android.content.Context
import java.security.MessageDigest

/** All persisted settings, resume positions and the private-folder PIN. */
object Prefs {
    private const val FILE = "allplay_prefs"

    private fun sp(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ---- settings ----
    fun defaultSpeed(context: Context): Float =
        sp(context).getFloat("default_speed", 1.0f)

    fun setDefaultSpeed(context: Context, speed: Float) {
        sp(context).edit().putFloat("default_speed", speed).apply()
    }

    fun resumeEnabled(context: Context): Boolean =
        sp(context).getBoolean("resume_enabled", true)

    fun setResumeEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean("resume_enabled", enabled).apply()
    }

    // ---- resume positions (keyed by media uri string) ----
    fun resumePosition(context: Context, key: String): Long =
        sp(context).getLong("pos_" + key.hashCode(), 0L)

    fun saveResumePosition(context: Context, key: String, positionMs: Long) {
        sp(context).edit().putLong("pos_" + key.hashCode(), positionMs).apply()
    }

    fun clearResumePosition(context: Context, key: String) {
        sp(context).edit().remove("pos_" + key.hashCode()).apply()
    }

    // ---- private folder PIN (SHA-256 hash only, never the raw PIN) ----
    fun hasPin(context: Context): Boolean =
        sp(context).contains("pin_hash")

    fun setPin(context: Context, pin: String) {
        sp(context).edit().putString("pin_hash", sha256(pin)).apply()
    }

    fun checkPin(context: Context, pin: String): Boolean {
        val stored = sp(context).getString("pin_hash", null) ?: return false
        return stored == sha256(pin)
    }

    private fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
