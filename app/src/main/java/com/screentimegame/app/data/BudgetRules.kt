package com.screentimegame.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** The normal-rate minutes that can spend a full day's points on the given calendar date. */
fun Settings.allowanceMinutes(date: LocalDate): Int {
    val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    return (if (weekendEnabled && weekend) weekendDrainMinutes else drainMinutes).coerceAtLeast(1)
}

/** Whole normal-rate minutes represented by a point balance; banked points are never included. */
fun remainingMinutes(points: Int, allowance: Int): Long =
    points.coerceIn(0, DAILY_POINTS).toLong() * allowance.coerceAtLeast(1) / DAILY_POINTS

data class FreeHoursStatus(val isFree: Boolean, val nextChange: ZonedDateTime)

private fun Settings.freeIntervals(
    date: LocalDate,
    zone: ZoneId,
): List<Pair<ZonedDateTime, ZonedDateTime>> {
    if (!freeEnabled || freeStart == freeEnd) return emptyList()
    val startTime = LocalTime.ofSecondOfDay(freeStart.coerceIn(0, 1439) * 60L)
    val endTime = LocalTime.ofSecondOfDay(freeEnd.coerceIn(0, 1439) * 60L)
    if (startTime == endTime) return emptyList()
    return (-1L..1L).mapNotNull { offset ->
        val startDate = date.plusDays(offset)
        val endDate = if (startTime < endTime) startDate else startDate.plusDays(1)
        val start = startDate.atTime(startTime).atZone(zone)
        val end = endDate.atTime(endTime).atZone(zone)
        // A spring-forward gap can remove a window completely.
        (start to end).takeIf { end.isAfter(start) }
    }
}

/** Active free time ends exclusively at nextChange; inactive status points to the next start. */
fun Settings.freeHoursStatus(now: ZonedDateTime): FreeHoursStatus? {
    val intervals = freeIntervals(now.toLocalDate(), now.zone)
    val active = intervals.firstOrNull { (start, end) -> !now.isBefore(start) && now.isBefore(end) }
    if (active != null) return FreeHoursStatus(true, active.second)
    val next = intervals.map { it.first }.filter { it.isAfter(now) }.minOrNull() ?: return null
    return FreeHoursStatus(false, next)
}

/** Millisecond ranges inside a local day. Range.last is the exclusive end for overlap math. */
internal fun Settings.freeWindowsForDay(date: LocalDate, zone: ZoneId): List<LongRange> {
    val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return freeIntervals(date, zone).mapNotNull { (start, end) ->
        val from = maxOf(dayStart, start.toInstant().toEpochMilli())
        val to = minOf(dayEnd, end.toInstant().toEpochMilli())
        if (from < to) from..to else null
    }
}

/** Choose the most urgent new warning, without replaying higher warnings after a bonus. */
fun nextTimeWarning(remainingMinutes: Long, thresholds: Set<Int>, notified: Set<Int>): Int? {
    if (remainingMinutes < 0) return null
    val previous = notified.filter { it > 0 }.minOrNull() ?: Int.MAX_VALUE
    return thresholds.filter { it > 0 && it >= remainingMinutes && it < previous }.minOrNull()
}
