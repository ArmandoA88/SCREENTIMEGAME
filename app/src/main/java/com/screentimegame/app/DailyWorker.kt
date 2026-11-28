package com.screentimegame.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.screentimegame.app.data.DAILY_POINTS
import com.screentimegame.app.data.GameEngine
import com.screentimegame.app.data.Store
import com.screentimegame.app.data.TodayState
import com.screentimegame.app.data.freeHoursStatus
import com.screentimegame.app.data.nextTimeWarning
import com.screentimegame.app.ui.fmtDuration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Checks the budget periodically. Android can defer background work; the same checks also run
 * while the app is open and whenever a widget is refreshed.
 */
class DailyWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        refresh(applicationContext)
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "game"

        fun schedule(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "daily-check",
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<DailyWorker>(15, TimeUnit.MINUTES).build(),
            )
        }

        /** Shared refresh path for background work, the app, and user-triggered widget refreshes. */
        @Synchronized
        fun refresh(ctx: Context): TodayState {
            val store = Store.get(ctx)
            GameEngine.finalizePastDays(ctx)?.let { day ->
                notify(
                    ctx, 1,
                    "${day.date}: ${day.pointsLeft} of $DAILY_POINTS points kept",
                    "Counted screen time ${fmtDuration(day.countedMs)}. Bank: ${store.bank} points.",
                )
            }
            val state = GameEngine.today(ctx)
            PointsWidget.render(ctx, state)
            checkAlerts(ctx, state)
            return state
        }

        /** Persist only delivered warnings, once per threshold per local day. */
        @Synchronized
        fun checkAlerts(ctx: Context, state: TodayState) {
            if (!state.hasPermission) return
            val now = Instant.ofEpochMilli(state.updatedAt).atZone(ZoneId.systemDefault())
            if (state.settings.freeHoursStatus(now)?.isFree == true) return

            val store = Store.get(ctx)
            val left = state.day.pointsLeft
            val level = if (left <= 0) 2 else if (left <= DAILY_POINTS / 4) 1 else 0
            val date = state.day.date
            val previous = store.alertState?.split("|")
                ?.takeIf { it.size == 2 && it[0] == date }?.get(1)?.toIntOrNull() ?: 0

            if (level == 2) {
                if (previous < level && notify(
                        ctx, 2, "You are out of points for today",
                        "Your counted screen-time budget is used up. Fresh points tomorrow.",
                    )
                ) store.alertState = "$date|$level"
                return
            }

            val notified = store.timeAlertState?.split("|")
                ?.takeIf { it.size == 2 && it[0] == date }?.get(1)
                ?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
            val warning = nextTimeWarning(state.remainingMinutes, state.settings.timeWarnings, notified)
            if (warning != null) {
                val time = when (state.remainingMinutes) {
                    0L -> "Less than a minute"
                    1L -> "1 minute"
                    else -> "${state.remainingMinutes} minutes"
                }
                if (notify(
                        ctx, 2, "$time of screen time left today",
                        "$left points remain. Double-cost apps use time twice as fast.",
                    )
                ) {
                    store.timeAlertState = "$date|${(notified + warning).sortedDescending().joinToString(",")}"
                    store.alertState = "$date|${maxOf(previous, level)}"
                }
            } else if (level > previous && notify(
                    ctx, 2, "Only $left points left today",
                    "Put the phone down to keep them for your bank.",
                )
            ) store.alertState = "$date|$level"
        }

        fun notify(ctx: Context, id: Int, title: String, text: String): Boolean {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                    ctx, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) return false

            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Game updates", NotificationManager.IMPORTANCE_DEFAULT)
            )
            if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled() ||
                nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
            ) return false
            val open = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            return runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }.isSuccess
        }
    }
}
