/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.speaker

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.CompoundButton
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity
import com.android.settingslib.widget.MainSwitchPreference
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import org.lineageos.settings.R

class ClearSpeakerActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    ClearSpeakerFragment()
                )
                .commit()
        }
    }
}

class ClearSpeakerFragment : SettingsBasePreferenceFragment(),
    CompoundButton.OnCheckedChangeListener {

    private var mainSwitch: MainSwitchPreference? = null
    private var mediaPlayer: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var remainingSec = 0

    private val tickRunnable = object : Runnable {
        override fun run() {
            remainingSec--
            if (remainingSec <= 0) {
                stopPlayback()
            } else {
                mainSwitch?.title = getString(R.string.clear_speaker_running, remainingSec)
                handler.postDelayed(this, 1000L)
            }
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.clear_speaker_settings, rootKey)
        mainSwitch = findPreference("clear_speaker_switch")
        mainSwitch?.addOnSwitchChangeListener(this)
    }

    override fun onPause() {
        stopPlayback()
        super.onPause()
    }

    override fun onCheckedChanged(buttonView: CompoundButton, isChecked: Boolean) {
        if (isChecked) startPlayback() else stopPlayback()
    }

    private fun startPlayback() {
        stopPlayback()
        val ctx = context ?: return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            0
        )
        val afd = resources.openRawResourceFd(R.raw.clear_speaker_sound) ?: return
        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            isLooping = true
            prepare()
            start()
        }
        mediaPlayer = mp
        remainingSec = 30
        mainSwitch?.isChecked = true
        mainSwitch?.title = getString(R.string.clear_speaker_running, remainingSec)
        handler.postDelayed(tickRunnable, 1000L)
    }

    private fun stopPlayback() {
        handler.removeCallbacks(tickRunnable)
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        mainSwitch?.isChecked = false
        mainSwitch?.setTitle(R.string.clear_speaker_enable)
    }
}
