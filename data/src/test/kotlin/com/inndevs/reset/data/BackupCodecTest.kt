package com.inndevs.reset.data

import com.inndevs.reset.domain.AbstinenceSession
import com.inndevs.reset.domain.Category
import com.inndevs.reset.domain.JournalEntry
import com.inndevs.reset.domain.Milestone
import com.inndevs.reset.domain.Tracker
import com.inndevs.reset.domain.TrackerRecord
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private val start = Instant.parse("2026-10-25T00:30:00.123Z")
    private val boundary = Instant.parse("2026-10-25T01:30:00.123Z")
    private val tracker = Tracker(
        id = UUID.randomUUID(),
        name = "=Zucker, \"Kaffee\"",
        category = Category.CUSTOM,
        icon = "sun",
        color = "#886EFA",
        createdAt = boundary,
        targetAt = start,
        dailyConsumption = 2.5,
        consumptionUnit = "Stück",
        dailyCost = BigDecimal("1.20"),
        currency = "EUR",
        sortOrder = 0,
        archivedAt = boundary,
        dailyLostTime = Duration.ofMinutes(45).plusMillis(500),
    )
    private val record = TrackerRecord(
        tracker,
        listOf(
            AbstinenceSession(UUID.randomUUID(), tracker.id, start, boundary, "Erste Zeile\nZweite Zeile"),
            AbstinenceSession(UUID.randomUUID(), tracker.id, boundary),
        ),
        listOf(Milestone(UUID.randomUUID(), tracker.id, 3_600, "")),
        listOf(JournalEntry(UUID.randomUUID(), tracker.id, boundary, "Eintrag")),
    )

    @Test
    fun backupRoundTripsEveryFieldIncludingMillisecondPrecision() {
        assertEquals(listOf(record), BackupCodec.decode(BackupCodec.encode(listOf(record))))
    }

    @Test
    fun sharedBackupFixturePreservesTheWireFormat() {
        val fixture = checkNotNull(javaClass.getResourceAsStream("/backup-v1.json"))
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

        val imported = BackupCodec.decode(fixture)
        val tracker = imported.single()
        assertEquals(Category.CUSTOM, tracker.tracker.category)
        assertEquals(BigDecimal("1.20"), tracker.tracker.dailyCost)
        assertEquals(Duration.ofMinutes(45).plusMillis(500), tracker.tracker.dailyLostTime)
        assertEquals("Erste Zeile\nZweite Zeile", tracker.sessions.first().note)
        assertEquals(boundary, tracker.activeSession?.startedAt)
        assertEquals("Eintrag", tracker.journalEntries.single().content)
        assertEquals(Json.parseToJsonElement(fixture), Json.parseToJsonElement(BackupCodec.encode(imported)))
    }

    @Test
    fun existingBackupsWithoutDailyLostTimeStillImport() {
        val legacy = record.copy(tracker = tracker.copy(dailyLostTime = null))
        val backup = BackupCodec.encode(listOf(legacy))

        assertTrue("dailyLostTime" !in backup)
        assertEquals(listOf(legacy), BackupCodec.decode(backup))
    }

    @Test
    fun backupsRejectDailyLostTimeOutsideAWholeDay() {
        for (invalid in listOf(Duration.ofNanos(-1), Duration.ofDays(1).plusNanos(1))) {
            val snapshot = record.copy(tracker = tracker.copy(dailyLostTime = invalid))
            assertThrows(IllegalArgumentException::class.java) {
                BackupCodec.decode(BackupCodec.encode(listOf(snapshot)))
            }
        }
    }

    @Test
    fun unknownBackupVersionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode("""{"version":2,"trackers":[]}""")
        }
    }

    @Test
    fun overlappingSessionsAreRejected() {
        val overlapping = record.copy(sessions = record.sessions.dropLast(1) +
            record.sessions.last().copy(startedAt = boundary.minusMillis(1)))

        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(listOf(overlapping)))
        }
    }

    @Test
    fun duplicateOrForeignRowsAreRejected() {
        val foreign = record.copy(milestones = listOf(record.milestones.single().copy(trackerId = UUID.randomUUID())))

        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(listOf(foreign)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(listOf(record, record)))
        }
    }

    @Test
    fun backupsRejectDatesAndMilestonesBeyondTheEditorRange() {
        val extremeDates = record.copy(tracker = tracker.copy(createdAt = Instant.MAX))
        val extremeMilestone = record.copy(milestones = listOf(record.milestones.single().copy(durationSeconds = Long.MAX_VALUE)))

        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(listOf(extremeDates)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(listOf(extremeMilestone)))
        }
    }

    @Test
    fun csvPreservesQuotesAndNewlinesAndEscapesFormulaLikeText() {
        val csv = encodeSessionCsv(listOf(record))

        assertTrue(csv.contains("\"'=Zucker, \"\"Kaffee\"\"\",\"CUSTOM\""))
        assertTrue(csv.contains("\"Erste Zeile\nZweite Zeile\""))
    }
}
