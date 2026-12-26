package com.schneidermayer.reset.domain

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The numbered vectors are shared with the iOS rule set and must stay identical on both platforms. */
class CompanionTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val now = Instant.parse("2026-03-10T12:00:00Z")
    private val halfDay = 12 * SECONDS_PER_HOUR
    private val twoWeeks = 14 * SECONDS_PER_DAY

    @Test
    fun vector01_dashboardWithoutRecordsGreets() {
        val cue = dashboardCue(emptyList(), now, utc)

        assertEquals(CompanionCue(CueKind.HELLO, RiloMood.CALM, CueLine.HELLO), cue)
    }

    @Test
    fun vector02_scheduledStartIsSleepy() {
        val cue = record(started = hours(-2)).companionCue(now, utc)

        assertCue(cue, CueKind.SCHEDULED, RiloMood.SLEEPY, CueLine.SCHEDULED)
    }

    @Test
    fun vector03_firstHoursAreCalm() {
        val cue = record(started = minutes(30)).companionCue(now, utc)

        assertCue(cue, CueKind.FIRST, RiloMood.CALM, CueLine.FIRST)
    }

    @Test
    fun vector04_closeToTheFirstMilestoneIsEager() {
        val cue = record(started = minutes(11 * 60 + 20)).companionCue(now, utc)

        assertCue(cue, CueKind.CLOSE, RiloMood.EAGER, CueLine.CLOSE)
        assertEquals(halfDay, cue.milestone?.durationSeconds)
    }

    @Test
    fun vector05_freshMilestoneCelebratesInFull() {
        val record = record(started = minutes(12 * 60 + 10))
        val cue = record.companionCue(now, utc, celebratedSeconds = 0)

        assertCue(cue, CueKind.REACHED, RiloMood.PROUD, CueLine.REACHED, Celebration.FULL)
        assertEquals(halfDay, cue.milestone?.durationSeconds)
        assertEquals(record.tracker.id, cue.trackerId)
        assertEquals(record.activeSession?.id, cue.sessionId)
    }

    @Test
    fun vector06_celebratedMilestoneStaysProudWithoutCelebration() {
        val cue = record(started = minutes(12 * 60 + 10)).companionCue(now, utc, celebratedSeconds = halfDay)

        assertCue(cue, CueKind.REACHED, RiloMood.PROUD, CueLine.REACHED, Celebration.NONE)
    }

    @Test
    fun vector07_celebratedMilestoneFadesToSteadyAfterItsWindow() {
        val cue = record(started = hours(16)).companionCue(now, utc, celebratedSeconds = halfDay)

        assertCue(cue, CueKind.STEADY, RiloMood.CALM, CueLine.STEADY_3)
    }

    @Test
    fun vector08_uncelebratedMilestoneStillCelebratesWithinADay() {
        val cue = record(started = hours(16)).companionCue(now, utc, celebratedSeconds = 0)

        assertCue(cue, CueKind.REACHED, RiloMood.PROUD, CueLine.REACHED, Celebration.FULL)
        assertEquals(halfDay, cue.milestone?.durationSeconds)
    }

    @Test
    fun vector09_freshRestartShowsTheTotalThatStays() {
        val cue = record(started = hours(3), endedSeconds = listOf(10 * SECONDS_PER_DAY)).companionCue(now, utc)

        assertCue(cue, CueKind.RESTART_FRESH, RiloMood.TENDER, CueLine.RESTART_TOTAL)
        assertEquals(874_800L, cue.seconds)
    }

    @Test
    fun vector10_freshRestartWithLittleHistoryHasNoTotal() {
        val cue = record(started = hours(3), endedSeconds = listOf(5 * SECONDS_PER_HOUR)).companionCue(now, utc)

        assertCue(cue, CueKind.RESTART_FRESH, RiloMood.TENDER, CueLine.RESTART)
        assertNull(cue.seconds)
    }

    @Test
    fun vector11_milestoneSoonAfterARestartCelebratesQuietly() {
        val cue = record(started = hours(25), endedSeconds = listOf(10 * SECONDS_PER_DAY))
            .companionCue(now, utc, celebratedSeconds = halfDay)

        assertCue(cue, CueKind.REACHED, RiloMood.PROUD, CueLine.REACHED, Celebration.QUIET)
        assertEquals(SECONDS_PER_DAY, cue.milestone?.durationSeconds)
    }

    @Test
    fun vector12_passingThePreviousLongestPeriodIsARecord() {
        val cue = record(started = hours(53), endedSeconds = listOf(2 * SECONDS_PER_DAY))
            .companionCue(now, utc, celebratedSeconds = SECONDS_PER_DAY)

        assertCue(cue, CueKind.RECORD, RiloMood.PROUD, CueLine.RECORD)
    }

    @Test
    fun vector13_earlyAlcoholMilestoneIsSilentAndQuiet() {
        val cue = record(started = minutes(12 * 60 + 10), category = Category.ALCOHOL).companionCue(now, utc, celebratedSeconds = 0)

        assertCue(cue, CueKind.REACHED, RiloMood.PROUD, null, Celebration.QUIET)
        assertEquals(halfDay, cue.milestone?.durationSeconds)
    }

    @Test
    fun vector14_earlyAlcoholPeriodIsSilent() {
        val cue = record(started = minutes(30), category = Category.ALCOHOL).companionCue(now, utc)

        assertCue(cue, CueKind.FIRST, RiloMood.CALM, null)
    }

    @Test
    fun vector15_reachedGoalIsProud() {
        val cue = record(started = hours(20 * 24), targetAt = now.minusSeconds(SECONDS_PER_HOUR))
            .companionCue(now, utc, celebratedSeconds = twoWeeks)

        assertCue(cue, CueKind.GOAL, RiloMood.PROUD, CueLine.GOAL)
    }

    @Test
    fun vector16_nightIsSleepy() {
        val night = Instant.parse("2026-03-10T02:00:00Z")
        val cue = record(started = hours(20 * 24), at = night).companionCue(night, utc, celebratedSeconds = twoWeeks)

        assertCue(cue, CueKind.NIGHT, RiloMood.SLEEPY, CueLine.NIGHT)
    }

    @Test
    fun vector17_recentRestartStaysTender() {
        val cue = record(started = hours(50), endedSeconds = listOf(10 * SECONDS_PER_DAY))
            .companionCue(now, utc, celebratedSeconds = SECONDS_PER_DAY)

        assertCue(cue, CueKind.RESTART_RECENT, RiloMood.TENDER, CueLine.RESTART)
    }

    @Test
    fun vector18_dashboardPutsAFreshRestartBeforeAnotherTrackersMilestone() {
        val reached = record(started = minutes(12 * 60 + 10))
        val restarted = record(started = hours(3), endedSeconds = listOf(10 * SECONDS_PER_DAY))

        val cue = dashboardCue(listOf(reached, restarted), now, utc)

        assertCue(cue, CueKind.RESTART_FRESH, RiloMood.TENDER, CueLine.RESTART_TOTAL)
        assertEquals(restarted.tracker.id, cue.trackerId)
        assertEquals(874_800L, cue.seconds)
    }

    @Test
    fun vector19_settlingStoresOldAndOutrankedMilestonesButNotAFreshOne() {
        val old = record(started = hours(20 * 24))
        val restarted = record(started = hours(13), endedSeconds = listOf(SECONDS_PER_DAY))
        val fresh = record(started = minutes(12 * 60 + 10))

        val settled = settledCelebrations(listOf(old, restarted, fresh), now, emptyMap())

        assertEquals(
            mapOf(old.activeSession!!.id to twoWeeks, restarted.activeSession!!.id to halfDay),
            settled,
        )
    }

    @Test
    fun settlingKeepsTheHighestValueAndDropsSessionsThatNoLongerRun() {
        val running = record(started = hours(16))
        val scheduled = record(started = hours(-2))
        val session = running.activeSession!!.id
        val stale = UUID.randomUUID()

        assertEquals(
            mapOf(session to halfDay),
            settledCelebrations(listOf(running, scheduled), now, mapOf(session to halfDay, stale to twoWeeks)),
        )
        // Never above what is reached now: sixteen hours in, that is the twelve-hour milestone.
        assertEquals(
            mapOf(session to halfDay),
            settledCelebrations(listOf(running), now, mapOf(session to twoWeeks)),
        )
        assertEquals(emptyMap<UUID, Long>(), settledCelebrations(listOf(running), now, emptyMap()))
        assertEquals(
            emptyMap<UUID, Long>(),
            settledCelebrations(listOf(scheduled), now, mapOf(scheduled.activeSession!!.id to halfDay)),
        )
    }

    @Test
    fun settlingAfterTheStartMovedForwardLetsLaterMilestonesCelebrateAgain() {
        val week = 7 * SECONDS_PER_DAY
        // Ten days in with one week celebrated, then the start is corrected to a day ago. The session keeps its id.
        val corrected = record(started = hours(24))
        val session = corrected.activeSession!!.id

        val settled = settledCelebrations(listOf(corrected), now, mapOf(session to week))

        assertEquals(mapOf(session to SECONDS_PER_DAY), settled)
        val later = now.plus(hours(48)).plus(minutes(10))
        val cue = corrected.companionCue(later, utc, celebratedSeconds = settled.getValue(session))
        assertCue(cue, CueKind.REACHED, RiloMood.PROUD, CueLine.REACHED, Celebration.FULL)
        assertEquals(3 * SECONDS_PER_DAY, cue.milestone?.durationSeconds)
    }

    @Test
    fun dashboardKeepsDashboardOrderOnTiesAndSkipsArchivedTrackers() {
        val first = record(started = hours(16), sortOrder = 0)
        val second = record(started = hours(17), sortOrder = 1)
        val celebrated = mapOf(first.activeSession!!.id to halfDay, second.activeSession!!.id to halfDay)

        val tie = dashboardCue(listOf(first, second), now, utc, celebrated)
        assertEquals(CueKind.STEADY, tie.kind)
        assertEquals(first.tracker.id, tie.trackerId)

        val uncelebrated = dashboardCue(listOf(first, second), now, utc, celebrated - second.activeSession!!.id)
        assertEquals(CueKind.REACHED, uncelebrated.kind)
        assertEquals(second.tracker.id, uncelebrated.trackerId)

        val archived = first.copy(tracker = first.tracker.copy(archivedAt = now))
        assertEquals(CueKind.HELLO, dashboardCue(listOf(archived), now, utc).kind)
    }

    @Test
    fun closeWindowIsATenthOfTheStepBetweenOneHourAndOneDay() {
        // 14 to 30 days: a tenth is 1.6 days, capped at one day.
        assertEquals(CueKind.STEADY, record(started = hours(29 * 24 - 1)).companionCue(now, utc, twoWeeks).kind)
        assertEquals(CueKind.CLOSE, record(started = hours(29 * 24)).companionCue(now, utc, twoWeeks).kind)
        // 12 to 24 hours: a tenth is 72 minutes.
        assertEquals(CueKind.CLOSE, record(started = minutes(24 * 60 - 72)).companionCue(now, utc, halfDay).kind)
        assertFalse(record(started = minutes(24 * 60 - 73)).companionCue(now, utc, halfDay).kind == CueKind.CLOSE)
    }

    @Test
    fun alcoholIsNeverEagerOrTalkativeBeforeSeventyTwoHours() {
        val early = record(started = minutes(71 * 60 + 30), category = Category.ALCOHOL).companionCue(now, utc, SECONDS_PER_DAY)
        assertCue(early, CueKind.CLOSE, RiloMood.CALM, null)

        val later = record(started = hours(73), category = Category.ALCOHOL).companionCue(now, utc, 0)
        assertCue(later, CueKind.REACHED, RiloMood.PROUD, CueLine.REACHED, Celebration.FULL)
    }

    @Test
    fun steadyLineRotatesWithTheLocalDate() {
        val evening = Instant.parse("2026-03-10T20:00:00Z")
        val record = record(started = hours(16), at = evening)
        fun line(zone: ZoneId) = record.companionCue(evening, zone, halfDay).line

        assertEquals(CueLine.STEADY_3, line(utc))
        // 20:00 UTC on 10 March is 05:00 on 11 March in Tokyo: the next line, and no longer night.
        assertEquals(CueLine.STEADY_1, line(ZoneId.of("Asia/Tokyo")))
    }

    @Test
    fun recentMilestoneCoversTheDayAfterItWasReached() {
        assertNull(record(started = hours(11)).recentMilestone(now))
        assertEquals(halfDay, record(started = hours(12)).recentMilestone(now)?.durationSeconds)
        assertEquals(SECONDS_PER_DAY, record(started = hours(47)).recentMilestone(now)?.durationSeconds)
        assertNull(record(started = hours(48)).recentMilestone(now))
        assertEquals(SECONDS_PER_DAY, record(started = hours(48)).recentMilestone(now, 2 * SECONDS_PER_DAY)?.durationSeconds)
        assertNull(record(started = hours(-2)).recentMilestone(now))
    }

    private fun assertCue(
        cue: CompanionCue,
        kind: CueKind,
        mood: RiloMood,
        line: CueLine?,
        celebration: Celebration = Celebration.NONE,
    ) {
        assertEquals(kind, cue.kind)
        assertEquals(mood, cue.mood)
        assertEquals(line, cue.line)
        assertEquals(celebration, cue.celebration)
    }

    private fun hours(count: Int): Duration = Duration.ofHours(count.toLong())

    private fun minutes(count: Int): Duration = Duration.ofMinutes(count.toLong())

    /** A tracker whose running period began [started] before [at], after back-to-back ended periods of [endedSeconds]. */
    private fun record(
        started: Duration,
        endedSeconds: List<Long> = emptyList(),
        category: Category = Category.NICOTINE,
        targetAt: Instant? = null,
        at: Instant = now,
        sortOrder: Int = 0,
    ): TrackerRecord {
        val id = UUID.randomUUID()
        val start = at.minus(started)
        val first = start.minusSeconds(endedSeconds.sum())
        var cursor = first
        val ended = endedSeconds.map { seconds ->
            AbstinenceSession(UUID.randomUUID(), id, cursor, cursor.plusSeconds(seconds)).also { cursor = it.endedAt!! }
        }
        return TrackerRecord(
            tracker = Tracker(
                id = id,
                name = "Tracker",
                category = category,
                icon = "custom",
                color = "#087A68",
                createdAt = first,
                targetAt = targetAt,
                sortOrder = sortOrder,
            ),
            sessions = ended + AbstinenceSession(UUID.randomUUID(), id, start),
            milestones = defaultMilestoneSeconds.map { Milestone(UUID.randomUUID(), id, it, "") },
        )
    }
}
