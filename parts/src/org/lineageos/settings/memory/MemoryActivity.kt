/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.memory

import android.content.Context
import android.os.Bundle
import android.os.SystemProperties
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import org.lineageos.settings.PartsComposeActivity
import org.lineageos.settings.R
import org.lineageos.settings.ui.components.ExpressiveHeroCard
import org.lineageos.settings.ui.components.ExpressiveIconContainer
import org.lineageos.settings.ui.components.ExpressiveSegmentCard
import org.lineageos.settings.ui.components.ExpressiveTopBar
import org.lineageos.settings.ui.components.ExpressiveValuePill
import org.lineageos.settings.ui.theme.ExpressiveTheme

class MemoryActivity : PartsComposeActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ExpressiveTheme {
                BackHandler { finish() }
                MemoryScreen(onBackPressed = { finish() })
            }
        }
    }
}

object MemoryTuning {
    const val PREFS = "memory_tuning"
    const val KEY_SWAPPINESS = "swappiness"
    const val KEY_CACHE_PRESSURE = "vfs_cache_pressure"
    const val PROP_SWAPPINESS = "sys.parts.mem.swappiness"
    const val PROP_CACHE_PRESSURE = "sys.parts.mem.cache"
    const val DEFAULT_SWAPPINESS = 100
    const val DEFAULT_CACHE_PRESSURE = 100

    fun apply(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_SWAPPINESS)) {
            SystemProperties.set(PROP_SWAPPINESS, prefs.getInt(KEY_SWAPPINESS, DEFAULT_SWAPPINESS).toString())
        }
        if (prefs.contains(KEY_CACHE_PRESSURE)) {
            SystemProperties.set(
                PROP_CACHE_PRESSURE,
                prefs.getInt(KEY_CACHE_PRESSURE, DEFAULT_CACHE_PRESSURE).toString()
            )
        }
    }
}

private const val ZRAM = "/sys/block/zram0"

private fun readFile(path: String): String? =
    runCatching { File(path).readText().trim() }.getOrNull()

private fun meminfoKb(key: String): Long? =
    readFile("/proc/meminfo")
        ?.lineSequence()
        ?.firstOrNull { it.startsWith("$key:") }
        ?.split(Regex("\\s+"))
        ?.getOrNull(1)
        ?.toLongOrNull()

private fun formatMb(kb: Long?): String = kb?.let { "${it / 1024} MB" } ?: "-"

private fun zramAlgorithm(): String? =
    readFile("$ZRAM/comp_algorithm")?.let { line ->
        Regex("\\[(.+?)]").find(line)?.groupValues?.get(1) ?: line
    }

private fun zramRatio(): String? {
    val stat = readFile("$ZRAM/mm_stat")?.split(Regex("\\s+")) ?: return null
    val original = stat.getOrNull(0)?.toLongOrNull() ?: return null
    val compressed = stat.getOrNull(1)?.toLongOrNull() ?: return null
    if (compressed <= 0L) return null
    return String.format("%.2f : 1", original.toDouble() / compressed)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(onBackPressed: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = remember {
        context.applicationContext.getSharedPreferences(MemoryTuning.PREFS, Context.MODE_PRIVATE)
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var swappiness by remember {
        mutableFloatStateOf(
            prefs.getInt(MemoryTuning.KEY_SWAPPINESS, MemoryTuning.DEFAULT_SWAPPINESS).toFloat()
        )
    }
    var cachePressure by remember {
        mutableFloatStateOf(
            prefs.getInt(MemoryTuning.KEY_CACHE_PRESSURE, MemoryTuning.DEFAULT_CACHE_PRESSURE)
                .toFloat()
        )
    }

    val memTotal = remember { meminfoKb("MemTotal") }
    val memAvail = remember { meminfoKb("MemAvailable") }
    val swapTotal = remember { meminfoKb("SwapTotal") }
    val swapFree = remember { meminfoKb("SwapFree") }
    val algo = remember { zramAlgorithm() }
    val ratio = remember { zramRatio() }

    fun save() {
        prefs.edit()
            .putInt(MemoryTuning.KEY_SWAPPINESS, swappiness.toInt())
            .putInt(MemoryTuning.KEY_CACHE_PRESSURE, cachePressure.toInt())
            .apply()
        MemoryTuning.apply(context)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            ExpressiveTopBar(
                title = stringResource(R.string.memory_title),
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
                    title = formatMb(memTotal),
                    subtitle = "${stringResource(R.string.memory_available)}: ${formatMb(memAvail)}",
                    icon = Icons.Outlined.Memory,
                    badge = algo?.let { "ZRAM • $it" }
                )
            }

            item {
                ExpressiveSegmentCard(index = 0, count = 1) {
                    InfoRow(stringResource(R.string.memory_ram), formatMb(memTotal))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(stringResource(R.string.memory_available), formatMb(memAvail))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(stringResource(R.string.memory_swap), formatMb(swapTotal))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(
                        stringResource(R.string.memory_swap_used),
                        formatMb(if (swapTotal != null && swapFree != null) swapTotal - swapFree else null)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(stringResource(R.string.memory_zram_algorithm), algo)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(stringResource(R.string.memory_zram_ratio), ratio)
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    ExpressiveSegmentCard(index = 0, count = 2) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ExpressiveIconContainer(Icons.Outlined.Tune)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.memory_swappiness_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    stringResource(R.string.memory_swappiness_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ExpressiveValuePill("${swappiness.toInt()}")
                        }
                        Slider(
                            value = swappiness,
                            onValueChange = { swappiness = it },
                            onValueChangeFinished = { save() },
                            valueRange = 0f..200f,
                            steps = 19
                        )
                    }

                    ExpressiveSegmentCard(index = 1, count = 2) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ExpressiveIconContainer(Icons.Outlined.Tune)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.memory_cache_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    stringResource(R.string.memory_cache_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ExpressiveValuePill("${cachePressure.toInt()}")
                        }
                        Slider(
                            value = cachePressure,
                            onValueChange = { cachePressure = it },
                            onValueChangeFinished = { save() },
                            valueRange = 50f..200f,
                            steps = 14
                        )
                    }
                }
            }

            item {
                FilledTonalButton(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        swappiness = MemoryTuning.DEFAULT_SWAPPINESS.toFloat()
                        cachePressure = MemoryTuning.DEFAULT_CACHE_PRESSURE.toFloat()
                        save()
                    }
                ) {
                    Text(stringResource(R.string.memory_reset))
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
