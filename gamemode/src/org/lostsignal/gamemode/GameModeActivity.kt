/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lostsignal.gamemode

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GameModeActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.createCredentialProtectedStorageContext())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GameModeTheme {
                BackHandler { finish() }
                GameModeScreen(onBackPressed = { finish() })
            }
        }
    }
}

private data class AppEntry(val label: String, val pkg: String, val likelyGame: Boolean)

private val ENGINE_LIBS = setOf(
    "libunity.so", "libil2cpp.so", "libUE4.so", "libUnreal.so", "libgodot_android.so",
)

private fun isLikelyGame(info: ApplicationInfo): Boolean {
    if (info.category == ApplicationInfo.CATEGORY_GAME) return true
    return runCatching {
        File(info.nativeLibraryDir).list()?.any { it in ENGINE_LIBS || it.startsWith("libcocos") }
    }.getOrNull() == true
}

private fun loadApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(launcher, 0)
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .map { AppEntry(it.loadLabel(pm).toString(), it.packageName, isLikelyGame(it)) }
        .sortedWith(compareByDescending<AppEntry> { it.likelyGame }.thenBy { it.label.lowercase() })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameModeScreen(onBackPressed: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { GamePrefs(context) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var enabled by remember { mutableStateOf(prefs.enabled) }
    var performance by remember { mutableStateOf(prefs.performance) }
    var lockRefresh by remember { mutableStateOf(prefs.lockRefresh) }
    var bypass by remember { mutableStateOf(prefs.bypass) }
    var bypassMin by remember { mutableFloatStateOf(prefs.bypassMinBattery.toFloat()) }
    val selected = remember { mutableStateListOf<String>().apply { addAll(prefs.games) } }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadApps(context) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.gamemode_title)) },
                navigationIcon = {
                    IconButton(onClick = onBackPressed) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.gamemode_back)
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
                SectionCard {
                    ToggleRow(
                        stringResource(R.string.gamemode_enable),
                        stringResource(R.string.gamemode_summary),
                        enabled
                    ) {
                        enabled = it
                        prefs.enabled = it
                    }
                }
            }
            item {
                SectionCard {
                    ToggleRow(
                        stringResource(R.string.gamemode_perf_title),
                        stringResource(R.string.gamemode_perf_summary),
                        performance
                    ) {
                        performance = it
                        prefs.performance = it
                    }
                }
            }
            item {
                SectionCard {
                    ToggleRow(
                        stringResource(R.string.gamemode_refresh_title),
                        stringResource(R.string.gamemode_refresh_summary),
                        lockRefresh
                    ) {
                        lockRefresh = it
                        prefs.lockRefresh = it
                    }
                }
            }
            item {
                SectionCard {
                    ToggleRow(
                        stringResource(R.string.gamemode_bypass_title),
                        stringResource(R.string.gamemode_bypass_summary),
                        bypass
                    ) {
                        bypass = it
                        prefs.bypass = it
                    }
                    if (bypass) {
                        Text(
                            stringResource(R.string.gamemode_bypass_min, bypassMin.toInt()),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Slider(
                            value = bypassMin,
                            onValueChange = { bypassMin = it },
                            onValueChangeFinished = { prefs.bypassMinBattery = bypassMin.toInt() },
                            valueRange = 20f..100f
                        )
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.gamemode_games_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }
            items(apps, key = { it.pkg }) { app ->
                SectionCard {
                    ToggleRow(app.label, app.pkg, app.pkg in selected) {
                        prefs.setGame(app.pkg, it)
                        if (it) selected.add(app.pkg) else selected.remove(app.pkg)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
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
private fun ToggleRow(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(summary, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
