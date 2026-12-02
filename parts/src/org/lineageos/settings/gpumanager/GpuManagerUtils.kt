/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.gpumanager

import java.io.File

/**
 * Qualcomm Adreno KGSL GPU frequency / governor / bus_split backend.
 * Uses kgsl max_pwrlevel (frequency cap, index 0 = fastest) and min_pwrlevel
 * (frequency floor, index N-1 = slowest) when available so Power HAL does not
 * overwrite devfreq min/max_freq, falling back to devfreq otherwise.
 */
class GpuManagerUtils {

    companion object {
        const val PREFS_NAME = "gpu_manager_settings"
        const val PREF_MIN_FREQ = "min_freq"
        const val PREF_MAX_FREQ = "max_freq"
        const val PREF_GOVERNOR = "governor"
        const val PREF_BUS_SPLIT = "bus_split"
        const val PREF_APPLY_ON_BOOT = "apply_on_boot"

        private const val GPU_BASE_PATH = "/sys/class/kgsl/kgsl-3d0"
        private const val GPU_MODEL = "$GPU_BASE_PATH/gpu_model"
        private const val GPU_AVAILABLE_FREQUENCIES = "$GPU_BASE_PATH/gpu_available_frequencies"
        private const val GPU_NUM_PWRLEVELS = "$GPU_BASE_PATH/num_pwrlevels"
        private const val GPU_MAX_PWRLEVEL = "$GPU_BASE_PATH/max_pwrlevel"
        private const val GPU_MIN_PWRLEVEL = "$GPU_BASE_PATH/min_pwrlevel"
        private const val GPU_CURRENT_FREQ = "$GPU_BASE_PATH/gpuclk"
        private const val GPU_MIN_FREQ = "$GPU_BASE_PATH/devfreq/min_freq"
        private const val GPU_MAX_FREQ = "$GPU_BASE_PATH/devfreq/max_freq"
        private const val GPU_GOVERNOR = "$GPU_BASE_PATH/devfreq/governor"
        private const val GPU_AVAILABLE_GOVERNORS = "$GPU_BASE_PATH/devfreq/available_governors"
        private const val GPU_BUSY_PERCENTAGE = "$GPU_BASE_PATH/gpu_busy_percentage"
        private const val GPU_TEMPERATURE = "$GPU_BASE_PATH/temp"
        private const val GPU_THERMAL_PWRLEVEL = "$GPU_BASE_PATH/thermal_pwrlevel"
        private const val GPU_BUS_SPLIT = "$GPU_BASE_PATH/bus_split"

        fun formatFreqHz(hzStr: String): String {
            val hz = hzStr.toLongOrNull() ?: return hzStr
            return "${hz / 1_000_000L} MHz"
        }
    }

