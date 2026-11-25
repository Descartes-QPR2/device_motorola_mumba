/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.kprofiles

import android.content.Context
import android.os.IPowerManager
import android.os.ServiceManager
import java.io.File
import org.lineageos.settings.gpumanager.GpuManagerUtils
import org.lineageos.settings.kernelmanager.KernelManagerUtils

object KProfilesUtils {
    const val PREFS_NAME = "kprofiles_prefs"
    const val KEY_MODE = "kp_mode"
    const val KEY_AUTO = "auto_kp"

    const val MODE_DISABLED = 0
    const val MODE_BATTERY = 1
    const val MODE_BALANCED = 2
    const val MODE_PERFORMANCE = 3

    private const val MODE_NODE = "/sys/kernel/kprofiles/kp_mode"
    private const val AUTO_NODE = "/sys/module/kprofiles/parameters/auto_kp"
    private const val MODE_FIXED_PERFORMANCE = 3

    fun isKernelBackend(): Boolean = File(MODE_NODE).exists()

    fun isSupported(): Boolean = true

    fun isAutoSupported(): Boolean = File(AUTO_NODE).exists()

    fun getMode(context: Context? = null): Int {
        if (isKernelBackend()) {
            return runCatching { File(MODE_NODE).readText().trim().toInt() }
                .getOrDefault(MODE_DISABLED)
        }
        return context?.let { prefs(it).getInt(KEY_MODE, MODE_DISABLED) } ?: MODE_DISABLED
    }

    fun setMode(context: Context, mode: Int) {
        val clamped = mode.coerceIn(MODE_DISABLED, MODE_PERFORMANCE)
        prefs(context).edit().putInt(KEY_MODE, clamped).apply()
        if (isKernelBackend()) {
            runCatching { File(MODE_NODE).writeText(clamped.toString()) }
        } else {
            applySoftwareProfile(clamped)
        }
    }

    fun isAutoEnabled(): Boolean {
        val raw = runCatching { File(AUTO_NODE).readText().trim() }.getOrNull() ?: return false
        return raw == "Y" || raw == "1" || raw.equals("true", ignoreCase = true)
    }

    fun setAutoEnabled(context: Context, enabled: Boolean) {
        runCatching { File(AUTO_NODE).writeText(if (enabled) "Y" else "N") }
        prefs(context).edit().putBoolean(KEY_AUTO, enabled).apply()
    }

    fun applyOnBoot(context: Context) {
        val p = prefs(context)
        if (isAutoSupported() && p.contains(KEY_AUTO)) {
            runCatching { File(AUTO_NODE).writeText(if (p.getBoolean(KEY_AUTO, false)) "Y" else "N") }
        }
        if (p.contains(KEY_MODE)) {
            val saved = p.getInt(KEY_MODE, MODE_DISABLED)
            if (isKernelBackend()) {
                runCatching { File(MODE_NODE).writeText(saved.toString()) }
            } else {
                applySoftwareProfile(saved)
            }
        }
    }

    private fun applySoftwareProfile(mode: Int) {
        val gpu = GpuManagerUtils()
        when (mode) {
            MODE_BATTERY -> {
                setFixedPerformance(false)
                capBigCluster(1497600L)
                capGpu(500000000L, gpu)
            }
            MODE_BALANCED -> {
                setFixedPerformance(false)
                capBigCluster(1900800L)
                resetGpuMax(gpu)
            }
            MODE_PERFORMANCE -> {
                resetCpuMax()
                resetGpuMax(gpu)
                setFixedPerformance(true)
            }
            else -> {
                setFixedPerformance(false)
                resetCpuMax()
                resetGpuMax(gpu)
            }
        }
    }

    private fun capBigCluster(targetKhz: Long) {
        val big = KernelManagerUtils.getClusters().lastOrNull() ?: return
        val avail = KernelManagerUtils.getAvailableFrequencies(big.policy).orEmpty()
        val chosen = avail.mapNotNull { it.toLongOrNull()?.let { n -> n to it } }
            .filter { it.first <= targetKhz }
            .maxByOrNull { it.first }?.second
            ?: return
        KernelManagerUtils.setMaxFrequency(big.policy, chosen)
    }

    private fun resetCpuMax() {
        for (c in KernelManagerUtils.getClusters()) {
            val max = KernelManagerUtils.getAvailableFrequencies(c.policy)
                ?.mapNotNull { f -> f.toLongOrNull()?.let { it to f } }
                ?.maxByOrNull { it.first }
                ?.second ?: continue
            KernelManagerUtils.setMaxFrequency(c.policy, max)
        }
    }

    private fun capGpu(targetHz: Long, gpu: GpuManagerUtils) {
        val avail = gpu.getAvailableFrequencies()?.toList().orEmpty()
        val chosen = avail.mapNotNull { it.toLongOrNull()?.let { n -> n to it } }
            .filter { it.first <= targetHz }
            .maxByOrNull { it.first }?.second
            ?: return
        gpu.setMaxFrequency(chosen)
    }

    private fun resetGpuMax(gpu: GpuManagerUtils) {
        val max = gpu.getAvailableFrequencies()
            ?.mapNotNull { f -> f.toLongOrNull()?.let { it to f } }
            ?.maxByOrNull { it.first }
            ?.second ?: return
        gpu.setMaxFrequency(max)
    }

    private fun setFixedPerformance(enabled: Boolean) {
        runCatching {
            IPowerManager.Stub.asInterface(ServiceManager.getService(Context.POWER_SERVICE))
                .setPowerMode(MODE_FIXED_PERFORMANCE, enabled)
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
