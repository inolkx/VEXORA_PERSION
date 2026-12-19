package com.vexora.app.data

import android.content.Context

/** Small flags the VPN process reads directly (kill switch and split tunneling). */
object VpnPrefs {
    private const val NAME = "vexora_vpn"

    private fun prefs(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun splitOn(c: Context): Boolean = prefs(c).getBoolean("split_on", false)

    fun setSplitOn(c: Context, value: Boolean) {
        prefs(c).edit().putBoolean("split_on", value).apply()
    }

    fun apps(c: Context): Set<String> = prefs(c).getStringSet("split_apps", emptySet())?.toSet() ?: emptySet()

    fun setApps(c: Context, value: Set<String>) {
        prefs(c).edit().putStringSet("split_apps", value.toSet()).apply()
    }

    fun killSwitch(c: Context): Boolean = prefs(c).getBoolean("kill_switch", false)

    fun setKillSwitch(c: Context, value: Boolean) {
        prefs(c).edit().putBoolean("kill_switch", value).apply()
    }
}
