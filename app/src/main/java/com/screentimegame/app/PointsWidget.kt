package com.screentimegame.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.util.Log
import android.widget.RemoteViews
import com.screentimegame.app.data.DAILY_POINTS
import com.screentimegame.app.data.TodayState
import com.screentimegame.app.data.freeHoursStatus
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/** Compact home screen widget showing today's points and remaining screen-time budget. */
open class PointsWidget : AppWidgetProvider() {

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                DailyWorker.schedule(ctx)
                refreshAsync(ctx)
            }
            else -> super.onReceive(ctx, intent)
        }
    }

    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
        // Adding either widget starts background checks, even before opening the app.
        DailyWorker.schedule(ctx)
        refreshAsync(ctx)
    }

    private fun refreshAsync(ctx: Context) {
        val pending = goAsync()
        val appContext = ctx.applicationContext
        thread(name = "widget-refresh") {
            try {
                DailyWorker.refresh(appContext)
            } catch (error: Exception) {
                // Leave the previous timestamp visible if this refresh could not complete.
                Log.w("PointsWidget", "Unable to refresh widgets", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.screentimegame.app.REFRESH_WIDGET"

        /** Both widget sizes use the same score snapshot and update timestamp. */
        fun render(ctx: Context, state: TodayState) {
            val manager = AppWidgetManager.getInstance(ctx)
            val compactIds = manager.getAppWidgetIds(ComponentName(ctx, PointsWidget::class.java))
            val budgetIds = manager.getAppWidgetIds(ComponentName(ctx, BudgetWidget::class.java))
            if (compactIds.isEmpty() && budgetIds.isEmpty()) return

            val left = state.day.pointsLeft
            val minutesLeft = state.remainingMinutes
            val hours = minutesLeft / 60
            val minutes = minutesLeft % 60
            val color = when {
                left > DAILY_POINTS / 2 -> 0xFF2EC4B6.toInt()
                left > DAILY_POINTS / 4 -> 0xFFFFB703.toInt()
                else -> 0xFFEF5B5B.toInt()
            }
            val points = if (state.hasPermission) ctx.getString(R.string.widget_points_left, left)
            else ctx.getString(R.string.widget_unavailable)
            val time = if (state.hasPermission) ctx.getString(R.string.widget_time_left, hours, minutes)
            else ctx.getString(R.string.widget_set_up)
            val description = if (state.hasPermission) {
                ctx.getString(R.string.widget_description, left, hours, minutes)
            } else ctx.getString(R.string.widget_setup_description)
            val openToday = openApp(ctx, "today", 100)

            if (compactIds.isNotEmpty()) {
                val views = RemoteViews(ctx.packageName, R.layout.widget_points).apply {
                    setTextViewText(R.id.widget_points, points)
                    setTextColor(R.id.widget_points, color)
                    setTextViewText(
                        R.id.widget_caption,
                        ctx.getString(
                            if (state.hasPermission) R.string.widget_today else R.string.widget_setup_caption,
                        ),
                    )
                    setTextViewText(R.id.widget_time, time)
                    setContentDescription(R.id.widget_root, description)
                    setOnClickPendingIntent(R.id.widget_root, openToday)
                }
                manager.updateAppWidget(compactIds, views)
            }

            if (budgetIds.isNotEmpty()) {
                val updatedTime = DateFormat.getTimeFormat(ctx).format(Date(state.updatedAt))
                val updated = ctx.getString(R.string.widget_updated, updatedTime)
                val now = Instant.ofEpochMilli(state.updatedAt).atZone(ZoneId.systemDefault())
                val freeStatus = state.settings.freeHoursStatus(now)
                val freeText = when {
                    !state.hasPermission -> ctx.getString(R.string.widget_usage_needed)
                    freeStatus == null -> ctx.getString(R.string.widget_free_off)
                    else -> {
                        val changeTime = DateFormat.getTimeFormat(ctx)
                            .format(Date(freeStatus.nextChange.toInstant().toEpochMilli()))
                        val tomorrow = freeStatus.nextChange.toLocalDate() != now.toLocalDate()
                        val textId = when {
                            freeStatus.isFree && tomorrow -> R.string.widget_free_until_tomorrow
                            freeStatus.isFree -> R.string.widget_free_until
                            tomorrow -> R.string.widget_free_tomorrow
                            else -> R.string.widget_free_from
                        }
                        ctx.getString(textId, changeTime)
                    }
                }
                val goal = state.goal
                val bank = String.format(Locale.getDefault(), "%,d", state.bank)
                val cost = goal?.cost?.coerceAtLeast(1) ?: 1
                val progress = ((state.bank.coerceAtLeast(0).toLong() * 1000 / cost).coerceIn(0, 1000)).toInt()
                val goalName = goal?.name ?: ctx.getString(R.string.widget_choose_goal)
                val goalBank = if (goal == null) ctx.getString(R.string.widget_bank, bank)
                else ctx.getString(
                    R.string.widget_goal_bank,
                    bank,
                    String.format(Locale.getDefault(), "%,d", goal.cost),
                )
                val goalStatus = when {
                    goal == null -> ctx.getString(R.string.widget_open_rewards)
                    state.bank >= goal.cost -> ctx.getString(R.string.widget_goal_ready)
                    else -> ctx.getString(
                        R.string.widget_goal_to_go,
                        String.format(Locale.getDefault(), "%,d", goal.cost - state.bank),
                    )
                }
                val views = RemoteViews(ctx.packageName, R.layout.widget_budget).apply {
                    setTextViewText(R.id.widget_budget_points, points)
                    setTextColor(R.id.widget_budget_points, color)
                    setTextViewText(R.id.widget_budget_time, time)
                    setTextViewText(R.id.widget_budget_free, freeText)
                    setTextColor(
                        R.id.widget_budget_free,
                        if (state.hasPermission && freeStatus?.isFree == true) 0xFF2EC4B6.toInt()
                        else 0xFFB8C4D9.toInt(),
                    )
                    setTextViewText(R.id.widget_budget_updated, updated)
                    setTextViewText(R.id.widget_budget_goal_name, goalName)
                    setTextViewText(R.id.widget_budget_goal_bank, goalBank)
                    setTextViewText(R.id.widget_budget_goal_status, goalStatus)
                    setProgressBar(R.id.widget_budget_goal_progress, 1000, if (goal == null) 0 else progress, false)
                    setContentDescription(R.id.widget_budget_root, "$description $freeText. $updated.")
                    setContentDescription(
                        R.id.widget_budget_goal,
                        "$goalName. $goalBank. $goalStatus. ${ctx.getString(R.string.widget_open_rewards)}",
                    )
                    setOnClickPendingIntent(R.id.widget_budget_root, openToday)
                    setOnClickPendingIntent(R.id.widget_budget_goal, openApp(ctx, "rewards", 101))
                    setOnClickPendingIntent(
                        R.id.widget_budget_refresh,
                        PendingIntent.getBroadcast(
                            ctx, 102, Intent(ctx, PointsWidget::class.java).setAction(ACTION_REFRESH),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        ),
                    )
                }
                manager.updateAppWidget(budgetIds, views)
            }
        }

        private fun openApp(ctx: Context, tab: String, requestCode: Int): PendingIntent =
            PendingIntent.getActivity(
                ctx, requestCode,
                Intent(ctx, MainActivity::class.java)
                    .putExtra("open_tab", tab)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}
