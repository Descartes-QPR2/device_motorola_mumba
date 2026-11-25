/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.storage

import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.SystemProperties
import android.view.HapticFeedbackConstants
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.lineageos.settings.PartsComposeActivity
import org.lineageos.settings.R
import org.lineageos.settings.ui.theme.ExpressiveShapes
import org.lineageos.settings.ui.theme.ExpressiveTheme

class StorageHealthActivity : PartsComposeActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ExpressiveTheme {
                BackHandler { finish() }
                StorageHealthScreen(onBackPressed = { finish() })
            }
        }
    }
}

private const val UFS_BASE = "/sys/devices/platform/soc/1d84000.ufshc"
private const val UFS_EOL_INFO = "$UFS_BASE/health_descriptor/eol_info"
private const val UFS_LIFE_A = "$UFS_BASE/health_descriptor/life_time_estimation_a"
private const val UFS_LIFE_B = "$UFS_BASE/health_descriptor/life_time_estimation_b"
private const val UFS_MANUFACTURER = "$UFS_BASE/string_descriptors/manufacturer_name"
private const val UFS_PRODUCT = "$UFS_BASE/string_descriptors/product_name"
private const val UFS_PRODUCT_REV = "$UFS_BASE/string_descriptors/product_revision"
private const val UFS_HID_COLOR = "$UFS_BASE/ufshid/color"
private const val UFS_HID_VERSION = "$UFS_BASE/ufshid/version"
private const val PROP_MANUAL_GC = "sys.parts.ufs.manual_gc"

private data class StorageSnapshot(
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
    val eolInfo: String?,
    val lifeA: String?,
    val lifeB: String?,
    val model: String?,
    val rev: String?,
    val hidColor: String?,
    val hidVersion: String?
)

private fun readSysfs(path: String): String? =
    runCatching { File(path).readText().trim().takeIf { it.isNotEmpty() } }.getOrNull()

private fun parseHexInt(raw: String?): Int? {
    val s = raw?.trim() ?: return null
    return if (s.startsWith("0x", ignoreCase = true)) {
        s.substring(2).toIntOrNull(16)
    } else {
        s.toIntOrNull()
    }
}

private fun formatEol(raw: String?): String? = when (parseHexInt(raw)) {
    1 -> "Normal (<80%)"
    2 -> "Warning (80%+)"
    3 -> "Urgent (90%+)"
    null -> raw
    else -> raw
}

private fun formatLifeTime(raw: String?): String? {
    val v = parseHexInt(raw) ?: return raw
    return when (v) {
        in 1..10 -> "${(v - 1) * 10}–${v * 10}% used"
        11 -> "Exceeded (>100%)"
        else -> raw
    }
}

private fun readStorageSnapshot(): StorageSnapshot {
    val stat = StatFs(Environment.getDataDirectory().path)
    val total = stat.totalBytes
    val free = stat.availableBytes
    val used = (total - free).coerceAtLeast(0L)
    val vendor = readSysfs(UFS_MANUFACTURER)
    val product = readSysfs(UFS_PRODUCT)
    val fullModel = listOfNotNull(vendor, product).joinToString(" ").takeIf { it.isNotEmpty() }
    return StorageSnapshot(
        totalBytes = total,
        usedBytes = used,
        freeBytes = free,
        eolInfo = formatEol(readSysfs(UFS_EOL_INFO)),
        lifeA = formatLifeTime(readSysfs(UFS_LIFE_A)),
        lifeB = formatLifeTime(readSysfs(UFS_LIFE_B)),
        model = fullModel,
        rev = readSysfs(UFS_PRODUCT_REV),
        hidColor = readSysfs(UFS_HID_COLOR),
        hidVersion = readSysfs(UFS_HID_VERSION)
    )
}

private fun formatGb(bytes: Long): String =
    String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StorageHealthScreen(onBackPressed: () -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var snapshot by remember { mutableStateOf(readStorageSnapshot()) }
    var gcRunning by remember { mutableStateOf(SystemProperties.get(PROP_MANUAL_GC, "0") == "1") }
    var gcCompleted by remember { mutableStateOf(false) }

    LaunchedEffect(gcRunning) {
        if (gcRunning) {
            repeat(15) {
                delay(1000L)
                snapshot = readStorageSnapshot()
            }
            SystemProperties.set(PROP_MANUAL_GC, "0")
            gcRunning = false
            gcCompleted = true
            snapshot = readStorageSnapshot()
        }
    }

    val usageRatio = if (snapshot.totalBytes > 0L) {
        (snapshot.usedBytes.toFloat() / snapshot.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.storage_health_title), fontWeight = FontWeight.SemiBold) },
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Storage Capacity Hero Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveShapes.ShapeExtraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = formatGb(snapshot.usedBytes),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(
                                        R.string.storage_health_of_total,
                                        formatGb(snapshot.totalBytes),
                                        formatGb(snapshot.freeBytes)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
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
                                    imageVector = Icons.Outlined.Storage,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { usageRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }

            // Manual UFS Defrag / GC Card
            item {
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
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CleaningServices,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.storage_gc_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.storage_gc_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (gcCompleted && !gcRunning) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.storage_gc_done),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }

                        if (gcRunning) {
                            OutlinedButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    SystemProperties.set(PROP_MANUAL_GC, "0")
                                    gcRunning = false
                                    snapshot = readStorageSnapshot()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(50)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(stringResource(R.string.storage_gc_stop))
                            }
                        } else {
                            Button(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    gcCompleted = false
                                    SystemProperties.set(PROP_MANUAL_GC, "1")
                                    gcRunning = true
                                    scope.launch { snapshot = readStorageSnapshot() }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(stringResource(R.string.storage_gc_run))
                            }
                        }
                    }
                }
            }

            // UFS Health & Hardware Telemetry Card
            item {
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.storage_ufs_details),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        StorageInfoRow(stringResource(R.string.storage_ufs_model), snapshot.model)
                        StorageInfoRow(stringResource(R.string.storage_ufs_rev), snapshot.rev)
                        StorageInfoRow("Pre-EOL health", snapshot.eolInfo)
                        StorageInfoRow("Wear level (Type A)", snapshot.lifeA)
                        StorageInfoRow("Wear level (Type B)", snapshot.lifeB)
                        StorageInfoRow(stringResource(R.string.storage_ufs_hid_color), snapshot.hidColor)
                        StorageInfoRow("UFSHID version", snapshot.hidVersion)
                    }
                }
            }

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
                            text = stringResource(R.string.storage_gc_footer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageInfoRow(label: String, value: String?) {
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
            text = value ?: stringResource(R.string.kernel_value_unavailable),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
