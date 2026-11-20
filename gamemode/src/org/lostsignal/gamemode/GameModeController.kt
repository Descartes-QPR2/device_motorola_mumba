/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lostsignal.gamemode

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.IPowerManager
import android.os.ServiceManager
import android.provider.Settings
import android.util.Log
import java.io.File

class GameModeController(private val context: Context) {

    var active = false
        private set

    private var performanceApplied = false
    private var savedMinRefresh: Float? = null
    private var savedPeakRefresh: Float? = null
    private var savedBypass: String? = null
    private var bypassApplied = false

    fun start(prefs: GamePrefs) {
        if (active) return
        active = true
        if (prefs.performance) setPerformance(true)
        if (prefs.lockRefresh) lockRefresh()
        update(prefs)
        Log.i(TAG, "game mode on")
    }

    fun update(prefs: GamePrefs) {
        if (!active) return
        val want = prefs.bypass && isPlugged() && batteryLevel() >= prefs.bypassMinBattery
        if (want == bypassApplied) return
        if (want && savedBypass == null) savedBypass = read(BYPASS)
        write(BYPASS, if (want) "1" else (savedBypass ?: "0"))
        bypassApplied = want
    }

    fun stop() {
        if (!active) return
        active = false
        if (performanceApplied) setPerformance(false)
        restoreRefresh()
        if (bypassApplied) write(BYPASS, savedBypass ?: "0")
        bypassApplied = false
        savedBypass = null
        Log.i(TAG, "game mode off")
    }

    private fun setPerformance(enabled: Boolean) {
        runCatching {
            IPowerManager.Stub.asInterface(ServiceManager.getService(Context.POWER_SERVICE))
                .setPowerMode(MODE_FIXED_PERFORMANCE, enabled)
            performanceApplied = enabled
        }.onFailure { Log.e(TAG, "setPowerMode($enabled) failed", it) }
    }

    private fun lockRefresh() {
        val resolver = context.contentResolver
        val max = context.getSystemService(DisplayManager::class.java)
            .getDisplay(0)
            .supportedModes
            .maxOfOrNull { it.refreshRate } ?: return
        savedMinRefresh = Settings.System.getFloat(resolver, MIN_REFRESH, -1f)
        savedPeakRefresh = Settings.System.getFloat(resolver, PEAK_REFRESH, -1f)
        Settings.System.putFloat(resolver, MIN_REFRESH, max)
        Settings.System.putFloat(resolver, PEAK_REFRESH, max)
    }

    private fun restoreRefresh() {
        val resolver = context.contentResolver
        savedMinRefresh?.let { restoreSetting(resolver, MIN_REFRESH, it) }
        savedPeakRefresh?.let { restoreSetting(resolver, PEAK_REFRESH, it) }
        savedMinRefresh = null
        savedPeakRefresh = null
    }

    private fun restoreSetting(resolver: android.content.ContentResolver, key: String, value: Float) {
        if (value < 0f) {
            Settings.System.putString(resolver, key, null)
        } else {
            Settings.System.putFloat(resolver, key, value)
        }
    }

    private fun batteryIntent(): Intent? =
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    private fun isPlugged(): Boolean =
        (batteryIntent()?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0

    private fun batteryLevel(): Int {
        val intent = batteryIntent() ?: return 0
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return if (scale > 0) level * 100 / scale else 0
    }

    private fun read(path: String): String? =
        runCatching { File(path).readText().trim() }.getOrNull()

    private fun write(path: String, value: String) {
        runCatching { File(path).writeText(value) }
            .onFailure { Log.e(TAG, "write $value to $path failed", it) }
    }

    companion object {
        private const val TAG = "GameModeController"
        private const val MODE_FIXED_PERFORMANCE = 3
        private const val BYPASS = "/sys/class/power_supply/battery/device/force_charging_disable"
        private const val MIN_REFRESH = "min_refresh_rate"
        private const val PEAK_REFRESH = "peak_refresh_rate"
    }
}
