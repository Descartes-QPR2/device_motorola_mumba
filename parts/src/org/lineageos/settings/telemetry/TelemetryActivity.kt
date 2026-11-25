/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.telemetry

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.lineageos.settings.PartsComposeActivity
import org.lineageos.settings.R
import org.lineageos.settings.gpumanager.GpuManagerUtils
import org.lineageos.settings.kernelmanager.KernelManagerUtils
import org.lineageos.settings.ui.theme.ExpressiveShapes
import org.lineageos.settings.ui.theme.ExpressiveTheme

class TelemetryActivity : PartsComposeActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ExpressiveTheme {
                BackHandler { finish() }
                TelemetryScreen(onBackPressed = { finish() })
            }
        }
    }
}

private data class ClusterTelemetry(
    val label: String,
    val curMhz: Int,
    val maxMhz: Int,
    val governor: String,
    val coreOnline: List<Pair<Int, Boolean>>
)

private data class SystemTelemetry(
    val clusters: List<ClusterTelemetry>,
    val gpuModel: String,
    val gpuCurMhz: Int,
    val gpuMaxMhz: Int,
    val gpuBusyPct: Int,
    val gpuTempC: String,
    val battLevel: Int,
    val battTempC: Float,
    val battVoltageV: Float,
    val battCurrentMa: Int,
    val battWatts: Float,
    val ramTotalMb: Long,
    val ramUsedMb: Long,
    val swapTotalMb: Long,
    val swapUsedMb: Long
)

private fun readText(path: String): String? =
    runCatching { File(path).readText().trim() }.getOrNull()

private fun meminfoKb(key: String): Long =
    readText("/proc/meminfo")
        ?.lineSequence()
        ?.firstOrNull { it.startsWith("$key:") }
        ?.split(Regex("\\s+"))
        ?.getOrNull(1)
        ?.toLongOrNull() ?: 0L

