/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.memory

import android.content.Context
import android.os.Bundle
import android.os.SystemProperties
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import org.lineageos.settings.PartsComposeActivity
import org.lineageos.settings.R
import org.lineageos.settings.ui.theme.ExpressiveShapes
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

    fun save() {
        prefs.edit()
            .putInt(MemoryTuning.KEY_SWAPPINESS, swappiness.toInt())
            .putInt(MemoryTuning.KEY_CACHE_PRESSURE, cachePressure.toInt())
            .apply()
        MemoryTuning.apply(context)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.memory_title)) },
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                MemoryCard {
                    InfoRow(stringResource(R.string.memory_ram), formatMb(meminfoKb("MemTotal")))
                    InfoRow(stringResource(R.string.memory_available), formatMb(meminfoKb("MemAvailable")))
                    val swapTotal = meminfoKb("SwapTotal")
                    val swapFree = meminfoKb("SwapFree")
                    InfoRow(stringResource(R.string.memory_swap), formatMb(swapTotal))
                    InfoRow(
                        stringResource(R.string.memory_swap_used),
                        formatMb(if (swapTotal != null && swapFree != null) swapTotal - swapFree else null)
                    )
                    InfoRow(stringResource(R.string.memory_zram_algorithm), zramAlgorithm())
                    InfoRow(stringResource(R.string.memory_zram_ratio), zramRatio())
                }
            }
            item {
                MemoryCard {
                    Text(
                        stringResource(R.string.memory_swappiness_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        stringResource(R.string.memory_swappiness_summary),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text("${swappiness.toInt()}", style = MaterialTheme.typography.titleLarge)
                    Slider(
                        value = swappiness,
                        onValueChange = { swappiness = it },
                        onValueChangeFinished = { save() },
                        valueRange = 0f..200f,
                        steps = 19
                    )
                }
            }
            item {
                MemoryCard {
                    Text(
                        stringResource(R.string.memory_cache_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        stringResource(R.string.memory_cache_summary),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text("${cachePressure.toInt()}", style = MaterialTheme.typography.titleLarge)
                    Slider(
                        value = cachePressure,
                        onValueChange = { cachePressure = it },
                        onValueChangeFinished = { save() },
                        valueRange = 50f..200f,
                        steps = 14
                    )
                }
            }
            item {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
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
private fun MemoryCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveShapes.ShapeExtraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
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
