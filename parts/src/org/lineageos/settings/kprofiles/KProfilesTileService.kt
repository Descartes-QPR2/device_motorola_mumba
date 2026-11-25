/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.kprofiles

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import org.lineageos.settings.R

class KProfilesTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (!KProfilesUtils.isSupported()) return
        val next = (KProfilesUtils.getMode(this) + 1) % 4
        KProfilesUtils.setMode(this, next)
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        if (!KProfilesUtils.isSupported()) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.subtitle = getString(R.string.kernel_value_unavailable)
            tile.updateTile()
            return
        }
        val mode = KProfilesUtils.getMode(this)
        tile.state = if (mode == KProfilesUtils.MODE_DISABLED) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.subtitle = when (mode) {
            KProfilesUtils.MODE_BATTERY -> getString(R.string.kprofiles_mode_battery)
            KProfilesUtils.MODE_BALANCED -> getString(R.string.kprofiles_mode_balanced)
            KProfilesUtils.MODE_PERFORMANCE -> getString(R.string.kprofiles_mode_performance)
            else -> getString(R.string.kprofiles_mode_disabled)
        }
        tile.updateTile()
    }
}
