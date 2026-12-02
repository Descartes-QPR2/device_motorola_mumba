/*
 * Copyright (C) 2015 The CyanogenMod Project
 *               2017-2019 The LineageOS Project
 *               2023-2025 cyberknight777
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.displayfeatures;

import static android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
import static android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
import static android.content.pm.PackageManager.DONT_KILL_APP;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.util.Log;
import androidx.preference.PreferenceManager;
import com.android.displayfeatures.display.DisplayFeaturesConfig;
import com.android.displayfeatures.utils.FileUtils;

public class BootCompletedReceiver extends BroadcastReceiver {
    private static final boolean DEBUG = false;
    private static final String TAG = "DisplayFeatures";
    private static final String PKG_NAME = "com.android.displayfeatures";
    private static final String PKG_NAME_SUFFIX = PKG_NAME + ".display";
    private static final String DC_DIM_TILE_CLASS_NAME = PKG_NAME_SUFFIX + ".DisplayFeaturesDcDimTileService";
    private static final String HBM_TILE_CLASS_NAME = PKG_NAME_SUFFIX + ".DisplayFeaturesHbmTileService";
    private static final String FPS_TILE_CLASS_NAME = PKG_NAME_SUFFIX + ".DisplayFeaturesFpsTileService";
    private static final String CABC_TILE_CLASS_NAME = PKG_NAME_SUFFIX + ".DisplayFeaturesCabcTileService";

    @Override
    public void onReceive(final Context context, Intent intent) {
        if (DEBUG)
            Log.d(TAG, "Received boot completed intent");

        DisplayFeaturesConfig mConfig = DisplayFeaturesConfig.getInstance(context);
        PackageManager pm = context.getPackageManager();
        SharedPreferences sharedPrefs = PreferenceManager.getDefaultSharedPreferences(context);

        ComponentName cn = new ComponentName(PKG_NAME, DC_DIM_TILE_CLASS_NAME);
        int state;
        if (FileUtils.fileExists(mConfig.getDcDimPath())) {
            boolean dcDimmingEnabled = sharedPrefs.getBoolean(DisplayFeaturesConfig.DISPLAYFEATURES_DC_DIMMING_KEY, false);
            FileUtils.writeLine(mConfig.getDcDimPath(), dcDimmingEnabled ? "1" : "0");
            state = COMPONENT_ENABLED_STATE_ENABLED;
        } else {
            state = COMPONENT_ENABLED_STATE_DISABLED;
        }
        pm.setComponentEnabledSetting(cn, state, DONT_KILL_APP);

        cn = new ComponentName(PKG_NAME, HBM_TILE_CLASS_NAME);
        state = FileUtils.fileExists(mConfig.getHbmPath())
                ? COMPONENT_ENABLED_STATE_ENABLED : COMPONENT_ENABLED_STATE_DISABLED;
        pm.setComponentEnabledSetting(cn, state, DONT_KILL_APP);

        cn = new ComponentName(PKG_NAME, FPS_TILE_CLASS_NAME);
        if (FileUtils.fileExists(mConfig.getFpsPath())) {
            sharedPrefs.edit().remove(DisplayFeaturesConfig.PREF_KEY_FPS_STATE).apply();
            if (FileUtils.fileExists(mConfig.getFpsPeriodicityPath())) {
                String savedPeriod = sharedPrefs.getString(
                        DisplayFeaturesConfig.DISPLAYFEATURES_FPS_PERIODICITY_KEY, null);
                if (savedPeriod != null && !savedPeriod.isEmpty()) {
                    FileUtils.writeLine(mConfig.getFpsPeriodicityPath(), savedPeriod);
                }
            }
            state = COMPONENT_ENABLED_STATE_ENABLED;
        } else {
            state = COMPONENT_ENABLED_STATE_DISABLED;
        }
        pm.setComponentEnabledSetting(cn, state, DONT_KILL_APP);

        cn = new ComponentName(PKG_NAME, CABC_TILE_CLASS_NAME);
        if (FileUtils.fileExists(mConfig.getCabcPath())) {
            String cabcEnabled = sharedPrefs.getString(DisplayFeaturesConfig.DISPLAYFEATURES_CABC_KEY, "0");
            FileUtils.writeLine(mConfig.getCabcPath(), cabcEnabled);
            state = COMPONENT_ENABLED_STATE_ENABLED;
        } else {
            state = COMPONENT_ENABLED_STATE_DISABLED;
        }
        pm.setComponentEnabledSetting(cn, state, DONT_KILL_APP);
    }
}
