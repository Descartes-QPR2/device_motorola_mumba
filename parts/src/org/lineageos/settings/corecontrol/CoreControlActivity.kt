/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.corecontrol

import android.os.Bundle
import android.widget.Toast
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.SwitchPreferenceCompat
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import org.lineageos.settings.R
import org.lineageos.settings.kernelmanager.KernelManagerUtils
import org.lineageos.settings.utils.FileUtils

class CoreControlActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    CoreControlFragment()
                )
                .commit()
        }
    }
}

class CoreControlFragment : SettingsBasePreferenceFragment(),
    Preference.OnPreferenceChangeListener {

    private val switches = mutableListOf<SwitchPreferenceCompat>()
    private var littleCores: List<Int> = listOf(0, 1, 2, 3)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.core_control_settings, rootKey)
        val screen = preferenceScreen
        val clusters = KernelManagerUtils.getClusters()
        clusters.firstOrNull()?.let { if (it.cores.isNotEmpty()) littleCores = it.cores }

        for (cluster in clusters) {
            val cat = PreferenceCategory(requireContext()).apply {
                key = "core_cluster_${cluster.policy}"
                title = cluster.label
            }
            screen.addPreference(cat)

            for (cpu in cluster.cores) {
                val sw = SwitchPreferenceCompat(requireContext()).apply {
                    key = "$KEY_PREFIX$cpu"
                    title = getString(R.string.kernel_core_title, cpu)
                    setIcon(R.drawable.ic_cpu_core)
                    isPersistent = false
                    onPreferenceChangeListener = this@CoreControlFragment
                }
                cat.addPreference(sw)
                switches.add(sw)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateSwitches()
    }

    private fun updateSwitches() {
        for (sw in switches) {
            val cpu = cpuOf(sw)
            val toggleable = isToggleable(cpu)
            val online = isCoreOnline(cpu)
            sw.isChecked = online
            sw.isEnabled = toggleable
            sw.setSummary(
                when {
                    !toggleable -> R.string.kernel_core_always_on
                    online -> R.string.kernel_core_online
                    else -> R.string.kernel_core_offline
                }
            )
        }
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any): Boolean {
        val cpu = cpuOf(preference)
        val desired = newValue as Boolean
        if (!desired && cpu in littleCores) {
            val remaining = littleCores.count { it != cpu && isCoreOnline(it) }
            if (remaining < 1) {
                Toast.makeText(
                    requireContext(),
                    R.string.kernel_core_min_little_toast,
                    Toast.LENGTH_SHORT
                ).show()
                return false
            }
        }
        val ok = FileUtils.writeLine("/sys/devices/system/cpu/cpu$cpu/online", if (desired) "1" else "0")
        if (ok) {
            requireContext().getSharedPreferences(
                KernelManagerUtils.PREFS_NAME, android.content.Context.MODE_PRIVATE
            ).edit().putBoolean("core_${cpu}_online", desired).apply()
        }
        updateSwitches()
        return false
    }

    private fun isToggleable(cpu: Int): Boolean =
        cpu != 0 && FileUtils.fileExists("/sys/devices/system/cpu/cpu$cpu/online")

    private fun isCoreOnline(cpu: Int): Boolean {
        val path = "/sys/devices/system/cpu/cpu$cpu/online"
        if (!FileUtils.fileExists(path)) return true
        return runCatching { FileUtils.readOneLine(path)?.trim() == "1" }.getOrDefault(true)
    }

    private fun cpuOf(pref: Preference): Int =
        pref.key.removePrefix(KEY_PREFIX).toInt()

    companion object {
        private const val KEY_PREFIX = "core_"
    }
}
