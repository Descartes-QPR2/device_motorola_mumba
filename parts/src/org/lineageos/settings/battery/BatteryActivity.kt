/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.battery

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.settings.PartsComposeActivity
import org.lineageos.settings.R
import org.lineageos.settings.ui.theme.ExpressiveShapes
import org.lineageos.settings.ui.theme.ExpressiveTheme
import org.lineageos.settings.utils.FileUtils

/**
 * Motorola (mmi) battery controls: charge limit through the battery
 * charge_control_{start,end}_threshold nodes, bypass charging, charge
 * current limit, plus health telemetry.
 */
class BatteryActivity : PartsComposeActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ExpressiveTheme {
                BackHandler { finish() }
                BatteryScreen(onBackPressed = { finish() })
            }
        }
    }
}

private const val BATTERY = "/sys/class/power_supply/battery"
private const val END_THRESHOLD = "$BATTERY/charge_control_end_threshold"
private const val START_THRESHOLD = "$BATTERY/charge_control_start_threshold"

private const val BYPASS = "$BATTERY/device/force_charging_disable"
private const val CURRENT_LIMIT = "$BATTERY/charge_control_limit"
private const val CURRENT_LIMIT_MAX = "$BATTERY/charge_control_limit_max"

private const val MIN_LIMIT = 60
private const val MAX_LIMIT = 100
// Resume charging this many percent below the limit.
private const val HYSTERESIS = 5

private fun readNode(name: String): String? =
    runCatching { FileUtils.readOneLine("$BATTERY/$name")?.trim() }.getOrNull()

private fun readLimit(): Int =
    runCatching { FileUtils.readOneLine(END_THRESHOLD)?.trim()?.toInt() }.getOrNull() ?: 0

private fun readBypass(): Boolean =
    runCatching { FileUtils.readOneLine(BYPASS)?.trim() == "1" }.getOrDefault(false)

private fun applyBypass(enabled: Boolean) {
    FileUtils.writeLine(BYPASS, if (enabled) "1" else "0")
}

private fun readCurrentLimit(): Int =
    runCatching { FileUtils.readOneLine(CURRENT_LIMIT)?.trim()?.toInt() }.getOrNull() ?: 0

private fun readCurrentLimitMax(): Int =
    runCatching { FileUtils.readOneLine(CURRENT_LIMIT_MAX)?.trim()?.toInt() }.getOrNull() ?: 0

private fun applyCurrentLimit(level: Int) {
    FileUtils.writeLine(CURRENT_LIMIT, level.toString())
}

private fun applyLimit(limit: Int) {
    if (limit in MIN_LIMIT until MAX_LIMIT) {
        FileUtils.writeLine(START_THRESHOLD, (limit - HYSTERESIS).toString())
        FileUtils.writeLine(END_THRESHOLD, limit.toString())
    } else {
        // 0 = no limit
        FileUtils.writeLine(START_THRESHOLD, "0")
        FileUtils.writeLine(END_THRESHOLD, "0")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryScreen(onBackPressed: () -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val initial = readLimit()
    var enabled by remember { mutableStateOf(initial in MIN_LIMIT until MAX_LIMIT) }
    var limit by remember {
        mutableFloatStateOf(if (initial in MIN_LIMIT until MAX_LIMIT) initial.toFloat() else 80f)
    }
    var bypass by remember { mutableStateOf(readBypass()) }
    val currentMax = remember { readCurrentLimitMax() }
    var currentLevel by remember { mutableFloatStateOf(readCurrentLimit().toFloat()) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.battery_title)) },
                navigationIcon = {
                    IconButton(onClick = onBackPressed) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.onyx_navigate_back)
                        )
                    }
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveShapes.ShapeExtraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                stringResource(R.string.battery_limit_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Switch(checked = enabled, onCheckedChange = {
                                enabled = it
                                applyLimit(if (it) limit.toInt() else 0)
                            })
                        }
                        Text(
                            stringResource(R.string.battery_limit_summary),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (enabled) {
                            Text("${limit.toInt()}%", style = MaterialTheme.typography.titleLarge)
                            Slider(
                                value = limit,
                                onValueChange = { limit = it },
                                onValueChangeFinished = { applyLimit(limit.toInt()) },
                                valueRange = MIN_LIMIT.toFloat()..(MAX_LIMIT - 1).toFloat()
                            )
                        }
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveShapes.ShapeExtraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                stringResource(R.string.battery_bypass_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Switch(checked = bypass, onCheckedChange = {
                                bypass = it
                                applyBypass(it)
                            })
                        }
                        Text(
                            stringResource(R.string.battery_bypass_summary),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            if (currentMax > 0) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveShapes.ShapeExtraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.battery_current_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                stringResource(R.string.battery_current_summary),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                if (currentLevel.toInt() == 0) stringResource(R.string.battery_current_full)
                                else "${currentLevel.toInt()} / $currentMax",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Slider(
                                value = currentLevel,
                                onValueChange = { currentLevel = it },
                                onValueChangeFinished = { applyCurrentLimit(currentLevel.toInt()) },
                                valueRange = 0f..currentMax.toFloat(),
                                steps = (currentMax - 1).coerceAtLeast(0)
                            )
                        }
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveShapes.ShapeExtraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoRow(stringResource(R.string.battery_health), readNode("state_of_health")?.let { "$it%" })
                        InfoRow(stringResource(R.string.battery_cycles), readNode("cycle_count"))
                        InfoRow(stringResource(R.string.battery_charge_type), readNode("charge_type"))
                        InfoRow(stringResource(R.string.battery_charge_rate), readNode("charge_rate"))
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(value ?: "-", style = MaterialTheme.typography.bodyLarge)
    }
}
