package com.vexora.app.ui
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

object UiPrefs {
    private const val PREFS = "vexora_ui"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** "dark" (default), "light" or "system". */
    fun theme(context: Context): String =
        prefs(context).getString("theme", "dark").takeIf { it in setOf("light", "dark", "navy", "redNight") } ?: "dark"

    /** "fa" (default) or "en". */
    fun language(context: Context): String = prefs(context).getString("language", "fa") ?: "fa"

    /** "red" (default), "blue", "purple" or "yellow". */
    fun accent(context: Context): String = prefs(context).getString("accent", "red") ?: "red"

    fun setAccent(context: Context, value: String) {
        prefs(context).edit().putString("accent", value).apply()
    }

    fun setTheme(context: Context, value: String) {
        prefs(context).edit().putString("theme", value).apply()
    }

    fun setLanguage(context: Context, value: String) {
        prefs(context).edit().putString("language", value).apply()
    }

    /** False on a fresh install until the welcome steps are finished. Updated installs skip them. */
    fun onboarded(context: Context): Boolean {
        val p = prefs(context)
        if (p.contains("onboarded")) return p.getBoolean("onboarded", true)
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val fresh = info.firstInstallTime == info.lastUpdateTime
        p.edit().putBoolean("onboarded", !fresh).apply()
        return !fresh
    }

    fun setOnboarded(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("onboarded", value).apply()
    }

    /** Returns a context that uses the chosen language. */
    fun wrap(context: Context): Context {
        val locale = Locale(language(context))
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(locale))
        return context.createConfigurationContext(config)
    }
}

/** Theme and accent as observable state, so the whole app animates when they change. */
object UiState {
    var theme by mutableStateOf("dark")
    var accent by mutableStateOf("red")
    var onboarded by mutableStateOf(true)

    fun load(context: Context) {
        theme = UiPrefs.theme(context)
        accent = UiPrefs.accent(context)
        onboarded = UiPrefs.onboarded(context)
    }
}
