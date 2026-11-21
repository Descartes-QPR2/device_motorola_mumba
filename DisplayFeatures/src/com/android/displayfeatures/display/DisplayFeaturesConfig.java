/*
 * Copyright (C) 2023-2025 cyberknight777
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.displayfeatures.display;

import android.content.Context;
import android.content.res.Resources;

import com.android.displayfeatures.utils.FileUtils;

public class DisplayFeaturesConfig {

    private static DisplayFeaturesConfig instance = null;

    public static DisplayFeaturesConfig getInstance(Context context) {
        if (instance == null) {
            instance = new DisplayFeaturesConfig(context.getApplicationContext());
        }
        return instance;
    }

    public static final String DISPLAYFEATURES_DC_DIMMING_KEY = "dc_dimming";
    public static final String DISPLAYFEATURES_HBM_KEY = "hbm";
    public static final String DISPLAYFEATURES_FPS_KEY = "fps";
    public static final String DISPLAYFEATURES_FPS_PERIODICITY_KEY = "fps_periodicity";
    public static final String DISPLAYFEATURES_FPS_POSITION_KEY = "fps_position";
    public static final String DISPLAYFEATURES_CABC_KEY = "cabc";
    public static final String DISPLAYFEATURES_PANEL_INFO_KEY = "panel_info";

    private final String config_DisplayFeaturesDcDimPath;
    private final String config_DisplayFeaturesHbmPath;
    private final String config_DisplayFeaturesFpsPath;
    private final String config_DisplayFeaturesFpsPeriodicityPath;
    private final String config_DisplayFeaturesCabcPath;
    private final String config_DisplayFeaturesPanelNamePath;
    private final String config_DisplayFeaturesPanelIdPath;
    private final String config_DisplayFeaturesPanelVerPath;

    public static final String ACTION_HBM_SERVICE_CHANGED = "com.android.displayfeatures.display.HBM_SERVICE_CHANGED";
    public static final String EXTRA_HBM_STATE = "hbmenabled";

    public static final String ACTION_DC_DIM_SERVICE_CHANGED = "com.android.displayfeatures.display.DC_DIM_SERVICE_CHANGED";
    public static final String EXTRA_DC_DIM_STATE = "dcdimenabled";

    public static final String ACTION_FPS_SERVICE_CHANGED = "com.android.displayfeatures.display.FPS_SERVICE_CHANGED";
    public static final String ACTION_FPS_SETTINGS_CHANGED = "com.android.displayfeatures.display.FPS_SETTINGS_CHANGED";
    public static final String EXTRA_FPS_STATE = "fpsenabled";
    public static final String PREF_KEY_FPS_STATE = "fps_running";

    public static final String ACTION_CABC_SERVICE_CHANGED = "com.android.displayfeatures.display.CABC_SERVICE_CHANGED";
    public static final String EXTRA_CABC_STATE = "cabcenabled";

    private DisplayFeaturesConfig(Context context) {
        Resources res = context.getResources();

        config_DisplayFeaturesDcDimPath = res.getString(com.android.displayfeatures.R.string.config_DisplayFeaturesDcDimPath);
        config_DisplayFeaturesHbmPath = res.getString(com.android.displayfeatures.R.string.config_DisplayFeaturesHbmPath);
        config_DisplayFeaturesFpsPath = res.getString(com.android.displayfeatures.R.string.config_DisplayFeaturesFpsPath);
        config_DisplayFeaturesFpsPeriodicityPath = res.getString(com.android.displayfeatures.R.string.config_DisplayFeaturesFpsPeriodicityPath);
        config_DisplayFeaturesCabcPath = res.getString(com.android.displayfeatures.R.string.config_DisplayFeaturesCabcPath);
        config_DisplayFeaturesPanelNamePath = res.getString(com.android.displayfeatures.R.string.config_DisplayFeaturesPanelNamePath);
        config_DisplayFeaturesPanelIdPath = res.getString(com.android.displayfeatures.R.string.config_DisplayFeaturesPanelIdPath);
        config_DisplayFeaturesPanelVerPath = res.getString(com.android.displayfeatures.R.string.config_DisplayFeaturesPanelVerPath);
    }

    public String getDcDimPath() {
        return config_DisplayFeaturesDcDimPath;
    }

    public String getHbmPath() {
        return config_DisplayFeaturesHbmPath;
    }

    public String getFpsPath() {
        return config_DisplayFeaturesFpsPath;
    }

    public String getFpsPeriodicityPath() {
        return config_DisplayFeaturesFpsPeriodicityPath;
    }

    public String getCabcPath() {
        return config_DisplayFeaturesCabcPath;
    }

    public String getPanelNamePath() {
        return config_DisplayFeaturesPanelNamePath;
    }

    public String getPanelIdPath() {
        return config_DisplayFeaturesPanelIdPath;
    }

    public String getPanelVerPath() {
        return config_DisplayFeaturesPanelVerPath;
    }

    public boolean isCurrentlyEnabled(String node) {
        return FileUtils.getNodeValueAsBoolean(node, false);
    }

    public String isCabcCurrentlyEnabled(String node) {
        return FileUtils.getNodeValue(node, "0");
    }

    public String getFormattedPanelInfo() {
        String name = FileUtils.getNodeValue(getPanelNamePath(), null);
        String id = FileUtils.getNodeValue(getPanelIdPath(), null);
        String ver = FileUtils.getNodeValue(getPanelVerPath(), null);

        if (name == null && id == null) {
            return null;
        }

        StringBuilder sb = new StringBuilder();
        if (name != null && !name.isEmpty()) {
            sb.append("Panel: ").append(name.trim());
        }
        if (id != null && !id.isEmpty()) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("Panel ID: ").append(id.trim());
        }
        if (ver != null && !ver.isEmpty()) {
            sb.append(" | Rev: ").append(ver.trim());
        }
        return sb.toString();
    }
}
