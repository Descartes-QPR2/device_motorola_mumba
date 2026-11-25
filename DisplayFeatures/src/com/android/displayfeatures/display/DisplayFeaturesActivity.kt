/*
 * Copyright (C) 2020 YAAP
 * Copyright (C) 2023-2025 cyberknight777
 * Copyright (C) 2026 The LineageOS Project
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

package com.android.displayfeatures.display

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.PreferenceManager
import com.android.displayfeatures.R
import com.android.displayfeatures.utils.FileUtils

class DisplayFeaturesActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DisplayFeaturesTheme {
                BackHandler { finish() }
                DisplayFeaturesScreen(onBackPressed = { finish() })
            }
        }
    }
}

@Composable
private fun DisplayFeaturesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DisplayFeaturesScreen(onBackPressed: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = context as? LifecycleOwner
    val config = remember { DisplayFeaturesConfig.getInstance(context) }
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val hasDcDim = remember { FileUtils.fileExists(config.dcDimPath) }
    val hasHbm = remember { FileUtils.fileExists(config.hbmPath) }
    val hasCabc = remember { FileUtils.fileExists(config.cabcPath) }
    val hasFps = remember { FileUtils.fileExists(config.fpsPath) }
    val hasFpsPeriodicity = remember { FileUtils.fileExists(config.fpsPeriodicityPath) }

    val panelName = remember { FileUtils.getNodeValue(config.panelNamePath, null)?.trim()?.takeIf { it.isNotEmpty() } }
    val panelId = remember { FileUtils.getNodeValue(config.panelIdPath, null)?.trim()?.takeIf { it.isNotEmpty() } }
    val panelVer = remember { FileUtils.getNodeValue(config.panelVerPath, null)?.trim()?.takeIf { it.isNotEmpty() } }
    val hasPanelInfo = panelName != null || panelId != null || panelVer != null

    var dcDimEnabled by remember {
        mutableStateOf(if (hasDcDim) config.isCurrentlyEnabled(config.dcDimPath) else false)
    }
    var hbmEnabled by remember {
        mutableStateOf(if (hasHbm) config.isCurrentlyEnabled(config.hbmPath) else false)
    }
    var cabcValue by remember {
        mutableStateOf(if (hasCabc) config.isCabcCurrentlyEnabled(config.cabcPath) else "0")
    }
    var fpsEnabled by remember {
        mutableStateOf(if (hasFps) prefs.getBoolean(DisplayFeaturesConfig.PREF_KEY_FPS_STATE, false) else false)
    }
    var fpsPeriodicity by remember {
        mutableStateOf(
            if (hasFpsPeriodicity) FileUtils.getNodeValue(config.fpsPeriodicityPath, "500") else "500"
        )
    }
    var fpsPosition by remember {
        mutableStateOf(prefs.getString(DisplayFeaturesConfig.DISPLAYFEATURES_FPS_POSITION_KEY, "top_right") ?: "top_right")
    }

    val cabcModes = stringArrayResource(R.array.cabc_modes)
    val cabcValues = stringArrayResource(R.array.cabc_values)
    val fpsPeriodEntries = stringArrayResource(R.array.fps_periodicity_entries)
    val fpsPeriodValues = stringArrayResource(R.array.fps_periodicity_values)
    val fpsPosEntries = stringArrayResource(R.array.fps_position_entries)
    val fpsPosValues = stringArrayResource(R.array.fps_position_values)

    fun refreshState() {
        if (hasDcDim) dcDimEnabled = config.isCurrentlyEnabled(config.dcDimPath)
        if (hasHbm) hbmEnabled = config.isCurrentlyEnabled(config.hbmPath)
        if (hasCabc) cabcValue = config.isCabcCurrentlyEnabled(config.cabcPath)
        if (hasFps) fpsEnabled = prefs.getBoolean(DisplayFeaturesConfig.PREF_KEY_FPS_STATE, false)
        if (hasFpsPeriodicity) fpsPeriodicity = FileUtils.getNodeValue(config.fpsPeriodicityPath, "500")
        fpsPosition = prefs.getString(DisplayFeaturesConfig.DISPLAYFEATURES_FPS_POSITION_KEY, "top_right") ?: "top_right"
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshState()
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    DisplayFeaturesConfig.ACTION_HBM_SERVICE_CHANGED -> {
                        hbmEnabled = intent.getBooleanExtra(DisplayFeaturesConfig.EXTRA_HBM_STATE, false)
                    }
                    DisplayFeaturesConfig.ACTION_DC_DIM_SERVICE_CHANGED -> {
                        dcDimEnabled = intent.getBooleanExtra(DisplayFeaturesConfig.EXTRA_DC_DIM_STATE, false)
                    }
                    DisplayFeaturesConfig.ACTION_FPS_SERVICE_CHANGED -> {
                        fpsEnabled = intent.getBooleanExtra(DisplayFeaturesConfig.EXTRA_FPS_STATE, false)
                    }
                    DisplayFeaturesConfig.ACTION_CABC_SERVICE_CHANGED -> {
                        if (hasCabc) cabcValue = config.isCabcCurrentlyEnabled(config.cabcPath)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(DisplayFeaturesConfig.ACTION_HBM_SERVICE_CHANGED)
            addAction(DisplayFeaturesConfig.ACTION_DC_DIM_SERVICE_CHANGED)
            addAction(DisplayFeaturesConfig.ACTION_FPS_SERVICE_CHANGED)
            addAction(DisplayFeaturesConfig.ACTION_CABC_SERVICE_CHANGED)
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)

        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val activeCabcLabel = cabcValues.indexOf(cabcValue).let { idx ->
        if (idx in cabcModes.indices) cabcModes[idx] else stringResource(R.string.status_off)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.display_features_title),
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackPressed) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.display_features_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Expressive Hero Summary Card
            item {
                DisplayHeroCard(
                    panelName = panelName,
                    cabcLabel = if (hasCabc) activeCabcLabel else null,
                    cabcActive = hasCabc && cabcValue != "0",
                    fpsActive = hasFps && fpsEnabled
                )
            }

            // Backlight & Panel Controls
            if (hasCabc || hasDcDim || hasHbm) {
                item {
                    SectionHeader(stringResource(R.string.display_features_section_backlight))
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (hasCabc) {
                                CabcSelectorSection(
                                    modes = cabcModes,
                                    values = cabcValues,
                                    selectedValue = cabcValue,
                                    onSelect = { newValue ->
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        cabcValue = newValue
                                        FileUtils.writeLine(config.cabcPath, newValue)
                                        prefs.edit().putString(DisplayFeaturesConfig.DISPLAYFEATURES_CABC_KEY, newValue).apply()
                                        val intent = Intent(DisplayFeaturesConfig.ACTION_CABC_SERVICE_CHANGED).apply {
                                            putExtra(DisplayFeaturesConfig.EXTRA_CABC_STATE, newValue != "0")
                                            flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
                                        }
                                        context.sendBroadcastAsUser(intent, UserHandle.CURRENT)
                                    }
                                )
                            }

                            if (hasDcDim) {
                                if (hasCabc) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                FeatureToggleRow(
                                    icon = Icons.Outlined.Tune,
                                    title = stringResource(R.string.dc_dimming_title),
                                    summary = stringResource(R.string.dc_dimming_summary),
                                    checked = dcDimEnabled,
                                    onCheckedChange = { enabled ->
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        dcDimEnabled = enabled
                                        FileUtils.writeLine(config.dcDimPath, if (enabled) "1" else "0")
                                        prefs.edit().putBoolean(DisplayFeaturesConfig.DISPLAYFEATURES_DC_DIMMING_KEY, enabled).apply()
                                        val intent = Intent(DisplayFeaturesConfig.ACTION_DC_DIM_SERVICE_CHANGED).apply {
                                            putExtra(DisplayFeaturesConfig.EXTRA_DC_DIM_STATE, enabled)
                                            flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
                                        }
                                        context.sendBroadcastAsUser(intent, UserHandle.CURRENT)
                                    }
                                )
                            }

                            if (hasHbm) {
                                if (hasCabc || hasDcDim) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                FeatureToggleRow(
                                    icon = Icons.Outlined.BrightnessHigh,
                                    title = stringResource(R.string.hbm_title),
                                    summary = stringResource(R.string.hbm_summary),
                                    checked = hbmEnabled,
                                    onCheckedChange = { enabled ->
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        hbmEnabled = enabled
                                        FileUtils.writeLine(config.hbmPath, if (enabled) "1" else "0")
                                        val hbmIntent = Intent(context, DisplayFeaturesHbmService::class.java)
                                        if (enabled) context.startService(hbmIntent) else context.stopService(hbmIntent)
                                        val intent = Intent(DisplayFeaturesConfig.ACTION_HBM_SERVICE_CHANGED).apply {
                                            putExtra(DisplayFeaturesConfig.EXTRA_HBM_STATE, enabled)
                                            flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
                                        }
                                        context.sendBroadcastAsUser(intent, UserHandle.CURRENT)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // FPS Overlay Section
            if (hasFps) {
                item {
                    SectionHeader(stringResource(R.string.display_features_section_overlay))
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            FeatureToggleRow(
                                icon = Icons.Outlined.Speed,
                                title = stringResource(R.string.fps_title),
                                summary = stringResource(R.string.fps_summary),
                                checked = fpsEnabled,
                                onCheckedChange = { enabled ->
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    fpsEnabled = enabled
                                    val fpsIntent = Intent(context, DisplayFeaturesFpsService::class.java)
                                    if (enabled) context.startService(fpsIntent) else context.stopService(fpsIntent)
                                }
                            )

                            AnimatedVisibility(
                                visible = hasFpsPeriodicity || hasFps,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    if (hasFpsPeriodicity) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text(
                                                text = stringResource(R.string.fps_periodicity_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                fpsPeriodValues.forEachIndexed { idx, value ->
                                                    val label = fpsPeriodEntries.getOrNull(idx) ?: "${value}ms"
                                                    val shortLabel = label.substringBefore(" (")
                                                    val subLabel = label.substringAfter("(", "").substringBefore(")")
                                                    SelectablePill(
                                                        title = shortLabel,
                                                        subtitle = subLabel.takeIf { it.isNotEmpty() },
                                                        selected = fpsPeriodicity == value,
                                                        modifier = Modifier.weight(1f),
                                                        onClick = {
                                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                            fpsPeriodicity = value
                                                            FileUtils.writeLine(config.fpsPeriodicityPath, value)
                                                            prefs.edit().putString(
                                                                DisplayFeaturesConfig.DISPLAYFEATURES_FPS_PERIODICITY_KEY,
                                                                value
                                                            ).apply()
                                                            val intent = Intent(DisplayFeaturesConfig.ACTION_FPS_SETTINGS_CHANGED).apply {
                                                                flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
                                                            }
                                                            context.sendBroadcastAsUser(intent, UserHandle.CURRENT)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = stringResource(R.string.fps_position_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        FpsPositionGrid(
                                            entries = fpsPosEntries,
                                            values = fpsPosValues,
                                            selectedValue = fpsPosition,
                                            onSelect = { pos ->
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                fpsPosition = pos
                                                prefs.edit().putString(
                                                    DisplayFeaturesConfig.DISPLAYFEATURES_FPS_POSITION_KEY,
                                                    pos
                                                ).apply()
                                                val intent = Intent(DisplayFeaturesConfig.ACTION_FPS_SETTINGS_CHANGED).apply {
                                                    flags = Intent.FLAG_RECEIVER_REGISTERED_ONLY
                                                }
                                                context.sendBroadcastAsUser(intent, UserHandle.CURRENT)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Panel Hardware Info Card
            if (hasPanelInfo) {
                item {
                    SectionHeader(stringResource(R.string.display_features_section_hardware))
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IconBadge(Icons.Outlined.Memory, active = false)
                                Text(
                                    text = stringResource(R.string.panel_info_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            panelName?.let {
                                InfoMetricRow(stringResource(R.string.panel_info_name), it)
                            }
                            panelId?.let {
                                InfoMetricRow(stringResource(R.string.panel_info_id), it)
                            }
                            panelVer?.let {
                                InfoMetricRow(stringResource(R.string.panel_info_rev), it)
                            }
                        }
                    }
                }
            }

            // Info Footer Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.display_features_info),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun DisplayHeroCard(
    panelName: String?,
    cabcLabel: String?,
    cabcActive: Boolean,
    fpsActive: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.display_features_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = panelName ?: stringResource(R.string.display_features_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(18.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DisplaySettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                cabcLabel?.let {
                    StatusChip(
                        label = "CABC: $it",
                        active = cabcActive
                    )
                }
                StatusChip(
                    label = if (fpsActive) {
                        "${stringResource(R.string.fps_title)}: ${stringResource(R.string.status_active)}"
                    } else {
                        "${stringResource(R.string.fps_title)}: ${stringResource(R.string.status_off)}"
                    },
                    active = fpsActive
                )
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, active: Boolean) {
    val bg by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1400f),
        label = "chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1400f),
        label = "chip_fg"
    )
    Surface(
        color = bg,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(
                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CabcSelectorSection(
    modes: Array<String>,
    values: Array<String>,
    selectedValue: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconBadge(Icons.Outlined.BrightnessAuto, active = selectedValue != "0")
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.cabc_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.cabc_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 2x2 grid of expressive pills
        val rows = values.indices.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowIndices ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowIndices.forEach { idx ->
                        val value = values[idx]
                        val full = modes.getOrNull(idx) ?: value
                        val title = full.substringBefore(" (")
                        val sub = full.substringAfter("(", "").substringBefore(")")
                        SelectablePill(
                            title = title,
                            subtitle = sub.takeIf { it.isNotEmpty() },
                            selected = selectedValue == value,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelect(value) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FpsPositionGrid(
    entries: Array<String>,
    values: Array<String>,
    selectedValue: String,
    onSelect: (String) -> Unit
) {
    // Visual order: top_left, top_right, bottom_left, bottom_right
    val orderedKeys = listOf("top_left", "top_right", "bottom_left", "bottom_right")
    val labelByKey = values.indices.associate { idx ->
        values[idx] to (entries.getOrNull(idx)?.substringBefore(" (") ?: values[idx])
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        orderedKeys.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { key ->
                    val label = labelByKey[key] ?: key
                    val selected = selectedValue == key
                    val bg by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1400f),
                        label = "pos_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1400f),
                        label = "pos_fg"
                    )
                    val cornerAlign = when (key) {
                        "top_left" -> Alignment.TopStart
                        "top_right" -> Alignment.TopEnd
                        "bottom_left" -> Alignment.BottomStart
                        else -> Alignment.BottomEnd
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelect(key) },
                        shape = RoundedCornerShape(16.dp),
                        color = bg,
                        border = if (selected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .padding(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .align(cornerAlign)
                                        .background(
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            shape = CircleShape
                                        )
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectablePill(
    title: String,
    subtitle: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1400f),
        label = "pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1400f),
        label = "pill_fg"
    )

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FeatureToggleRow(
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconBadge(icon = icon, active = checked)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun IconBadge(icon: ImageVector, active: Boolean) {
    val bg by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1400f),
        label = "icon_badge_bg"
    )
    val tint by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 1400f),
        label = "icon_badge_tint"
    )
    Box(
        modifier = Modifier
            .size(42.dp)
            .background(color = bg, shape = RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        modifier = Modifier.padding(horizontal = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun InfoMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
