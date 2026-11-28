package com.screentimegame.app.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process

/** Reads Android's own usage log to work out how long each app was on screen. */
object UsageTracker {
    // Event type numbers from UsageEvents.Event. Written out because some of the named
    // constants only exist on newer Android versions than the oldest one we support.
    private const val ACTIVITY_RESUMED = 1
    private const val ACTIVITY_PAUSED = 2
    private const val SCREEN_NON_INTERACTIVE = 16
    private const val ACTIVITY_STOPPED = 23
    private const val DEVICE_SHUTDOWN = 26

    /** How far before the window we start reading, to catch an app that was already open. */
    private const val LOOKBACK_MS = 3 * 60 * 60 * 1000L

    fun hasPermission(ctx: Context): Boolean {
        val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** One stretch of time an app spent on screen. */
    data class Session(val pkg: String, val from: Long, val to: Long)

    /** Every stretch an app was on screen between [start] and [end], clipped to that window. */
    fun sessions(ctx: Context, start: Long, end: Long): List<Session> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(start - LOOKBACK_MS, end) ?: return emptyList()

        val result = ArrayList<Session>()
        val openActivities = HashMap<String, HashSet<String>>()
        val openSince = HashMap<String, Long>()

        fun add(pkg: String, from: Long, to: Long) {
            val s = maxOf(from, start)
            val t = minOf(to, end)
            if (t > s) result.add(Session(pkg, s, t))
        }

        fun closeAll(at: Long) {
            openSince.forEach { (pkg, since) -> add(pkg, since, at) }
            openSince.clear()
            openActivities.clear()
        }

        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: continue
            val cls = e.className ?: ""
            when (e.eventType) {
                ACTIVITY_RESUMED -> {
                    val set = openActivities.getOrPut(pkg) { HashSet() }
                    if (set.isEmpty()) openSince[pkg] = e.timeStamp
                    set.add(cls)
                }

                ACTIVITY_PAUSED, ACTIVITY_STOPPED -> {
                    val set = openActivities[pkg]
                    if (set != null && set.remove(cls) && set.isEmpty()) {
                        openSince.remove(pkg)?.let { add(pkg, it, e.timeStamp) }
                    }
                }

                SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN -> closeAll(e.timeStamp)
            }
        }
        // Whatever is still open is on screen right now (or was when the window ended).
        closeAll(minOf(end, System.currentTimeMillis()))
        return result
    }
}
