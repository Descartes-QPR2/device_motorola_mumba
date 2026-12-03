/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.thermal

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity
import com.android.settingslib.widget.MainSwitchPreference
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import java.util.concurrent.Executors
import org.lineageos.settings.R
import org.lineageos.settings.profiles.AppProfileMonitorService
import org.lineageos.settings.profiles.AppProfilePrefs
import org.lineageos.settings.profiles.ThermalProfile
import org.lineageos.settings.profiles.loadLaunchableApps

class ThermalProfilesActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    ThermalProfilesFragment()
                )
                .commit()
        }
    }
}

class ThermalProfilesFragment : SettingsBasePreferenceFragment(),
    Preference.OnPreferenceChangeListener {

    private lateinit var prefs: AppProfilePrefs
    private var mainSwitch: MainSwitchPreference? = null
    private var appsCategory: PreferenceCategory? = null
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.thermal_profiles_settings, rootKey)
        prefs = AppProfilePrefs(requireContext())

        mainSwitch = findPreference("thermal_enable")
        appsCategory = findPreference("thermal_apps")

        mainSwitch?.isChecked = prefs.thermalEnabled
        mainSwitch?.onPreferenceChangeListener = this
        appsCategory?.isEnabled = prefs.thermalEnabled

        loadApps()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any): Boolean {
        if (preference != mainSwitch) return false
        val isChecked = newValue as Boolean
        prefs.thermalEnabled = isChecked
        appsCategory?.isEnabled = isChecked
        AppProfileMonitorService.syncServiceState(requireContext())
        return true
    }

    private fun labelFor(profile: ThermalProfile): String = when (profile) {
        ThermalProfile.DEFAULT -> getString(R.string.thermal_default)
        ThermalProfile.BATTERY -> getString(R.string.kprofiles_mode_battery)
        ThermalProfile.BROWSER -> getString(R.string.thermal_browser)
        ThermalProfile.CAMERA -> getString(R.string.thermal_camera)
        ThermalProfile.VIDEO -> getString(R.string.thermal_video)
        ThermalProfile.GAMING -> getString(R.string.thermal_gaming)
        ThermalProfile.BENCHMARK -> getString(R.string.thermal_benchmark)
    }

    private fun loadApps() {
        val ctx = requireContext().applicationContext
        val profiles = ThermalProfile.entries
        val entries = profiles.map { labelFor(it) }.toTypedArray<CharSequence>()
        val entryValues = profiles.map { it.key }.toTypedArray<CharSequence>()

        executor.execute {
            val apps = loadLaunchableApps(ctx)
            mainHandler.post {
                val cat = appsCategory ?: return@post
                if (!isAdded) return@post
                cat.removeAll()
                for (app in apps) {
                    val cur = prefs.getAppThermalProfile(app.pkg)
                    val lp = ListPreference(requireContext()).apply {
                        key = "thermal_${app.pkg}"
                        title = app.label
                        icon = app.icon
                        this.entries = entries
                        this.entryValues = entryValues
                        value = cur.key
                        summary = labelFor(cur)
                        dialogTitle = app.label
                        isPersistent = false
                        setOnPreferenceChangeListener { pref, newVal ->
                            val chosen = ThermalProfile.fromKey(newVal as String)
                            prefs.setAppThermalProfile(app.pkg, chosen)
                            pref.summary = labelFor(chosen)
                            AppProfileMonitorService.syncServiceState(requireContext())
                            true
                        }
                    }
                    cat.addPreference(lp)
                }
            }
        }
    }
}
