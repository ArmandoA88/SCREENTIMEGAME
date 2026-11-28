package com.screentimegame.app.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

data class TodayState(
    val hasPermission: Boolean,
    val day: DayRecord,
    val bank: Int,
    val settings: Settings = Settings(),
    val updatedAt: Long = System.currentTimeMillis(),
    val goal: Reward? = null,
) {
    val allowanceMinutes: Int get() = settings.allowanceMinutes(LocalDate.parse(day.date))
    val remainingMinutes: Long get() = remainingMinutes(day.pointsLeft, allowanceMinutes)
}

data class Badge(val emoji: String, val name: String, val how: String, val earned: Boolean)

/** The rules of the game: how screen time turns into points, days into bank, history into badges. */
object GameEngine {
    /** A day counts toward the streak when at least this many points survive. */
    const val GOOD_DAY = 500
    const val POINTS_PER_LEVEL = 3000

    /** Break bonus: this many points for each full [BREAK_MS] between two uses of the phone. */
    const val BREAK_BONUS = 25
    private const val BREAK_MS = 60 * 60_000L

    /** Android only keeps detailed usage events for about a week. */
    private const val MAX_DAYS_BACK = 6L

    private fun dayBounds(date: LocalDate): Pair<Long, Long> {
        val zone = ZoneId.systemDefault()
        return date.atStartOfDay(zone).toInstant().toEpochMilli() to
            date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    private fun label(ctx: Context, pkg: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /** Points earned for every full hour between two uses of the phone. */
    private fun breakBonus(sessions: List<UsageTracker.Session>): Int {
        var bonus = 0L
        var lastEnd = -1L
        for (s in sessions.sortedBy { it.from }) {
            if (lastEnd >= 0 && s.from > lastEnd) {
                bonus += (s.from - lastEnd) / BREAK_MS * BREAK_BONUS
            }
            lastEnd = maxOf(lastEnd, s.to)
        }
        return bonus.toInt()
    }

    fun computeDay(ctx: Context, date: LocalDate, settings: Settings, maxApps: Int): DayRecord {
        val (start, end) = dayBounds(date)
        // Time spent in this app is free, so checking your score never costs points.
        val sessions = UsageTracker.sessions(ctx, start, end).filter { it.pkg != ctx.packageName }
        val free = settings.freeWindowsForDay(date, ZoneId.systemDefault())

        var screenMs = 0L
        var freeMs = 0L
        val paid = HashMap<String, Long>()
        for (s in sessions) {
            val length = s.to - s.from
            val inFree = free.sumOf { w -> maxOf(0L, minOf(s.to, w.last) - maxOf(s.from, w.first)) }
            screenMs += length
            freeMs += inFree
            val counts = settings.mode == TrackMode.ALL ||
                s.pkg in settings.selectedApps || s.pkg in settings.costlyApps
            if (counts) paid[s.pkg] = (paid[s.pkg] ?: 0L) + (length - inFree)
        }

        // Points per millisecond = DAILY_POINTS / (drainMinutes * 60,000).
        val drainMs = settings.allowanceMinutes(date) * 60_000L
        fun mult(pkg: String) = if (pkg in settings.costlyApps) 2 else 1
        fun cost(pkg: String, ms: Long) = ms * mult(pkg) * DAILY_POINTS / drainMs

        val lost = paid.entries.sumOf { it.value * mult(it.key) } * DAILY_POINTS / drainMs
        val bonus = if (settings.breakBonus) breakBonus(sessions) else 0
        val apps = paid.entries
            .filter { it.value >= 1000 }
            .sortedByDescending { cost(it.key, it.value) }
            .take(maxApps)
            .map { AppUsage(it.key, label(ctx, it.key), it.value, cost(it.key, it.value).toInt(), mult(it.key)) }
        return DayRecord(
            date = date.toString(),
            screenMs = screenMs,
            countedMs = paid.values.sum(),
            pointsLost = minOf(lost, 99_999L).toInt(),
            // The bonus wins back lost points but never lifts a day above the starting amount.
            pointsLeft = (DAILY_POINTS - lost + bonus).coerceIn(0L, DAILY_POINTS.toLong()).toInt(),
            topApps = apps,
            bonus = bonus,
            freeMs = freeMs,
        )
    }

    fun today(ctx: Context): TodayState {
        val store = Store.get(ctx)
        val settings = store.settings
        val now = ZonedDateTime.now()
        val date = now.toLocalDate()
        val ok = UsageTracker.hasPermission(ctx)
        val day = if (ok) {
            computeDay(ctx, date, settings, 20)
        } else {
            DayRecord(
                date = date.toString(), screenMs = 0, countedMs = 0,
                pointsLost = 0, pointsLeft = DAILY_POINTS, topApps = emptyList(),
            )
        }
        val goalId = store.pinnedRewardId
        val goal = if (goalId == null) null else store.rewards().firstOrNull { it.id == goalId }
        return TodayState(ok, day, store.bank, settings, now.toInstant().toEpochMilli(), goal)
    }

    /**
     * Closes every day that has ended since the last check: records its stats and moves the
     * leftover points into the bank. Returns the newest day closed, or null if there was none.
     */
    @Synchronized
    fun finalizePastDays(ctx: Context): DayRecord? {
        val store = Store.get(ctx)
        val today = LocalDate.now()
        val last = store.lastFinalized ?: today.minusDays(1).also { store.lastFinalized = it }
        if (!last.isBefore(today.minusDays(1))) return null
        // Without permission we cannot score the day; wait until it is granted.
        if (!UsageTracker.hasPermission(ctx)) return null

        var newest: DayRecord? = null
        var d = last.plusDays(1)
        while (d.isBefore(today)) {
            if (!d.isBefore(today.minusDays(MAX_DAYS_BACK))) {
                val rec = computeDay(ctx, d, store.settings, 8)
                store.addHistory(rec)
                store.bank += rec.pointsLeft
                store.unseenSummary = rec.date
                newest = rec
            }
            store.lastFinalized = d
            d = d.plusDays(1)
        }
        return newest
    }

    /** Consecutive good days, counting back from the most recent finished day. */
    fun currentStreak(history: List<DayRecord>): Int {
        var streak = 0
        var expected: LocalDate? = null
        for (r in history.sortedByDescending { it.date }) {
            val date = LocalDate.parse(r.date)
            if (expected != null && date != expected) break
            if (r.pointsLeft < GOOD_DAY) break
            streak++
            expected = date.minusDays(1)
        }
        return streak
    }

    fun bestStreak(history: List<DayRecord>): Int {
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (r in history.sortedBy { it.date }) {
            val date = LocalDate.parse(r.date)
            run = if (r.pointsLeft < GOOD_DAY) 0
            else if (prev != null && date == prev.plusDays(1)) run + 1
            else 1
            best = maxOf(best, run)
            prev = date
        }
        return best
    }

    fun lifetimePoints(history: List<DayRecord>): Int = history.sumOf { it.pointsLeft }

    fun level(history: List<DayRecord>): Int = lifetimePoints(history) / POINTS_PER_LEVEL + 1

    fun badges(history: List<DayRecord>, redemptions: List<Redemption>): List<Badge> {
        val best = bestStreak(history)
        val life = lifetimePoints(history)
        val top = history.maxOfOrNull { it.pointsLeft } ?: 0
        return listOf(
            Badge("🌱", "First day", "Finish your first day", history.isNotEmpty()),
            Badge("👍", "Good day", "Keep $GOOD_DAY+ points in a day", top >= GOOD_DAY),
            Badge("💎", "Nearly untouched", "Keep 900+ points in a day", top >= 900),
            Badge("🔥", "3-day streak", "3 good days in a row", best >= 3),
            Badge("⚡", "Week streak", "7 good days in a row", best >= 7),
            Badge("🏆", "Month streak", "30 good days in a row", best >= 30),
            Badge("💰", "Saver", "Earn 5,000 points in total", life >= 5_000),
            Badge("🏦", "Big saver", "Earn 25,000 points in total", life >= 25_000),
            Badge("🎁", "Treat yourself", "Redeem your first reward", redemptions.isNotEmpty()),
        )
    }
}
