/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.settings.storage

import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import org.lineageos.settings.PartsComposeActivity
import org.lineageos.settings.R
import org.lineageos.settings.ui.components.ExpressiveHeroCard
import org.lineageos.settings.ui.components.ExpressiveSectionLabel
import org.lineageos.settings.ui.components.ExpressiveSegmentCard
import org.lineageos.settings.ui.components.ExpressiveTopBar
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
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snapshot = remember { readStorageSnapshot() }

    val usageRatio = if (snapshot.totalBytes > 0L) {
        (snapshot.usedBytes.toFloat() / snapshot.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            ExpressiveTopBar(
                title = stringResource(R.string.storage_health_title),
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
                    title = formatGb(snapshot.usedBytes),
                    subtitle = stringResource(
                        R.string.storage_health_of_total,
                        formatGb(snapshot.totalBytes),
                        formatGb(snapshot.freeBytes)
                    ),
                    icon = Icons.Outlined.Storage,
                    badge = snapshot.eolInfo
                )
            }

            item {
                ExpressiveSegmentCard(index = 0, count = 1) {
                    LinearProgressIndicator(
                        progress = { usageRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
            }

            item {
                ExpressiveSectionLabel(stringResource(R.string.storage_ufs_details).uppercase())
            }

            item {
                ExpressiveSegmentCard(index = 0, count = 1) {
                    StorageInfoRow(stringResource(R.string.storage_ufs_model), snapshot.model)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    StorageInfoRow(stringResource(R.string.storage_ufs_rev), snapshot.rev)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    StorageInfoRow("Pre-EOL health", snapshot.eolInfo)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    StorageInfoRow("Wear level (Type A)", snapshot.lifeA)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    StorageInfoRow("Wear level (Type B)", snapshot.lifeB)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    StorageInfoRow(stringResource(R.string.storage_ufs_hid_color), snapshot.hidColor)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    StorageInfoRow("UFSHID version", snapshot.hidVersion)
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
                            text = stringResource(R.string.storage_health_readonly_footer),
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
