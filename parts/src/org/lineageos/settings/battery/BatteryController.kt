/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.battery

import android.content.Context
import java.io.File
import org.lineageos.settings.utils.FileUtils

/**
 * Motorola battery charge control, current limit, and bypass charging backend.
 * Uses Motorola's qpnp_adaptive_charge (upper_limit / lower_limit) as primary
 * charge limit backend with power_supply charge_control_* fallback, and
 * supports force_charging_disable, force_usb_suspend, and qpnp_adaptive_charge
 * charging_enabled for bypass charging.
 */
object BatteryController {
    const val PREFS_NAME = "battery_prefs"
    const val KEY_LIMIT_ENABLED = "charge_limit_enabled"
    const val KEY_LIMIT_LEVEL = "charge_limit_level"
    const val KEY_BYPASS = "bypass_charging"
    const val KEY_CURRENT_LIMIT = "charge_current_limit"
    const val KEY_APPLY_ON_BOOT = "battery_apply_on_boot"

    const val MIN_LIMIT = 60
    const val MAX_LIMIT = 99
    const val DEFAULT_LIMIT = 80
    private const val HYSTERESIS = 5

    private const val BATTERY = "/sys/class/power_supply/battery"
    private const val END_THRESHOLD = "$BATTERY/charge_control_end_threshold"
    private const val START_THRESHOLD = "$BATTERY/charge_control_start_threshold"
    private const val CURRENT_LIMIT = "$BATTERY/charge_control_limit"
    private const val CURRENT_LIMIT_MAX = "$BATTERY/charge_control_limit_max"

    private const val QPNP_UPPER_LIMIT = "/sys/module/qpnp_adaptive_charge/parameters/upper_limit"
    private const val QPNP_LOWER_LIMIT = "/sys/module/qpnp_adaptive_charge/parameters/lower_limit"
    private const val QPNP_CHARGING_ENABLED = "/sys/module/qpnp_adaptive_charge/parameters/charging_enabled"

    private val BYPASS_NODES = listOf(
        "$BATTERY/device/force_charging_disable",
        "/sys/devices/platform/soc/soc:qcom,pmic_glink/soc:qcom,pmic_glink:mmi,qti-glink-charger/force_charging_disable",
        "/sys/devices/platform/soc/soc:qcom,pmic_glink/soc:qcom,pmic_glink:mmi,qti-glink-charger/force_usb_suspend",
    )

    private fun hasQpnpLimit(): Boolean =
        File(QPNP_UPPER_LIMIT).exists() && File(QPNP_LOWER_LIMIT).exists()

    private fun activeBypassNode(): String? =
        BYPASS_NODES.firstOrNull { File(it).exists() }

    fun isChargeLimitSupported(): Boolean =
        hasQpnpLimit() || File(END_THRESHOLD).exists()

    fun isBypassSupported(): Boolean =
        activeBypassNode() != null || File(QPNP_CHARGING_ENABLED).exists()

    fun readNode(name: String): String? =
        runCatching { FileUtils.readOneLine("$BATTERY/$name")?.trim() }.getOrNull()

    fun readLimit(): Int {
        if (hasQpnpLimit()) {
            val v = runCatching { FileUtils.readOneLine(QPNP_UPPER_LIMIT)?.trim()?.toInt() }.getOrNull()
            if (v != null) return if (v in MIN_LIMIT..MAX_LIMIT) v else 0
        }
        return runCatching { FileUtils.readOneLine(END_THRESHOLD)?.trim()?.toInt() }.getOrNull() ?: 0
    }

    fun applyLimit(context: Context, enabled: Boolean, limit: Int) {
        val clamped = limit.coerceIn(MIN_LIMIT, MAX_LIMIT)
        prefs(context).edit()
            .putBoolean(KEY_LIMIT_ENABLED, enabled)
            .putInt(KEY_LIMIT_LEVEL, clamped)
            .apply()
        if (hasQpnpLimit()) {
            if (enabled) {
                FileUtils.writeLine(QPNP_UPPER_LIMIT, clamped.toString())
                FileUtils.writeLine(QPNP_LOWER_LIMIT, (clamped - HYSTERESIS).toString())
            } else {
                FileUtils.writeLine(QPNP_UPPER_LIMIT, "-1")
                FileUtils.writeLine(QPNP_LOWER_LIMIT, "-1")
            }
        }
        if (File(END_THRESHOLD).exists()) {
            if (enabled) {
                FileUtils.writeLine(START_THRESHOLD, (clamped - HYSTERESIS).toString())
                FileUtils.writeLine(END_THRESHOLD, clamped.toString())
            } else {
                FileUtils.writeLine(START_THRESHOLD, "0")
                FileUtils.writeLine(END_THRESHOLD, "0")
            }
        }
    }

    fun readBypass(): Boolean {
        val node = activeBypassNode()
        if (node != null) {
            return runCatching { FileUtils.readOneLine(node)?.trim() == "1" }.getOrDefault(false)
        }
        if (File(QPNP_CHARGING_ENABLED).exists()) {
            return runCatching { FileUtils.readOneLine(QPNP_CHARGING_ENABLED)?.trim() == "0" }
                .getOrDefault(false)
        }
        return false
    }

    fun applyBypass(context: Context, enabled: Boolean): Boolean {
        prefs(context).edit().putBoolean(KEY_BYPASS, enabled).apply()
        val node = activeBypassNode()
        if (node != null) {
            return FileUtils.writeLine(node, if (enabled) "1" else "0")
        }
        if (File(QPNP_CHARGING_ENABLED).exists()) {
            return FileUtils.writeLine(QPNP_CHARGING_ENABLED, if (enabled) "0" else "1")
        }
        return false
    }

    fun readCurrentLimit(): Int =
        runCatching { FileUtils.readOneLine(CURRENT_LIMIT)?.trim()?.toInt() }.getOrNull() ?: 0

    fun readCurrentLimitMax(): Int =
        runCatching { FileUtils.readOneLine(CURRENT_LIMIT_MAX)?.trim()?.toInt() }.getOrNull() ?: 0

    fun applyCurrentLimit(context: Context, level: Int): Boolean {
        val max = readCurrentLimitMax()
        val clamped = if (max > 0) level.coerceIn(0, max) else 0
        prefs(context).edit().putInt(KEY_CURRENT_LIMIT, clamped).apply()
        return FileUtils.writeLine(CURRENT_LIMIT, clamped.toString())
    }

    fun isApplyOnBoot(context: Context): Boolean =
        prefs(context).getBoolean(KEY_APPLY_ON_BOOT, true)

    fun setApplyOnBoot(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_APPLY_ON_BOOT, enabled).apply()
    }

    fun applyOnBoot(context: Context) {
        val p = prefs(context)
        if (!p.getBoolean(KEY_APPLY_ON_BOOT, true)) return
        if (p.contains(KEY_LIMIT_ENABLED)) {
            applyLimit(
                context,
                p.getBoolean(KEY_LIMIT_ENABLED, false),
                p.getInt(KEY_LIMIT_LEVEL, DEFAULT_LIMIT)
            )
        }
        if (p.contains(KEY_BYPASS)) {
            applyBypass(context, p.getBoolean(KEY_BYPASS, false))
        }
        if (p.contains(KEY_CURRENT_LIMIT) && readCurrentLimitMax() > 0) {
            applyCurrentLimit(context, p.getInt(KEY_CURRENT_LIMIT, 0))
        }
    }

    fun prefs(context: Context) =
        context.applicationContext.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
