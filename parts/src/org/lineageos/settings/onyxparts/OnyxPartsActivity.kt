/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.onyxparts

import android.content.Intent
import android.os.Bundle
import androidx.preference.Preference
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import org.lineageos.settings.R

class OnyxPartsActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    OnyxPartsFragment()
                )
                .commit()
        }
    }
}

class OnyxPartsFragment : SettingsBasePreferenceFragment() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.mumba_parts_main, rootKey)
        hideIfMissing("game_mode")
        hideIfMissing("display_features")
        hideIfMissing("dolby")
        hideIfMissing("moto_gestures")
    }

    private fun hideIfMissing(key: String) {
        val pref = findPreference<Preference>(key) ?: return
        val intent: Intent = pref.intent ?: return
        val resolved = requireContext().packageManager.resolveActivity(intent, 0)
        pref.isVisible = resolved != null
    }
}
