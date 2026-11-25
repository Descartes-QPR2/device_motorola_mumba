/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.profiles

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class InstalledAppItem(
    val label: String,
    val pkg: String,
    val icon: ImageBitmap?
)

enum class ThermalProfile(val key: String) {
    DEFAULT("default"),
    BATTERY("battery"),
    BROWSER("browser"),
    CAMERA("camera"),
    VIDEO("video"),
    GAMING("gaming"),
    BENCHMARK("benchmark");

    companion object {
        fun fromKey(key: String?): ThermalProfile =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

class AppProfilePrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var refreshRateEnabled: Boolean
        get() = prefs.getBoolean(KEY_RR_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_RR_ENABLED, value).apply()

    var thermalEnabled: Boolean
        get() = prefs.getBoolean(KEY_THERMAL_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_THERMAL_ENABLED, value).apply()

    fun getAppRefreshRate(pkg: String): Int =
        prefs.getInt(RR_PREFIX + pkg, 0)

    fun setAppRefreshRate(pkg: String, hz: Int) {
        val editor = prefs.edit()
        if (hz <= 0) editor.remove(RR_PREFIX + pkg) else editor.putInt(RR_PREFIX + pkg, hz)
        editor.apply()
    }

    fun getAllRefreshRates(): Map<String, Int> =
        prefs.all.entries
            .filter { it.key.startsWith(RR_PREFIX) && it.value is Int }
            .associate { it.key.removePrefix(RR_PREFIX) to (it.value as Int) }

    fun clearAllRefreshRates() {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(RR_PREFIX) }.forEach { editor.remove(it) }
        editor.apply()
    }

    fun getAppThermalProfile(pkg: String): ThermalProfile =
        ThermalProfile.fromKey(prefs.getString(THERMAL_PREFIX + pkg, ThermalProfile.DEFAULT.key))

    fun setAppThermalProfile(pkg: String, profile: ThermalProfile) {
        val editor = prefs.edit()
        if (profile == ThermalProfile.DEFAULT) {
            editor.remove(THERMAL_PREFIX + pkg)
        } else {
            editor.putString(THERMAL_PREFIX + pkg, profile.key)
        }
        editor.apply()
    }

    fun getAllThermalProfiles(): Map<String, ThermalProfile> =
        prefs.all.entries
            .filter { it.key.startsWith(THERMAL_PREFIX) && it.value is String }
            .associate {
                it.key.removePrefix(THERMAL_PREFIX) to ThermalProfile.fromKey(it.value as String)
            }

    fun clearAllThermalProfiles() {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(THERMAL_PREFIX) }.forEach { editor.remove(it) }
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "moto_app_profiles"
        private const val KEY_RR_ENABLED = "rr_enabled"
        private const val KEY_THERMAL_ENABLED = "thermal_enabled"
        private const val RR_PREFIX = "rr_"
        private const val THERMAL_PREFIX = "thermal_"
    }
}

fun loadLaunchableApps(context: Context): List<InstalledAppItem> {
    val pm = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(launcher, 0)
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .map { info ->
            val icon = runCatching { drawableToImageBitmap(info.loadIcon(pm)) }.getOrNull()
            InstalledAppItem(info.loadLabel(pm).toString(), info.packageName, icon)
        }
        .sortedBy { it.label.lowercase() }
}

private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int = 96): ImageBitmap? {
    return runCatching {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap.asImageBitmap()
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bitmap.asImageBitmap()
    }.getOrNull()
}
