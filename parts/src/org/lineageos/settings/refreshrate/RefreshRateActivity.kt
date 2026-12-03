/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.refreshrate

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
import org.lineageos.settings.profiles.loadLaunchableApps

class RefreshRateActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    RefreshRateFragment()
                )
                .commit()
        }
    }
}

class RefreshRateFragment : SettingsBasePreferenceFragment(),
    Preference.OnPreferenceChangeListener {

    private lateinit var prefs: AppProfilePrefs
    private var mainSwitch: MainSwitchPreference? = null
    private var appsCategory: PreferenceCategory? = null
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.refresh_rate_settings, rootKey)
        prefs = AppProfilePrefs(requireContext())

        mainSwitch = findPreference("refresh_rate_enable")
        appsCategory = findPreference("refresh_rate_apps")

        mainSwitch?.isChecked = prefs.refreshRateEnabled
        mainSwitch?.onPreferenceChangeListener = this
        appsCategory?.isEnabled = prefs.refreshRateEnabled

        loadApps()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any): Boolean {
        if (preference != mainSwitch) return false
        val isChecked = newValue as Boolean
        prefs.refreshRateEnabled = isChecked
        appsCategory?.isEnabled = isChecked
        AppProfileMonitorService.syncServiceState(requireContext())
        return true
    }

    private fun loadApps() {
        val ctx = requireContext().applicationContext
        val entries = arrayOf<CharSequence>(
            getString(R.string.refresh_rate_auto),
            "60 Hz",
            "90 Hz",
            "120 Hz"
        )
        val entryValues = arrayOf<CharSequence>("0", "60", "90", "120")

        executor.execute {
            val apps = loadLaunchableApps(ctx)
            mainHandler.post {
                val cat = appsCategory ?: return@post
                if (!isAdded) return@post
                cat.removeAll()
                for (app in apps) {
                    val curHz = prefs.getAppRefreshRate(app.pkg)
                    val lp = ListPreference(requireContext()).apply {
                        key = "rr_${app.pkg}"
                        title = app.label
                        icon = app.icon
                        this.entries = entries
                        this.entryValues = entryValues
                        value = curHz.toString()
                        summary = if (curHz == 0) getString(R.string.refresh_rate_auto) else "$curHz Hz"
                        dialogTitle = app.label
                        isPersistent = false
                        setOnPreferenceChangeListener { pref, newVal ->
                            val hz = (newVal as String).toIntOrNull() ?: 0
                            prefs.setAppRefreshRate(app.pkg, hz)
                            pref.summary = if (hz == 0) getString(R.string.refresh_rate_auto) else "$hz Hz"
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