private fun collectTelemetry(context: android.content.Context, gpu: GpuManagerUtils): SystemTelemetry {
    val clusters = KernelManagerUtils.getClusters().map { c ->
        val curKhz = readText("/sys/devices/system/cpu/cpufreq/policy${c.policy}/scaling_cur_freq")
            ?.toIntOrNull() ?: 0
        val maxKhz = readText("/sys/devices/system/cpu/cpufreq/policy${c.policy}/cpuinfo_max_freq")
            ?.toIntOrNull()
            ?: KernelManagerUtils.getCurrentMaxFrequency(c.policy).toIntOrNull()
            ?: 1
        val gov = KernelManagerUtils.getCurrentGovernor(c.policy)
        val online = c.cores.map { core ->
            val isOn = if (core == 0) true else readText("/sys/devices/system/cpu/cpu$core/online") != "0"
            core to isOn
        }
        ClusterTelemetry(
            label = c.label,
            curMhz = curKhz / 1000,
            maxMhz = (maxKhz / 1000).coerceAtLeast(1),
            governor = gov,
            coreOnline = online
        )
    }

    val gpuCurHz = gpu.getCurrentFrequency().toLongOrNull() ?: 0L
    val gpuMaxHz = gpu.getCurrentMaxFrequency().toLongOrNull() ?: 1L
    val gpuBusy = gpu.getGpuBusyPercentage().replace("%", "").trim().toIntOrNull() ?: 0

    val battIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = battIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
    val scale = battIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val battPct = if (scale > 0) level * 100 / scale else 0
    val tempTenths = battIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
    val voltMv = battIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
    val bm = context.getSystemService(BatteryManager::class.java)
    val currentUa = readText("/sys/class/power_supply/battery/current_now")?.toLongOrNull()
        ?: bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        ?: 0L
    val currentMa = (currentUa / 1000L).toInt()
    val voltageV = voltMv / 1000f
    val watts = abs(voltageV * (currentMa / 1000f))

    val ramTotal = meminfoKb("MemTotal") / 1024L
    val ramAvail = meminfoKb("MemAvailable") / 1024L
    val swapTotal = meminfoKb("SwapTotal") / 1024L
    val swapFree = meminfoKb("SwapFree") / 1024L

    return SystemTelemetry(
        clusters = clusters,
        gpuModel = gpu.getGpuModel(),
        gpuCurMhz = (gpuCurHz / 1_000_000L).toInt(),
        gpuMaxMhz = (gpuMaxHz / 1_000_000L).toInt().coerceAtLeast(1),
        gpuBusyPct = gpuBusy.coerceIn(0, 100),
        gpuTempC = gpu.getGpuTemperature(),
        battLevel = battPct,
        battTempC = tempTenths / 10f,
        battVoltageV = voltageV,
        battCurrentMa = currentMa,
        battWatts = watts,
        ramTotalMb = ramTotal.coerceAtLeast(1L),
        ramUsedMb = (ramTotal - ramAvail).coerceAtLeast(0L),
        swapTotalMb = swapTotal,
        swapUsedMb = (swapTotal - swapFree).coerceAtLeast(0L)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TelemetryScreen(onBackPressed: () -> Unit) {
    val context = LocalContext.current
    val gpu = remember { GpuManagerUtils() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var data by remember { mutableStateOf<SystemTelemetry?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            data = withContext(Dispatchers.IO) { collectTelemetry(context, gpu) }
            delay(1000L)
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.telemetry_title), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBackPressed) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.onyx_navigate_back)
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
        val t = data
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (t != null) {
                // Quick 2x2 Summary Grid
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickMetricTile(
                                label = stringResource(R.string.telemetry_batt_temp),
                                value = String.format("%.1f °C", t.battTempC),
                                modifier = Modifier.weight(1f)
                            )
                            QuickMetricTile(
                                label = stringResource(R.string.telemetry_power),
                                value = String.format("%.1f W", t.battWatts),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickMetricTile(
                                label = stringResource(R.string.gpu_busy_percentage_title),
                                value = "${t.gpuBusyPct}%",
                                modifier = Modifier.weight(1f)
                            )
                            QuickMetricTile(
                                label = stringResource(R.string.memory_ram),
                                value = "${(t.ramUsedMb * 100 / t.ramTotalMb)}%",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // CPU Clusters
                item {
                    TelemetrySectionCard(
                        icon = Icons.Outlined.DeveloperBoard,
                        title = stringResource(R.string.telemetry_cpu_section)
                    ) {
                        t.clusters.forEachIndexed { idx, cluster ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cluster.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = cluster.governor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${cluster.curMhz} MHz",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "/ ${cluster.maxMhz} MHz",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (cluster.curMhz.toFloat() / cluster.maxMhz.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    cluster.coreOnline.forEach { (core, online) ->
                                        Surface(
                                            color = if (online) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            },
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = "C$core",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (online) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // GPU Card
                item {
                    TelemetrySectionCard(
                        icon = Icons.Outlined.Speed,
                        title = t.gpuModel
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${t.gpuCurMhz} MHz / ${t.gpuMaxMhz} MHz",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${t.gpuTempC} °C",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (t.gpuBusyPct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }

                // Battery Card
                item {
                    TelemetrySectionCard(
                        icon = Icons.Outlined.BatteryChargingFull,
                        title = stringResource(R.string.battery_title)
                    ) {
                        TelemetryRow(stringResource(R.string.telemetry_level), "${t.battLevel}%")
                        TelemetryRow(stringResource(R.string.telemetry_voltage), String.format("%.2f V", t.battVoltageV))
                        TelemetryRow(stringResource(R.string.telemetry_current), "${t.battCurrentMa} mA")
                        TelemetryRow(stringResource(R.string.telemetry_power), String.format("%.2f W", t.battWatts))
                        TelemetryRow(stringResource(R.string.telemetry_batt_temp), String.format("%.1f °C", t.battTempC))
                    }
                }

                // Memory & ZRAM Card
                item {
                    TelemetrySectionCard(
                        icon = Icons.Outlined.Memory,
                        title = stringResource(R.string.memory_title)
                    ) {
                        TelemetryRow(stringResource(R.string.memory_ram), "${t.ramUsedMb} / ${t.ramTotalMb} MB")
                        LinearProgressIndicator(
                            progress = { (t.ramUsedMb.toFloat() / t.ramTotalMb.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        if (t.swapTotalMb > 0L) {
                            Spacer(modifier = Modifier.height(4.dp))
                            TelemetryRow(stringResource(R.string.memory_swap), "${t.swapUsedMb} / ${t.swapTotalMb} MB")
                            LinearProgressIndicator(
                                progress = { (t.swapUsedMb.toFloat() / t.swapTotalMb.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun TelemetrySectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveShapes.ShapeExtraLarge,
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
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            content()
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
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
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
