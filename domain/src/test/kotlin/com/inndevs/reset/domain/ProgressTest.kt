package com.inndevs.reset.domain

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
        assertEquals(4 * SECONDS_PER_DAY, week.longestSeconds)
        assertEquals(6 * SECONDS_PER_DAY, week.totalSeconds)
        assertEquals(6.0 / 7.0, week.abstinenceFraction!!, 0.0)
        assertEquals(1, week.resetCount)
        assertEquals(Duration.ofHours(9), week.savedTime)
    }

    @Test
    fun aClockBeforeTheStartDoesNotProduceNegativeProgress() {
        val snapshot = TrackerRecord(tracker, listOf(session(start)), emptyList())
        val now = start.minusSeconds(1)

        assertEquals(0, snapshot.progress(now).elapsedSeconds)
        assertEquals(Duration.ZERO, snapshot.progress(now).savedTime)
        assertNull(snapshot.statistics(now).abstinenceFraction)
    }

    private fun session(startedAt: Instant, endedAt: Instant? = null) =
        AbstinenceSession(UUID.randomUUID(), tracker.id, startedAt, endedAt)
}
