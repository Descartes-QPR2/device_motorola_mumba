/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.kprofiles

import android.os.Bundle
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.SwitchPreferenceCompat
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity
import com.android.settingslib.widget.SegmentedButtonPreference
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import org.lineageos.settings.R

class KProfilesActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    KProfilesFragment()
                )
                .commit()
        }
    }
}

class KProfilesFragment : SettingsBasePreferenceFragment(),
    Preference.OnPreferenceChangeListener {

    private var modePref: SegmentedButtonPreference? = null
    private var modeSummaryPref: Preference? = null
    private var autoPref: SwitchPreferenceCompat? = null

    private val modeLabels = intArrayOf(
        R.string.kprofiles_mode_disabled,
        R.string.kprofiles_mode_battery,
        R.string.kprofiles_mode_balanced,
        R.string.kprofiles_mode_performance,
    )

    private val modeSummaries = intArrayOf(
        R.string.kprofiles_mode_disabled_summary,
        R.string.kprofiles_mode_battery_summary,
        R.string.kprofiles_mode_balanced_summary,
        R.string.kprofiles_mode_performance_summary,
    )

    private val modeIcons = intArrayOf(
        R.drawable.ic_tune,
        R.drawable.ic_night_charging,
        R.drawable.ic_speed,
        R.drawable.ic_fast_charging,
    )

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.kprofiles_settings, rootKey)

        modePref = findPreference("kprofiles_mode")
        modeSummaryPref = findPreference("kprofiles_mode_summary")
        autoPref = findPreference("kprofiles_auto")

        modePref?.let { seg ->
            for (i in modeLabels.indices) {
                seg.setUpButton(i, getString(modeLabels[i]), modeIcons[i])
                seg.setButtonVisibility(i, true)
            }
            seg.setOnButtonClickListener { group, checkedId, isChecked ->
                if (!isChecked) return@setOnButtonClickListener
                val idx = group.indexOfChild(group.findViewById(checkedId))
                if (idx in modeLabels.indices) {
                    KProfilesUtils.setMode(requireContext(), idx)
                    updateUi()
                }
            }
        }

        if (!KProfilesUtils.isAutoSupported()) {
            findPreference<PreferenceCategory>("kprofiles_auto_category")?.let {
                preferenceScreen.removePreference(it)
            }
            autoPref = null
        } else {
            autoPref?.onPreferenceChangeListener = this
        }
    }

    override fun onResume() {
        super.onResume()
        updateUi()
    }

    private fun updateUi() {
        val mode = KProfilesUtils.getMode(requireContext()).coerceIn(0, modeLabels.lastIndex)
        modePref?.setCheckedIndex(mode)
        modeSummaryPref?.title = getString(modeLabels[mode])
        modeSummaryPref?.summary = getString(modeSummaries[mode])
        autoPref?.isChecked = KProfilesUtils.isAutoEnabled()
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any): Boolean {
        if (preference == autoPref) {
            KProfilesUtils.setAutoEnabled(requireContext(), newValue as Boolean)
            return true
        }
        return false
    }
}
