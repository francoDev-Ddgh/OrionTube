package com.oriontube.app.data.settings

import android.content.Context
import android.content.SharedPreferences

/** Preferencias generales que no dependen del reproductor ni de una pantalla concreta. */
class AppPreferences(context: Context) {
    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("app_preferences", Context.MODE_PRIVATE)

    var themeMode: String
        get() = prefs.getString("theme_mode", THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) = prefs.edit().putString("theme_mode", value).apply()

    var dynamicColor: Boolean
        get() = prefs.getBoolean("dynamic_color", false)
        set(value) = prefs.edit().putBoolean("dynamic_color", value).apply()

    var incognito: Boolean
        get() = prefs.getBoolean("incognito", false)
        set(value) = prefs.edit().putBoolean("incognito", value).apply()

    var autoplay: Boolean
        get() = prefs.getBoolean("autoplay", true)
        set(value) = prefs.edit().putBoolean("autoplay", value).apply()

    var sponsorBlock: Boolean
        get() = prefs.getBoolean("sponsor_block", true)
        set(value) = prefs.edit().putBoolean("sponsor_block", value).apply()

    var cookies: String
        get() = prefs.getString("cookies", "").orEmpty()
        set(value) = prefs.edit().putString("cookies", value.trim()).apply()

    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboarding_done", false)
        set(value) = prefs.edit().putBoolean("onboarding_done", value).apply()

    fun register(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
    }
}
