package com.screentimegame.app.data

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetRulesTest {
    private val zone = ZoneId.of("America/Chicago")
    private fun at(iso: String) = ZonedDateTime.parse("${iso}[America/Chicago]")

    @Test fun existingAllowanceRemainsTheDefaultOnEveryDay() {
        val settings = Settings(drainMinutes = 180)
        for (date in listOf("2026-11-27", "2026-11-28", "2026-11-29", "2026-11-30")) {
            assertEquals(180, settings.allowanceMinutes(LocalDate.parse(date)))
        }
    }

    @Test fun weekendAllowanceUsesTheScoredDateRatherThanTheCurrentDate() {
        val settings = Settings(drainMinutes = 180, weekendEnabled = true, weekendDrainMinutes = 360)
        assertEquals(180, settings.allowanceMinutes(LocalDate.parse("2026-11-27")))
        assertEquals(360, settings.allowanceMinutes(LocalDate.parse("2026-11-28")))
        assertEquals(360, settings.allowanceMinutes(LocalDate.parse("2026-11-29")))
        assertEquals(180, settings.allowanceMinutes(LocalDate.parse("2026-11-30")))
        val day = DayRecord("2026-11-28", 0, 0, 500, 500, emptyList())
        assertEquals(180L, TodayState(true, day, bank = 99_999, settings = settings).remainingMinutes)
    }

    @Test fun remainingTimeConvertsTheFinalBalanceAndNeverIncludesBankedPoints() {
        assertEquals(300L, remainingMinutes(1000, 300))
        assertEquals(150L, remainingMinutes(500, 300))
        assertEquals(0L, remainingMinutes(1, 300))
        assertEquals(0L, remainingMinutes(0, 300))
        assertEquals(0L, remainingMinutes(-1, 300))
        assertEquals(300L, remainingMinutes(5000, 300))
        assertEquals(1, Settings(drainMinutes = 0).allowanceMinutes(LocalDate.parse("2026-11-27")))
    }

    @Test fun disabledAndEmptyFreeWindowsHaveNoStatusOrFreeUsage() {
        val now = at("2026-11-28T12:00:00-06:00")
        assertNull(Settings().freeHoursStatus(now))
        val equal = Settings(freeEnabled = true, freeStart = 540, freeEnd = 540)
        assertNull(equal.freeHoursStatus(now))
        assertTrue(equal.freeWindowsForDay(now.toLocalDate(), zone).isEmpty())
    }

    @Test fun sameDayFreeWindowIncludesStartAndExcludesEnd() {
        val settings = Settings(freeEnabled = true)
        val before = settings.freeHoursStatus(at("2026-11-28T08:59:00-06:00"))!!
        assertFalse(before.isFree)
        assertEquals(at("2026-11-28T09:00:00-06:00"), before.nextChange)
        val start = settings.freeHoursStatus(at("2026-11-28T09:00:00-06:00"))!!
        assertTrue(start.isFree)
        assertEquals(at("2026-11-28T17:00:00-06:00"), start.nextChange)
        val end = settings.freeHoursStatus(at("2026-11-28T17:00:00-06:00"))!!
        assertFalse(end.isFree)
        assertEquals(at("2026-11-29T09:00:00-06:00"), end.nextChange)
    }

    @Test fun overnightFreeWindowHandlesBothSidesOfMidnight() {
        val settings = Settings(freeEnabled = true, freeStart = 22 * 60, freeEnd = 6 * 60)
        val evening = settings.freeHoursStatus(at("2026-11-28T23:30:00-06:00"))!!
        val morning = settings.freeHoursStatus(at("2026-11-29T05:30:00-06:00"))!!
        assertTrue(evening.isFree)
        assertTrue(morning.isFree)
        assertEquals(at("2026-11-29T06:00:00-06:00"), evening.nextChange)
        assertEquals(evening.nextChange, morning.nextChange)
        val after = settings.freeHoursStatus(at("2026-11-29T06:00:00-06:00"))!!
        assertFalse(after.isFree)
        assertEquals(at("2026-11-29T22:00:00-06:00"), after.nextChange)
        val ranges = settings.freeWindowsForDay(LocalDate.parse("2026-11-29"), zone)
        assertEquals(2, ranges.size)
        assertEquals(Duration.ofHours(8).toMillis(), ranges.sumOf { it.last - it.first })
    }

    @Test fun daylightSavingUsesLocalClockBoundariesForUsageAndStatus() {
        val day = LocalDate.parse("2026-03-08")
        val settings = Settings(freeEnabled = true, freeStart = 1 * 60, freeEnd = 4 * 60)
        val range = settings.freeWindowsForDay(day, zone).single()
        assertEquals(Duration.ofHours(2).toMillis(), range.last - range.first)
        val status = settings.freeHoursStatus(at("2026-03-08T01:30:00-06:00"))!!
        assertTrue(status.isFree)
        assertEquals(at("2026-03-08T04:00:00-05:00"), status.nextChange)
        assertEquals(range.last, status.nextChange.toInstant().toEpochMilli())

        val fallDay = LocalDate.parse("2026-11-01")
        val fallRange = settings.freeWindowsForDay(fallDay, zone).single()
        assertEquals(Duration.ofHours(4).toMillis(), fallRange.last - fallRange.first)
    }

    @Test fun aFreeWindowInsideASpringGapDoesNotAnnounceAnImpossiblePeriod() {
        val settings = Settings(freeEnabled = true, freeStart = 2 * 60 + 30, freeEnd = 3 * 60)
        val status = settings.freeHoursStatus(at("2026-03-08T03:15:00-05:00"))!!
        assertFalse(status.isFree)
        assertEquals(at("2026-03-09T02:30:00-05:00"), status.nextChange)
        assertTrue(settings.freeWindowsForDay(LocalDate.parse("2026-03-08"), zone).isEmpty())
    }

    @Test fun warningJumpsSelectOnlyTheMostUrgentEnabledThreshold() {
        val thresholds = setOf(30, 15, 5)
        assertNull(nextTimeWarning(31, thresholds, emptySet()))
        assertEquals(30, nextTimeWarning(30, thresholds, emptySet()))
        assertEquals(15, nextTimeWarning(12, thresholds, emptySet()))
        assertEquals(5, nextTimeWarning(3, thresholds, emptySet()))
        assertEquals(5, nextTimeWarning(0, thresholds, emptySet()))
        assertNull(nextTimeWarning(12, emptySet(), emptySet()))
        assertNull(nextTimeWarning(-1, thresholds, emptySet()))
    }

    @Test fun bonusesDoNotReplayLessUrgentWarnings() {
        val thresholds = setOf(30, 15, 5)
        assertNull(nextTimeWarning(28, thresholds, setOf(15)))
        assertNull(nextTimeWarning(12, thresholds, setOf(15)))
        assertEquals(5, nextTimeWarning(4, thresholds, setOf(15)))
        assertNull(nextTimeWarning(1, thresholds, setOf(5)))
    }

    @Test fun aPositiveSubMinuteBalanceStillWarnsBeforePointsRunOut() {
        val day = DayRecord("2026-11-27", 0, 0, 999, 1, emptyList())
        val state = TodayState(true, day, bank = 0)
        assertTrue(state.day.pointsLeft > 0)
        assertEquals(0L, state.remainingMinutes)
        assertEquals(5, nextTimeWarning(state.remainingMinutes, state.settings.timeWarnings, emptySet()))
    }
}
