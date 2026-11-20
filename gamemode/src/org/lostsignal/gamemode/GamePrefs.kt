/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lostsignal.gamemode

import android.content.Context
import android.content.SharedPreferences

class GamePrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.createDeviceProtectedStorageContext()
            .getSharedPreferences(NAME, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var performance: Boolean
        get() = prefs.getBoolean(KEY_PERFORMANCE, true)
        set(value) = prefs.edit().putBoolean(KEY_PERFORMANCE, value).apply()

    var lockRefresh: Boolean
        get() = prefs.getBoolean(KEY_LOCK_REFRESH, true)
        set(value) = prefs.edit().putBoolean(KEY_LOCK_REFRESH, value).apply()

    var bypass: Boolean
        get() = prefs.getBoolean(KEY_BYPASS, false)
        set(value) = prefs.edit().putBoolean(KEY_BYPASS, value).apply()

    var bypassMinBattery: Int
        get() = prefs.getInt(KEY_BYPASS_MIN, DEFAULT_BYPASS_MIN)
        set(value) = prefs.edit().putInt(KEY_BYPASS_MIN, value).apply()

    val games: Set<String>
        get() = HashSet(prefs.getStringSet(KEY_GAMES, emptySet()) ?: emptySet())

    fun isGame(pkg: String): Boolean = pkg in games

    fun setGame(pkg: String, on: Boolean) {
        val updated = games.toMutableSet()
        if (on) updated.add(pkg) else updated.remove(pkg)
        prefs.edit().putStringSet(KEY_GAMES, updated).apply()
    }

    companion object {
        private const val NAME = "gamemode"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_PERFORMANCE = "performance"
        private const val KEY_LOCK_REFRESH = "lock_refresh"
        private const val KEY_BYPASS = "bypass"
        private const val KEY_BYPASS_MIN = "bypass_min_battery"
        private const val KEY_GAMES = "games"

        const val DEFAULT_BYPASS_MIN = 60
    }
}
