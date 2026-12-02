/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lostsignal.gamemode

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.CompoundButton
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.SwitchPreferenceCompat
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity
import com.android.settingslib.widget.MainSwitchPreference
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import java.util.concurrent.Executors

class GameModeActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    GameModeFragment()
                )
                .commit()
        }
    }
}

class GameModeFragment : SettingsBasePreferenceFragment(),
    CompoundButton.OnCheckedChangeListener,
    Preference.OnPreferenceChangeListener {

    private lateinit var prefs: GamePrefs
    private var mainSwitch: MainSwitchPreference? = null
    private var profileCategory: PreferenceCategory? = null
    private var perfSwitch: SwitchPreferenceCompat? = null
    private var refreshSwitch: SwitchPreferenceCompat? = null
    private var bypassSwitch: SwitchPreferenceCompat? = null
    private var bypassMinSlider: CustomSeekBarPreference? = null
    private var appsCategory: PreferenceCategory? = null

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.gamemode_settings, rootKey)
        prefs = GamePrefs(requireContext())

        mainSwitch = findPreference("gamemode_enable")
        profileCategory = findPreference("gamemode_profile_category")
        perfSwitch = findPreference("gamemode_perf")
        refreshSwitch = findPreference("gamemode_refresh")
        bypassSwitch = findPreference("gamemode_bypass")
        bypassMinSlider = findPreference("gamemode_bypass_min")
        appsCategory = findPreference("gamemode_apps_category")

        mainSwitch?.isChecked = prefs.enabled
        mainSwitch?.addOnSwitchChangeListener(this)

        perfSwitch?.isChecked = prefs.performance
        refreshSwitch?.isChecked = prefs.lockRefresh
        bypassSwitch?.isChecked = prefs.bypass
        bypassMinSlider?.refresh(prefs.bypassMinBattery)

        val bypassSupported = GameModeController.activeBypassNode() != null
        bypassSwitch?.isVisible = bypassSupported
        bypassMinSlider?.isVisible = bypassSupported && prefs.bypass

        listOfNotNull(perfSwitch, refreshSwitch, bypassSwitch, bypassMinSlider).forEach {
            it.onPreferenceChangeListener = this
        }

        updateEnabledState()
        loadApps()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onCheckedChanged(buttonView: CompoundButton, isChecked: Boolean) {
        prefs.enabled = isChecked
        updateEnabledState()
        val ctx = requireContext()
        val intent = Intent(ctx, GameModeService::class.java)
        if (isChecked) ctx.startService(intent) else ctx.stopService(intent)
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any): Boolean {
        return when (preference) {
            perfSwitch -> {
                prefs.performance = newValue as Boolean
                true
            }
            refreshSwitch -> {
                prefs.lockRefresh = newValue as Boolean
                true
            }
            bypassSwitch -> {
                val on = newValue as Boolean
                prefs.bypass = on
                bypassMinSlider?.isVisible = GameModeController.activeBypassNode() != null && on
                true
            }
            bypassMinSlider -> {
                prefs.bypassMinBattery = newValue as Int
                true
            }
            else -> false
        }
    }

    private fun updateEnabledState() {
        val enabled = prefs.enabled
        profileCategory?.isEnabled = enabled
        appsCategory?.isEnabled = enabled
    }

    private fun loadApps() {
        val ctx = requireContext().applicationContext
        val pm = ctx.packageManager
        executor.execute {
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != ctx.packageName }
                .map { info ->
                    val isGame = info.category == ApplicationInfo.CATEGORY_GAME ||
                        (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                    Triple(info, info.loadLabel(pm).toString(), isGame)
                }
                .sortedWith(
                    compareByDescending<Triple<ApplicationInfo, String, Boolean>> { prefs.isGame(it.first.packageName) }
                        .thenByDescending { it.third }
                        .thenBy { it.second.lowercase() }
                )

            mainHandler.post {
                val cat = appsCategory ?: return@post
                if (!isAdded) return@post
                cat.removeAll()
                for ((info, label, isGame) in apps) {
                    val pkg = info.packageName
                    val sw = SwitchPreferenceCompat(requireContext()).apply {
                        key = "game_$pkg"
                        title = label
                        if (isGame) summary = getString(R.string.gamemode_badge_game)
                        icon = runCatching { info.loadIcon(pm) }.getOrNull()
                        isChecked = prefs.isGame(pkg)
                        isPersistent = false
                        setOnPreferenceChangeListener { _, newVal ->
                            prefs.setGame(pkg, newVal as Boolean)
                            true
                        }
                    }
                    cat.addPreference(sw)
                }
            }
        }
    }
}
