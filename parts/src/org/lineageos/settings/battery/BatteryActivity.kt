/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.battery

import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.lineageos.settings.PartsComposeActivity
import org.lineageos.settings.R
import org.lineageos.settings.ui.components.ExpressiveHeroCard
import org.lineageos.settings.ui.components.ExpressiveIconContainer
import org.lineageos.settings.ui.components.ExpressiveSectionLabel
import org.lineageos.settings.ui.components.ExpressiveSegmentCard
import org.lineageos.settings.ui.components.ExpressiveTopBar
import org.lineageos.settings.ui.components.ExpressiveValuePill
import org.lineageos.settings.ui.theme.ExpressiveTheme
import org.lineageos.settings.utils.FileUtils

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
        FileUtils.writeLine(START_THRESHOLD, "0")
        FileUtils.writeLine(END_THRESHOLD, "0")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryScreen(onBackPressed: () -> Unit) {
    val view = LocalView.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val initial = readLimit()
    var enabled by remember { mutableStateOf(initial in MIN_LIMIT until MAX_LIMIT) }
    var limit by remember {
        mutableFloatStateOf(if (initial in MIN_LIMIT until MAX_LIMIT) initial.toFloat() else 80f)
    }
    var bypass by remember { mutableStateOf(readBypass()) }
    val currentMax = remember { readCurrentLimitMax() }
    var currentLevel by remember { mutableFloatStateOf(readCurrentLimit().toFloat()) }
    val healthPct = remember { readNode("state_of_health")?.let { "$it%" } }
    val cycles = remember { readNode("cycle_count") }
    val chargeType = remember { readNode("charge_type") }
    val chargeRate = remember { readNode("charge_rate") }

    val controlCount = if (currentMax > 0) 3 else 2

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            ExpressiveTopBar(
                title = stringResource(R.string.battery_title),
                backContentDescription = stringResource(R.string.onyx_navigate_back),
                onBackPressed = onBackPressed,
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ExpressiveHeroCard(
                    title = healthPct ?: stringResource(R.string.battery_title),
                    subtitle = stringResource(R.string.onyx_battery_summary),
                    icon = Icons.Outlined.BatteryChargingFull,
                    badge = cycles?.let { "${stringResource(R.string.battery_cycles)}: $it" }
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    ExpressiveSegmentCard(index = 0, count = controlCount) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ExpressiveIconContainer(Icons.Outlined.BatteryStd, active = enabled)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.battery_limit_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    stringResource(R.string.battery_limit_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = enabled, onCheckedChange = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                enabled = it
                                applyLimit(if (it) limit.toInt() else 0)
                            })
                        }
                        AnimatedVisibility(visible = enabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        stringResource(R.string.battery_limit_title),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    ExpressiveValuePill("${limit.toInt()}%")
                                }
                                Slider(
                                    value = limit,
                                    onValueChange = { limit = it },
                                    onValueChangeFinished = { applyLimit(limit.toInt()) },
                                    valueRange = MIN_LIMIT.toFloat()..(MAX_LIMIT - 1).toFloat()
                                )
                            }
                        }
                    }

                    ExpressiveSegmentCard(index = 1, count = controlCount) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ExpressiveIconContainer(Icons.Outlined.Bolt, active = bypass)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.battery_bypass_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    stringResource(R.string.battery_bypass_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = bypass, onCheckedChange = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                bypass = it
                                applyBypass(it)
                            })
                        }
                    }

                    if (currentMax > 0) {
                        ExpressiveSegmentCard(index = 2, count = controlCount) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ExpressiveIconContainer(
                                    Icons.Outlined.Speed,
                                    active = currentLevel.toInt() > 0
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.battery_current_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        stringResource(R.string.battery_current_summary),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ExpressiveValuePill(
                                    if (currentLevel.toInt() == 0) {
                                        stringResource(R.string.battery_current_full)
                                    } else {
                                        "${currentLevel.toInt()} / $currentMax"
                                    }
                                )
                            }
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
                ExpressiveSectionLabel(stringResource(R.string.battery_health).uppercase())
            }

            item {
                ExpressiveSegmentCard(index = 0, count = 1) {
                    InfoRow(stringResource(R.string.battery_health), healthPct)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(stringResource(R.string.battery_cycles), cycles)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(stringResource(R.string.battery_charge_type), chargeType)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(stringResource(R.string.battery_charge_rate), chargeRate)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value ?: "-",
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.Medium
        )
    }
}