    /** Frequencies in kgsl pwrlevel order: index 0 = fastest, index N-1 = slowest. */
    private fun getPwrLevelFreqs(): List<String> {
        val raw = runCatching {
            File(GPU_AVAILABLE_FREQUENCIES).readText().trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() && (it.toLongOrNull() ?: 0L) > 0L }
                .sortedByDescending { it.toLongOrNull() ?: 0L }
        }.getOrDefault(emptyList())
        val num = runCatching { File(GPU_NUM_PWRLEVELS).readText().trim().toInt() }
            .getOrDefault(raw.size)
        return if (num in 1 until raw.size) raw.subList(0, num) else raw
    }

    private fun hasPwrLevels(): Boolean =
        File(GPU_MAX_PWRLEVEL).exists() && File(GPU_MIN_PWRLEVEL).exists() && getPwrLevelFreqs().isNotEmpty()

    private fun freqToPwrLevel(freqStr: String, levels: List<String>): Int {
        val exact = levels.indexOf(freqStr)
        if (exact >= 0) return exact
        val target = freqStr.toLongOrNull() ?: return 0
        var bestIdx = 0
        var bestDiff = Long.MAX_VALUE
        levels.forEachIndexed { idx, s ->
            val v = s.toLongOrNull() ?: return@forEachIndexed
            val diff = kotlin.math.abs(v - target)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = idx
            }
        }
        return bestIdx
    }

    fun getGpuModel(): String =
        runCatching { File(GPU_MODEL).readText().trim() }.getOrDefault("Unknown GPU")

    /** Ascending Hz strings for UI pickers. */
    fun getAvailableFrequencies(): Array<String>? =
        getPwrLevelFreqs().reversed().takeIf { it.isNotEmpty() }?.toTypedArray()

    fun getAvailableGovernors(): List<String> =
        runCatching {
            File(GPU_AVAILABLE_GOVERNORS).readText().trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())

    fun getCurrentGovernor(): String =
        runCatching { File(GPU_GOVERNOR).readText().trim() }.getOrDefault("")

    fun getCurrentFrequency(): String =
        runCatching { File(GPU_CURRENT_FREQ).readText().trim() }.getOrDefault("0")

    fun getCurrentMinFrequency(): String {
        if (hasPwrLevels()) {
            val levels = getPwrLevelFreqs()
            val idx = runCatching { File(GPU_MIN_PWRLEVEL).readText().trim().toInt() }
                .getOrDefault(levels.lastIndex)
                .coerceIn(0, levels.lastIndex)
            return levels[idx]
        }
        return runCatching { File(GPU_MIN_FREQ).readText().trim() }.getOrDefault("0")
    }

    fun getCurrentMaxFrequency(): String {
        if (hasPwrLevels()) {
            val levels = getPwrLevelFreqs()
            val idx = runCatching { File(GPU_MAX_PWRLEVEL).readText().trim().toInt() }
                .getOrDefault(0)
                .coerceIn(0, levels.lastIndex)
            return levels[idx]
        }
        return runCatching { File(GPU_MAX_FREQ).readText().trim() }.getOrDefault("0")
    }

    fun getGpuBusyPercentage(): String =
        runCatching { File(GPU_BUSY_PERCENTAGE).readText().trim() }.getOrDefault("0")

    fun getGpuTemperature(): String =
        runCatching {
            val tempMilliCelsius = File(GPU_TEMPERATURE).readText().trim().toInt()
            String.format("%.1f", tempMilliCelsius / 1000.0)
        }.getOrDefault("0")

    fun getThermalPowerLevel(): String =
        runCatching { File(GPU_THERMAL_PWRLEVEL).readText().trim() }.getOrDefault("0")

    fun getBusSplit(): Boolean =
        runCatching { File(GPU_BUS_SPLIT).readText().trim() == "1" }.getOrDefault(true)

    fun setMinFrequency(minFreq: String): Boolean {
        if (hasPwrLevels()) {
            val levels = getPwrLevelFreqs()
            val level = freqToPwrLevel(minFreq, levels)
            // kgsl requires min_pwrlevel >= max_pwrlevel (lower index = faster)
            val curMax = runCatching { File(GPU_MAX_PWRLEVEL).readText().trim().toInt() }.getOrDefault(0)
            if (level < curMax) {
                runCatching { File(GPU_MAX_PWRLEVEL).writeText(level.toString()) }
            }
            val ok = runCatching { File(GPU_MIN_PWRLEVEL).writeText(level.toString()); true }.getOrDefault(false)
            if (ok) return true
        }
        return runCatching { File(GPU_MIN_FREQ).writeText(minFreq); true }.getOrDefault(false)
    }

    fun setMaxFrequency(maxFreq: String): Boolean {
        if (hasPwrLevels()) {
            val levels = getPwrLevelFreqs()
            val level = freqToPwrLevel(maxFreq, levels)
            // kgsl requires max_pwrlevel <= min_pwrlevel (higher index = slower)
            val curMin = runCatching { File(GPU_MIN_PWRLEVEL).readText().trim().toInt() }
                .getOrDefault(levels.lastIndex)
            if (level > curMin) {
                runCatching { File(GPU_MIN_PWRLEVEL).writeText(level.toString()) }
            }
            val ok = runCatching { File(GPU_MAX_PWRLEVEL).writeText(level.toString()); true }.getOrDefault(false)
            if (ok) return true
        }
        return runCatching { File(GPU_MAX_FREQ).writeText(maxFreq); true }.getOrDefault(false)
    }

    fun setGovernor(governor: String): Boolean =
        runCatching { File(GPU_GOVERNOR).writeText(governor); true }.getOrDefault(false)

    fun setBusSplit(enabled: Boolean): Boolean =
        runCatching { File(GPU_BUS_SPLIT).writeText(if (enabled) "1" else "0"); true }.getOrDefault(false)

    fun resetToDefaults() {
        val levels = getPwrLevelFreqs()
        if (hasPwrLevels() && levels.isNotEmpty()) {
            runCatching { File(GPU_MAX_PWRLEVEL).writeText("0") }
            runCatching { File(GPU_MIN_PWRLEVEL).writeText(levels.lastIndex.toString()) }
        }
        val freqs = getAvailableFrequencies()
        freqs?.lastOrNull()?.let { runCatching { File(GPU_MAX_FREQ).writeText(it) } }
        freqs?.firstOrNull()?.let { runCatching { File(GPU_MIN_FREQ).writeText(it) } }
        if (getAvailableGovernors().contains("msm-adreno-tz")) {
            setGovernor("msm-adreno-tz")
        }
        setBusSplit(true)
    }
}
