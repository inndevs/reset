package com.schneidermayer.reset.domain

import java.time.Instant
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryTest {
    private val start = Instant.parse("2026-03-27T12:00:00Z")

    @Test
    fun everyCategoryListsItsOwnStagesInTheOrderTheyAreReached() {
        Category.entries.forEach { category ->
            val stages = recoveryStages(category)
            assertTrue("$category has no stages", stages.isNotEmpty())
            assertTrue(stages.all { it.category == category && it.afterSeconds > 0 })
            assertEquals(stages.sortedBy { it.afterSeconds }, stages)
        }
        assertEquals(RecoveryStage.entries.size, Category.entries.sumOf { recoveryStages(it).size })
    }

    @Test
    fun everySourceLinksToASecurePage() {
        assertTrue(RecoverySource.entries.all { it.url.startsWith("https://") && it.label.isNotBlank() })
    }

    @Test
    fun progressCountsAStageAsReachedAtItsExactTime() {
        val stages = recoveryStages(Category.NICOTINE)
        val first = stages.first()
        val second = stages[1]

        val before = recoveryProgress(Category.NICOTINE, first.afterSeconds - 1)
        assertEquals(0, before.reachedCount)
        assertNull(before.latest)
        assertEquals(first, before.next)

        val reached = recoveryProgress(Category.NICOTINE, first.afterSeconds)
        assertEquals(1, reached.reachedCount)
        assertEquals(first, reached.latest)
        assertEquals(second, reached.next)
        assertEquals(0f, reached.fraction, 0f)

        val done = recoveryProgress(Category.NICOTINE, stages.last().afterSeconds)
        assertEquals(stages.size, done.reachedCount)
        assertNull(done.next)
        assertEquals(1f, done.fraction, 0f)
    }

    @Test
    fun nextStepIsTheSoonestOfDayHourMilestoneAndStage() {
        val milestone = Milestone(UUID.randomUUID(), tracker.id, 2_400, "")
        val record = TrackerRecord(tracker, listOf(session(start)), listOf(milestone))

        // Half an hour in: the milestone at 40 minutes comes before the end of the first hour.
        assertEquals(600L, record.secondsUntilNextStep(start.plusSeconds(1_800)))
        // After it, the first hour of the day ends next.
        assertEquals(1_200L, record.secondsUntilNextStep(start.plusSeconds(2_400)))
        // Caffeine withdrawal can begin after 12 hours, before the day rolls over.
        assertEquals(12 * SECONDS_PER_HOUR - 3_600, record.secondsUntilNextStep(start.plusSeconds(3_600)))
        // On day two the day after the 40-minute milestone ends first, then the written-out zero hour.
        assertEquals(2_340L, record.secondsUntilNextStep(start.plusSeconds(SECONDS_PER_DAY + 60)))
        assertEquals(SECONDS_PER_HOUR - 2_400, record.secondsUntilNextStep(start.plusSeconds(SECONDS_PER_DAY + 2_400)))
        assertEquals(SECONDS_PER_DAY - 2 * SECONDS_PER_HOUR, record.secondsUntilNextStep(start.plusSeconds(SECONDS_PER_DAY * 5 + 2 * SECONDS_PER_HOUR)))
    }

    @Test
    fun nextStepWaitsForAFutureStartAndIsAbsentWithoutASession() {
        val record = TrackerRecord(tracker, listOf(session(start)), emptyList())
        assertEquals(61L, record.secondsUntilNextStep(start.minusSeconds(60)))
        assertNull(TrackerRecord(tracker, emptyList(), emptyList()).secondsUntilNextStep(start))
    }

    private val tracker = Tracker(
        id = UUID.randomUUID(),
        name = "Coffee",
        category = Category.CAFFEINE,
        icon = "coffee",
        color = "#886EFA",
        createdAt = start,
        sortOrder = 0,
    )

    private fun session(startedAt: Instant) = AbstinenceSession(UUID.randomUUID(), tracker.id, startedAt)
}
