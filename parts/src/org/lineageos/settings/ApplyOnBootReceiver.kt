/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemProperties
import org.lineageos.settings.battery.BatteryController
import org.lineageos.settings.gpumanager.GpuManagerUtils
import org.lineageos.settings.kernelmanager.KernelManagerUtils
import org.lineageos.settings.kprofiles.KProfilesUtils
import org.lineageos.settings.memory.MemoryTuning
import org.lineageos.settings.profiles.AppProfileMonitorService
import org.lineageos.settings.utils.FileUtils

class ApplyOnBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> {
                BatteryController.applyOnBoot(context)
                MemoryTuning.apply(context)
            }
            Intent.ACTION_BOOT_COMPLETED -> {
                val pending = goAsync()
                val appCtx = context.applicationContext
                Thread {
                    try {
                        waitForPostBoot()
                        applyKernelSettings(appCtx)
                        applyGpuSettings(appCtx)
                        BatteryController.applyOnBoot(appCtx)
                        MemoryTuning.apply(appCtx)
                        KProfilesUtils.applyOnBoot(appCtx)
                        AppProfileMonitorService.syncServiceState(appCtx)
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
        }
    }

    /** Wait up to 15s for QTI post-boot script so it does not clobber our CPU/GPU settings. */
    private fun waitForPostBoot() {
        val deadline = System.currentTimeMillis() + 15_000L
        while (System.currentTimeMillis() < deadline) {
            if (SystemProperties.get("vendor.post_boot.parsed", "0") == "1") return
            try {
                Thread.sleep(500L)
            } catch (_: InterruptedException) {
                return
            }
        }
    }

    private fun applyKernelSettings(context: Context) {
        val prefs = context.getSharedPreferences(
            KernelManagerUtils.PREFS_NAME, Context.MODE_PRIVATE
        )
        if (!prefs.getBoolean(KernelManagerUtils.PREF_APPLY_ON_BOOT, false)) return

        val clusters = KernelManagerUtils.getClusters()
        val globalGov = prefs.getString(KernelManagerUtils.PREF_GOVERNOR, null)
        for (cluster in clusters) {
            val gov = prefs.getString(KernelManagerUtils.govKey(cluster.policy), globalGov)
            if (!gov.isNullOrEmpty()) {
                KernelManagerUtils.setClusterGovernor(cluster.policy, gov)
            }
            prefs.getString(KernelManagerUtils.maxKey(cluster.policy), null)
                ?.let { KernelManagerUtils.setMaxFrequency(cluster.policy, it) }
            prefs.getString(KernelManagerUtils.minKey(cluster.policy), null)
                ?.let { KernelManagerUtils.setMinFrequency(cluster.policy, it) }
        }

        // Restore saved CPU core online/offline states (never offline cpu0 or last little core)
        val littleCores = clusters.firstOrNull()?.cores.orEmpty()
        for (cluster in clusters) {
            for (cpu in cluster.cores) {
                if (cpu == 0) continue
                val key = "core_${cpu}_online"
                if (!prefs.contains(key)) continue
                val desired = prefs.getBoolean(key, true)
                if (!desired && cpu in littleCores) {
                    val remaining = littleCores.count {
                        it != cpu && (it == 0 || FileUtils.readOneLine("/sys/devices/system/cpu/cpu$it/online")?.trim() == "1")
                    }
                    if (remaining < 1) continue
                }
                FileUtils.writeLine("/sys/devices/system/cpu/cpu$cpu/online", if (desired) "1" else "0")
            }
        }
    }

    private fun applyGpuSettings(context: Context) {
        val prefs = context.getSharedPreferences(
            GpuManagerUtils.PREFS_NAME, Context.MODE_PRIVATE
        )
        if (!prefs.getBoolean(GpuManagerUtils.PREF_APPLY_ON_BOOT, false)) return

        val utils = GpuManagerUtils()
        prefs.getString(GpuManagerUtils.PREF_MAX_FREQ, null)
            ?.let { utils.setMaxFrequency(it) }
        prefs.getString(GpuManagerUtils.PREF_MIN_FREQ, null)
            ?.let { utils.setMinFrequency(it) }
        prefs.getString(GpuManagerUtils.PREF_GOVERNOR, null)
            ?.let { utils.setGovernor(it) }
        utils.setBusSplit(prefs.getBoolean(GpuManagerUtils.PREF_BUS_SPLIT, true))
    }
}
