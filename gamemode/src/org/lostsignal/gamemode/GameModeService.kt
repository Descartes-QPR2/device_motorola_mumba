/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lostsignal.gamemode

import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.UserManager
import android.util.Log

class GameModeService : Service() {

    private lateinit var prefs: GamePrefs
    private lateinit var controller: GameModeController
    private lateinit var usageStats: UsageStatsManager
    private lateinit var power: PowerManager
    private lateinit var users: UserManager
    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler

    private var lastForeground: String? = null

    private val poll = object : Runnable {
        override fun run() {
            try {
                update()
            } catch (e: RuntimeException) {
                Log.e(TAG, "poll failed", e)
            }
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = GamePrefs(this)
        controller = GameModeController(this)
        usageStats = getSystemService(UsageStatsManager::class.java)
        power = getSystemService(PowerManager::class.java)
        users = getSystemService(UserManager::class.java)
        thread = HandlerThread(TAG).apply { start() }
        handler = Handler(thread.looper)
        handler.post(poll)
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        handler.post { controller.stop() }
        thread.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun update() {
        if (!prefs.enabled) {
            controller.stop()
            return
        }
        if (!users.isUserUnlocked) return
        if (!power.isInteractive) {
            controller.stop()
            return
        }
        val foreground = currentForegroundPackage() ?: lastForeground
        lastForeground = foreground
        if (foreground != null && prefs.isGame(foreground)) {
            if (controller.active) controller.update(prefs) else controller.start(prefs)
        } else {
            controller.stop()
        }
    }

    private fun currentForegroundPackage(): String? {
        val now = System.currentTimeMillis()
        val events = try {
            usageStats.queryEvents(now - QUERY_WINDOW_MS, now)
        } catch (e: IllegalStateException) {
            return null
        } catch (e: SecurityException) {
            Log.w(TAG, "usage events denied", e)
            return null
        } ?: return null
        val event = UsageEvents.Event()
        var pkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                pkg = event.packageName
            }
        }
        return pkg
    }

    companion object {
        private const val TAG = "GameModeService"
        private const val POLL_INTERVAL_MS = 2000L
        private const val QUERY_WINDOW_MS = 10_000L
    }
}
