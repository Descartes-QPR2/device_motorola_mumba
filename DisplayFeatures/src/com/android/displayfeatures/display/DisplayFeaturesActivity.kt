/*
 * Copyright (C) 2020 YAAP
 * Copyright (C) 2023-2025 cyberknight777
 * Copyright (C) 2026 The LineageOS Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.displayfeatures.display

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.UserHandle
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
import com.android.displayfeatures.R
import com.android.displayfeatures.utils.FileUtils
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity
import com.android.settingslib.widget.SegmentedButtonPreference
import com.android.settingslib.widget.SettingsBasePreferenceFragment

class DisplayFeaturesActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    DisplayFeaturesFragment()
                )
                .commit()
        }
    }
}

class DisplayFeaturesFragment : SettingsBasePreferenceFragment(),
    Preference.OnPreferenceChangeListener {

    private lateinit var config: DisplayFeaturesConfig

    private var cabcSegmented: SegmentedButtonPreference? = null
    private var dcDimSwitch: SwitchPreferenceCompat? = null
    private var hbmSwitch: SwitchPreferenceCompat? = null
    private var fpsSwitch: SwitchPreferenceCompat? = null
    private var fpsPeriodSegmented: SegmentedButtonPreference? = null
    private var fpsPositionPref: ListPreference? = null
    private var panelInfoPref: Preference? = null

    private var cabcValues: Array<String> = emptyArray()
    private var fpsPeriodValues: Array<String> = emptyArray()

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refreshState()
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.displayfeatures_settings, rootKey)
        config = DisplayFeaturesConfig.getInstance(requireContext())

        cabcSegmented = findPreference("cabc_segmented")
        dcDimSwitch = findPreference("dc_dimming")
        hbmSwitch = findPreference("hbm")
        fpsSwitch = findPreference("fps")
        fpsPeriodSegmented = findPreference("fps_periodicity_segmented")
        fpsPositionPref = findPreference("fps_position")
        panelInfoPref = findPreference("panel_info")

        val hasCabc = FileUtils.fileExists(config.cabcPath)
        val hasDcDim = FileUtils.fileExists(config.dcDimPath)
        val hasHbm = FileUtils.fileExists(config.hbmPath)
        val hasFps = FileUtils.fileExists(config.fpsPath)
        val hasFpsPeriod = FileUtils.fileExists(config.fpsPeriodicityPath)

        // Backlight & Panel category
        if (!hasCabc && !hasDcDim && !hasHbm) {
            removeCategory("category_backlight")
        } else {
            if (hasCabc) {
                val modes = resources.getStringArray(R.array.cabc_modes)
                cabcValues = resources.getStringArray(R.array.cabc_values)
                cabcSegmented?.let { seg ->
                    val count = minOf(modes.size, cabcValues.size, 4)
                    for (i in 0 until 4) {
                        if (i < count) {
                            val label = modes[i].substringBefore(" (")
                            seg.setUpButton(i, label, R.drawable.ic_cabc)
                        }
                        seg.setButtonVisibility(i, i < count)
                    }
                    seg.setOnButtonClickListener { group, checkedId, isChecked ->
                        if (!isChecked) return@setOnButtonClickListener
                        val idx = group.indexOfChild(group.findViewById(checkedId))
                        if (idx in cabcValues.indices) {
                            applyCabc(cabcValues[idx])
                        }
                    }
                }
            } else {
                cabcSegmented?.isVisible = false
            }

            if (hasDcDim) {
                dcDimSwitch?.onPreferenceChangeListener = this
            } else {
                dcDimSwitch?.isVisible = false
            }

            if (hasHbm) {
                hbmSwitch?.onPreferenceChangeListener = this
            } else {
                hbmSwitch?.isVisible = false
            }
        }

        // FPS Overlay category
        if (!hasFps) {
            removeCategory("category_overlay")
        } else {
            fpsSwitch?.onPreferenceChangeListener = this
            fpsPositionPref?.onPreferenceChangeListener = this

            if (hasFpsPeriod) {
                val entries = resources.getStringArray(R.array.fps_periodicity_entries)
                fpsPeriodValues = resources.getStringArray(R.array.fps_periodicity_values)
                fpsPeriodSegmented?.let { seg ->
                    val count = minOf(entries.size, fpsPeriodValues.size, 4)
                    for (i in 0 until 4) {
                        if (i < count) {
                            val label = entries[i].substringBefore(" (")
                            seg.setUpButton(i, label, R.drawable.ic_fps)
                        }
                        seg.setButtonVisibility(i, i < count)
                    }
                    seg.setOnButtonClickListener { group, checkedId, isChecked ->
                        if (!isChecked) return@setOnButtonClickListener
                        val idx = group.indexOfChild(group.findViewById(checkedId))
                        if (idx in fpsPeriodValues.indices) {
                            applyFpsPeriodicity(fpsPeriodValues[idx])
                        }
                    }
                }
            } else {
                fpsPeriodSegmented?.isVisible = false
            }
        }

        // Panel Hardware Info
        val panelInfo = config.formattedPanelInfo
        if (panelInfo.isNullOrEmpty()) {
            removeCategory("category_hardware")
        } else {
            panelInfoPref?.summary = panelInfo
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter().apply {
            addAction(DisplayFeaturesConfig.ACTION_HBM_SERVICE_CHANGED)
            addAction(DisplayFeaturesConfig.ACTION_DC_DIM_SERVICE_CHANGED)
            addAction(DisplayFeaturesConfig.ACTION_FPS_SERVICE_CHANGED)
            addAction(DisplayFeaturesConfig.ACTION_CABC_SERVICE_CHANGED)
        }
        requireContext().registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        refreshState()
    }

    override fun onPause() {
        runCatching { requireContext().unregisterReceiver(stateReceiver) }
        super.onPause()
    }

    private fun refreshState() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())

        if (cabcSegmented?.isVisible == true && cabcValues.isNotEmpty()) {
            val cur = config.isCabcCurrentlyEnabled(config.cabcPath)
            val idx = cabcValues.indexOf(cur).coerceAtLeast(0)
            cabcSegmented?.setCheckedIndex(idx)
        }
        if (dcDimSwitch?.isVisible == true) {
            dcDimSwitch?.isChecked = config.isCurrentlyEnabled(config.dcDimPath)
        }
        if (hbmSwitch?.isVisible == true) {
            hbmSwitch?.isChecked = config.isCurrentlyEnabled(config.hbmPath)
        }
        if (fpsSwitch?.isVisible == true) {
            fpsSwitch?.isChecked = prefs.getBoolean(DisplayFeaturesConfig.PREF_KEY_FPS_STATE, false)
        }
        if (fpsPeriodSegmented?.isVisible == true && fpsPeriodValues.isNotEmpty()) {
            val cur = FileUtils.getNodeValue(config.fpsPeriodicityPath, "500")
            val idx = fpsPeriodValues.indexOf(cur).coerceAtLeast(0)
            fpsPeriodSegmented?.setCheckedIndex(idx)
        }
        fpsPositionPref?.let { posPref ->
            val pos = prefs.getString(
                DisplayFeaturesConfig.DISPLAYFEATURES_FPS_POSITION_KEY,
                "top_right"
            ) ?: "top_right"
            posPref.value = pos
        }
    }

    private fun applyCabc(value: String) {
        val ctx = requireContext()
        FileUtils.writeLine(config.cabcPath, value)
        PreferenceManager.getDefaultSharedPreferences(ctx)
            .edit()
            .putString(DisplayFeaturesConfig.DISPLAYFEATURES_CABC_KEY, value)
            .apply()
        val intent = Intent(DisplayFeaturesConfig.ACTION_CABC_SERVICE_CHANGED).apply {
            putExtra(DisplayFeaturesConfig.EXTRA_CABC_STATE, value != "0")
            flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
        }
        ctx.sendBroadcastAsUser(intent, UserHandle.CURRENT)
    }

    private fun applyFpsPeriodicity(value: String) {
        val ctx = requireContext()
        FileUtils.writeLine(config.fpsPeriodicityPath, value)
        PreferenceManager.getDefaultSharedPreferences(ctx)
            .edit()
            .putString(DisplayFeaturesConfig.DISPLAYFEATURES_FPS_PERIODICITY_KEY, value)
            .apply()
        val intent = Intent(DisplayFeaturesConfig.ACTION_FPS_SETTINGS_CHANGED).apply {
            flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
        }
        ctx.sendBroadcastAsUser(intent, UserHandle.CURRENT)
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any): Boolean {
        val ctx = requireContext()
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        return when (preference) {
            dcDimSwitch -> {
                val enabled = newValue as Boolean
                FileUtils.writeLine(config.dcDimPath, if (enabled) "1" else "0")
                prefs.edit().putBoolean(DisplayFeaturesConfig.DISPLAYFEATURES_DC_DIMMING_KEY, enabled).apply()
                val intent = Intent(DisplayFeaturesConfig.ACTION_DC_DIM_SERVICE_CHANGED).apply {
                    putExtra(DisplayFeaturesConfig.EXTRA_DC_DIM_STATE, enabled)
                    flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
                }
                ctx.sendBroadcastAsUser(intent, UserHandle.CURRENT)
                true
            }
            hbmSwitch -> {
                val enabled = newValue as Boolean
                FileUtils.writeLine(config.hbmPath, if (enabled) "1" else "0")
                val serviceIntent = Intent(ctx, DisplayFeaturesHbmService::class.java)
                if (enabled) ctx.startService(serviceIntent) else ctx.stopService(serviceIntent)
                val intent = Intent(DisplayFeaturesConfig.ACTION_HBM_SERVICE_CHANGED).apply {
                    putExtra(DisplayFeaturesConfig.EXTRA_HBM_STATE, enabled)
                    flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
                }
                ctx.sendBroadcastAsUser(intent, UserHandle.CURRENT)
                true
            }
            fpsSwitch -> {
                val enabled = newValue as Boolean
                val serviceIntent = Intent(ctx, DisplayFeaturesFpsService::class.java)
                if (enabled) ctx.startService(serviceIntent) else ctx.stopService(serviceIntent)
                true
            }
            fpsPositionPref -> {
                val pos = newValue as String
                prefs.edit().putString(DisplayFeaturesConfig.DISPLAYFEATURES_FPS_POSITION_KEY, pos).apply()
                val intent = Intent(DisplayFeaturesConfig.ACTION_FPS_SETTINGS_CHANGED).apply {
                    flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
                }
                ctx.sendBroadcastAsUser(intent, UserHandle.CURRENT)
                true
            }
            else -> false
        }
    }

    private fun removeCategory(key: String) {
        findPreference<PreferenceCategory>(key)?.let { preferenceScreen.removePreference(it) }
    }
}
