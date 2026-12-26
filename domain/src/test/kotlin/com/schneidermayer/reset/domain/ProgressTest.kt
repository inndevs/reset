package com.schneidermayer.reset.domain

import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressTest {
    private val start = Instant.parse("2026-03-27T12:00:00Z")
    private val tracker = Tracker(
        id = UUID.randomUUID(),
        name = "Coffee",
        category = Category.CAFFEINE,
        icon = "coffee",
        color = "#886EFA",
        createdAt = start,
        targetAt = start.plusSeconds(4 * SECONDS_PER_DAY),
        dailyConsumption = 4.0,
        consumptionUnit = "cups",
        dailyCost = BigDecimal("2.30"),
        currency = "EUR",
        sortOrder = 0,
        dailyLostTime = Duration.ofMinutes(90),
    )

    @Test
    fun milestoneProgressUsesIntervalsAndCountsAnExactBoundaryAsReached() {
        val first = Milestone(UUID.randomUUID(), tracker.id, 3_600, "")
        val second = Milestone(UUID.randomUUID(), tracker.id, 7_200, "")
        val snapshot = TrackerRecord(tracker, listOf(session(start)), listOf(second, first))

        val scheduled = snapshot.progress(start.minusSeconds(7_200))
        assertEquals(0L, scheduled.elapsedSeconds)
        assertEquals(10_800L, scheduled.remainingSeconds(first.durationSeconds))

        val atBoundary = snapshot.progress(start.plusSeconds(3_600))
        assertEquals(second, atBoundary.nextMilestone)
        assertEquals(0f, atBoundary.milestoneFraction, 0f)

        val midway = snapshot.progress(start.plusSeconds(5_400))
        assertEquals(5_400, midway.elapsedSeconds)
        assertEquals(0.5f, midway.milestoneFraction, 0f)

        val finished = snapshot.progress(start.plusSeconds(7_200))
        assertNull(finished.nextMilestone)
        assertEquals(1f, finished.milestoneFraction, 0f)
    }

    @Test
    fun goalAndEstimatesUseTheSameElapsedTime() {
        val progress = TrackerRecord(tracker, listOf(session(start)), emptyList())
            .progress(start.plusSeconds(SECONDS_PER_DAY))

        assertEquals(0.25f, progress.targetFraction!!, 0f)
        assertEquals(0, BigDecimal("2.30").compareTo(progress.savedMoney))
        assertEquals(4.0, progress.avoidedConsumption!!, 0.0)
        assertEquals(Duration.ofMinutes(90), progress.savedTime)
    }

    @Test
    fun timeSavedScalesByTheFractionOfAnAbstinentDay() {
        val snapshot = TrackerRecord(tracker, listOf(session(start)), emptyList())

        assertEquals(Duration.ofMinutes(45), snapshot.progress(start.plusSeconds(SECONDS_PER_DAY / 2)).savedTime)
        assertEquals(Duration.ofMillis(125), snapshot.progress(start.plusSeconds(2)).savedTime)
        assertNull(snapshot.copy(tracker = tracker.copy(dailyLostTime = null)).progress(start).savedTime)
    }

    @Test
    fun elapsedTimeUsesRealSecondsAcrossDaylightSavingTransition() {
        val zone = ZoneId.of("Europe/Vienna")
        val before = ZonedDateTime.of(2026, 3, 29, 1, 30, 0, 0, zone).toInstant()
        val after = ZonedDateTime.of(2026, 3, 29, 3, 30, 0, 0, zone).toInstant()
        val progress = TrackerRecord(tracker, listOf(session(before)), emptyList()).progress(after)

        assertEquals(3_600, progress.elapsedSeconds)
    }

    @Test
    fun periodClipsHistoryAndUsesOnlyDocumentedTimeAsRateDenominator() {
        val now = start.plusSeconds(10 * SECONDS_PER_DAY)
        val snapshot = TrackerRecord(
            tracker,
            listOf(
                session(start, start.plusSeconds(5 * SECONDS_PER_DAY)),
                session(start.plusSeconds(6 * SECONDS_PER_DAY)),
            ),
            emptyList(),
        )

        val all = snapshot.statistics(now)
        assertEquals(4 * SECONDS_PER_DAY, all.currentSeconds)
        assertEquals(5 * SECONDS_PER_DAY, all.longestSeconds)
        assertEquals(9 * SECONDS_PER_DAY, all.totalSeconds)
        assertEquals(0.9, all.abstinenceFraction!!, 0.0)
        assertEquals(1, all.resetCount)
        assertEquals(Duration.ofMinutes(810), all.savedTime)

        val week = snapshot.statistics(now, StatisticsPeriod.WEEK, ZoneId.of("UTC"))
        assertEquals(5 * SECONDS_PER_DAY, week.longestSeconds)
        assertEquals(6 * SECONDS_PER_DAY, week.totalSeconds)
        assertEquals(6.0 / 7.0, week.abstinenceFraction!!, 0.0)
        assertEquals(1, week.resetCount)
        assertEquals(Duration.ofHours(9), week.savedTime)
    }

    @Test
    fun longestPhaseIsNeverShorterThanTheCurrentOneInAShortPeriod() {
        val now = start.plusSeconds(30 * SECONDS_PER_DAY)
        val running = TrackerRecord(tracker, listOf(session(start)), emptyList())

        val week = running.statistics(now, StatisticsPeriod.WEEK, ZoneId.of("UTC"))
        assertEquals(30 * SECONDS_PER_DAY, week.currentSeconds)
        assertEquals(week.currentSeconds, week.longestSeconds)
        assertEquals(7 * SECONDS_PER_DAY, week.totalSeconds)

        val restarted = TrackerRecord(
            tracker,
            listOf(session(start, start.plusSeconds(20 * SECONDS_PER_DAY)), session(start.plusSeconds(28 * SECONDS_PER_DAY))),
            emptyList(),
        ).statistics(now, StatisticsPeriod.WEEK, ZoneId.of("UTC"))
        assertEquals(2 * SECONDS_PER_DAY, restarted.longestSeconds)
        assertEquals(0, restarted.resetCount)
    }

    @Test
    fun periodsCutOffOnTheLocalCalendarAcrossDaylightSavingTime() {
        val zone = ZoneId.of("Europe/Vienna")
        val now = ZonedDateTime.of(2026, 3, 30, 12, 0, 0, 0, zone).toInstant()
        val record = TrackerRecord(tracker, listOf(session(ZonedDateTime.of(2024, 1, 1, 12, 0, 0, 0, zone).toInstant())), emptyList())
        fun total(period: StatisticsPeriod) = record.statistics(now, period, zone).totalSeconds

        // Clocks went forward on 29 March 2026, so a week, a month and a quarter back are each an hour short.
        assertEquals(7 * SECONDS_PER_DAY - SECONDS_PER_HOUR, total(StatisticsPeriod.WEEK))
        // One month before 30 March is 28 February.
        assertEquals(30 * SECONDS_PER_DAY - SECONDS_PER_HOUR, total(StatisticsPeriod.MONTH))
        assertEquals(90 * SECONDS_PER_DAY - SECONDS_PER_HOUR, total(StatisticsPeriod.QUARTER))
        // 30 March 2025 at noon was already summer time.
        assertEquals(365 * SECONDS_PER_DAY, total(StatisticsPeriod.YEAR))
        assertEquals(record.statistics(now).currentSeconds, total(StatisticsPeriod.ALL))
    }

    @Test
    fun aRestartExactlyAtTheStartOfThePeriodCounts() {
        val now = start.plusSeconds(10 * SECONDS_PER_DAY)
        val cutoff = start.plusSeconds(3 * SECONDS_PER_DAY)
        fun resets(endedAt: Instant) = TrackerRecord(tracker, listOf(session(start, endedAt), session(endedAt)), emptyList())
            .statistics(now, StatisticsPeriod.WEEK, ZoneId.of("UTC")).resetCount

        assertEquals(1, resets(cutoff))
        assertEquals(0, resets(cutoff.minusSeconds(1)))
    }

    @Test
    fun ribbonPlacesStretchesAndRestartsInsideTheWindow() {
        val now = start.plusSeconds(10 * SECONDS_PER_DAY)
        fun day(count: Long) = start.plusSeconds(count * SECONDS_PER_DAY)
        fun record(vararg sessions: AbstinenceSession) = TrackerRecord(tracker, sessions.toList(), emptyList())

        assertRibbon(listOf(0f to 1f), emptyList(), record(session(start)).ribbon(now))

        val once = record(session(day(6)), session(start, day(5)))
        assertRibbon(listOf(0f to 0.5f, 0.6f to 1f), listOf(0.5f), once.ribbon(now))
        assertRibbon(
            listOf(0f to 2f / 7, 3f / 7 to 1f),
            listOf(2f / 7),
            once.ribbon(now, StatisticsPeriod.WEEK, ZoneId.of("UTC")),
        )

        val twice = record(session(start, day(2)), session(day(2), day(5)), session(day(5)))
        assertRibbon(listOf(0f to 0.2f, 0.2f to 0.5f, 0.5f to 1f), listOf(0.2f, 0.5f), twice.ribbon(now))

        assertNull(record().ribbon(now))
        assertNull(record(session(start)).ribbon(start.minusSeconds(60)))
    }

    @Test
    fun nextStepIncludesTheEndOfTheDayAfterAReachedMilestone() {
        val reached = Milestone(UUID.randomUUID(), tracker.id, 7_200, "")
        val snapshot = TrackerRecord(tracker, listOf(session(start)), listOf(reached))
        val afterFirstHourOfDayTwo = SECONDS_PER_DAY + 5_400

        assertEquals(1_800L, snapshot.secondsUntilNextStep(start.plusSeconds(afterFirstHourOfDayTwo)))
        assertEquals(
            2 * SECONDS_PER_DAY - (SECONDS_PER_DAY + 7_201),
            snapshot.secondsUntilNextStep(start.plusSeconds(SECONDS_PER_DAY + 7_201)),
        )
        assertEquals(3_600L, snapshot.secondsUntilNextStep(start.plusSeconds(3_600)))
    }

    @Test
    fun aClockBeforeTheStartDoesNotProduceNegativeProgress() {
        val snapshot = TrackerRecord(tracker, listOf(session(start)), emptyList())
        val now = start.minusSeconds(1)

        assertEquals(0, snapshot.progress(now).elapsedSeconds)
        assertEquals(Duration.ZERO, snapshot.progress(now).savedTime)
        assertNull(snapshot.statistics(now).abstinenceFraction)
    }

    private fun assertRibbon(stretches: List<Pair<Float, Float>>, restarts: List<Float>, ribbon: PeriodRibbon?) {
        assertEquals(stretches.size, ribbon!!.stretches.size)
        stretches.zip(ribbon.stretches).forEach { (expected, actual) ->
            assertEquals(expected.first, actual.first, 1e-6f)
            assertEquals(expected.second, actual.second, 1e-6f)
        }
        assertEquals(restarts.size, ribbon.restarts.size)
        restarts.zip(ribbon.restarts).forEach { (expected, actual) -> assertEquals(expected, actual, 1e-6f) }
    }

    private fun session(startedAt: Instant, endedAt: Instant? = null) =
        AbstinenceSession(UUID.randomUUID(), tracker.id, startedAt, endedAt)
}
