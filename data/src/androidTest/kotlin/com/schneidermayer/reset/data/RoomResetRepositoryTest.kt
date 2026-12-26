package com.schneidermayer.reset.data

import androidx.test.platform.app.InstrumentationRegistry
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.MilestoneDraft
import com.schneidermayer.reset.domain.TrackerDraft
import com.schneidermayer.reset.domain.progress
import java.io.File
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RoomResetRepositoryTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val databaseName = "reset-test-${UUID.randomUUID()}.db"
    private val start = Instant.parse("2026-01-01T12:00:00Z")
    private val now = start.plusSeconds(14_400)

    @After
    fun removeTestDatabase() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun firstLaunchEmitsEmptyDashboardWithSecureDeletionEnabled() = runBlocking {
        withDatabase { db ->
            val records = withTimeout(5_000) { RoomResetRepository(db).records.first() }
            assertTrue(records.isEmpty())
            val writer = db.openHelper.writableDatabase
            writer.beginTransaction()
            try {
                writer.query("PRAGMA secure_delete").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(1, it.getInt(0))
                }
            } finally {
                writer.endTransaction()
            }
        }
    }

    @Test
    fun backdatedResetAndArchivePreserveIndependentHistoriesAcrossReopen() = runBlocking {
        val ids = withDatabase { db ->
            val repo = RoomResetRepository(db)
            val ids = List(4) { index ->
                repo.create(draft("Tracker $index", start.plusSeconds(index * 600L)), now)
            }
            val resetAt = start.plusSeconds(1_800)
            repo.reset(ids[1], resetAt, "Reassess the routine", now)
            repo.setArchived(ids[1], true, now)
            repo.reorder(listOf(ids[3], ids[0], ids[2]))
            ids
        }

        withDatabase { db ->
            val repo = RoomResetRepository(db)
            val all = repo.snapshot()
            assertEquals(listOf(ids[3], ids[0], ids[2], ids[1]), all.map { it.tracker.id })
            val archived = all.last()
            assertEquals(now, archived.tracker.archivedAt)
            assertEquals(2, archived.sessions.size)
            assertEquals("Reassess the routine", archived.sessions.first().note)
            assertEquals(start.plusSeconds(1_800), archived.activeSession?.startedAt)
            assertEquals(start, all.single { it.tracker.id == ids[0] }.activeSession?.startedAt)
            assertEquals(start.plusSeconds(1_200), all.single { it.tracker.id == ids[2] }.activeSession?.startedAt)
            repo.setArchived(ids[1], false, now)
            val restored = repo.snapshot().last()
            assertEquals(archived.sessions, restored.sessions)
            assertEquals(null, restored.tracker.archivedAt)
        }
    }

    @Test
    fun rejectedEditsAndInvalidBackupsPreserveTheCurrentSnapshot() = runBlocking {
        withDatabase { db ->
            val repo = RoomResetRepository(db)
            val dailyLostTime = Duration.ofMinutes(35).plusNanos(1)
            val id = repo.create(draft("Caffeine").copy(dailyLostTime = dailyLostTime), now)
            repo.reset(id, start.plusSeconds(300), "Prior phase", now)
            val before = repo.snapshot()
            assertEquals(dailyLostTime, before.single().tracker.dailyLostTime)

            assertRejected { repo.update(id, draft("An overlapping edit"), now) }
            assertRejected { repo.importJson("""{"version":99,"trackers":[]}""") }
            assertEquals(before, repo.snapshot())

            val backup = repo.exportJson()
            repo.deleteAll()
            assertTrue(repo.snapshot().isEmpty())
            repo.importJson(backup)
            assertEquals(before, repo.snapshot())
        }
    }

    @Test
    fun rejectedRestartsAndTargetsPreserveTheCurrentSnapshot() = runBlocking {
        withDatabase { db ->
            val repo = RoomResetRepository(db)
            val id = repo.create(draft("Caffeine"), now)
            val scheduledAt = now.plusSeconds(86_400)
            val scheduled = repo.create(draft("Scheduled", scheduledAt), now)
            val before = repo.snapshot()

            val rejected = listOf<suspend () -> Unit>(
                { repo.reset(id, start, null, now) },
                { repo.reset(id, now.plusMillis(1), null, now) },
                { repo.reset(scheduled, now, null, now) },
                { repo.reset(scheduled, scheduledAt.plusSeconds(60), null, now) },
                { repo.update(id, draft("Caffeine").copy(targetAt = start), now) },
                { repo.update(id, draft("Caffeine").copy(targetAt = start.minusSeconds(60)), now) },
            )
            for (action in rejected) {
                assertRejected(action)
                assertEquals(before, repo.snapshot())
            }
        }
    }

    @Test
    fun restoringBackupReplacesExistingTrackersSessionsAndJournalAcrossReopen() = runBlocking {
        val saved = withDatabase { db ->
            val repo = RoomResetRepository(db)
            val caffeine = repo.create(draft("Caffeine"), now)
            val archived = repo.create(draft("Evening gaming"), now)
            repo.reset(caffeine, start.plusSeconds(600), "First session", now)
            repo.addJournalEntry(caffeine, "An entry in the backup", now)
            repo.setArchived(archived, true, now)
            val backup = repo.exportJson()
            val expected = repo.snapshot()

            val added = repo.create(draft("Created after the backup"), now)
            repo.addJournalEntry(added, "Entry from the replaced tracker", now)
            repo.addJournalEntry(caffeine, "Entry added after the backup", now)
            repo.reset(caffeine, start.plusSeconds(1_200), "Session added after the backup", now)

            repo.importJson(backup)
            assertEquals(expected, repo.snapshot())
            expected
        }

        withDatabase { db ->
            assertEquals(saved, RoomResetRepository(db).snapshot())
        }
    }

    @Test
    fun migratingAnExistingDatabaseKeepsTrackersAndSessions() = runBlocking {
        val id = UUID.randomUUID()
        val sessionId = UUID.randomUUID()
        val startMillis = start.toEpochMilli()
        val schema = instrumentation.context.assets.open("${ResetDatabase::class.java.name}/1.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        context.openOrCreateDatabase(databaseName, 0, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val table = entities.getJSONObject(index)
                val tableName = table.getString("tableName")
                db.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", tableName))
                val indices = table.optJSONArray("indices") ?: continue
                for (indexEntry in 0 until indices.length()) {
                    val sql = indices.getJSONObject(indexEntry).getString("createSql")
                    db.execSQL(sql.replace("\${TABLE_NAME}", tableName))
                }
            }
            val setupQueries = schema.getJSONArray("setupQueries")
            for (index in 0 until setupQueries.length()) db.execSQL(setupQueries.getString(index))
            db.execSQL(
                "INSERT INTO trackers (id, name, category, icon, color, createdAt, dailyCost, currency, sortOrder) " +
                    "VALUES (?, 'Existing habit', 'CUSTOM', 'spark', '#886EFA', ?, '4.50', 'CHF', 0)",
                arrayOf<Any>(id.toString(), startMillis),
            )
            db.execSQL(
                "INSERT INTO sessions (id, trackerId, startedAt) VALUES (?, ?, ?)",
                arrayOf<Any>(sessionId.toString(), id.toString(), startMillis),
            )
            db.version = schema.getInt("version")
        }

        withDatabase { db ->
            val repo = RoomResetRepository(db)
            val migrated = repo.snapshot().single()
            assertEquals(id, migrated.tracker.id)
            assertEquals(BigDecimal("4.50"), migrated.tracker.dailyCost)
            assertEquals(null, migrated.tracker.dailyLostTime)
            assertEquals(sessionId, migrated.activeSession?.id)

            val dailyLostTime = Duration.ofMinutes(35)
            repo.update(id, draft("Existing habit").copy(dailyLostTime = dailyLostTime), now)
            assertEquals(dailyLostTime, repo.snapshot().single().tracker.dailyLostTime)
        }
    }

    @Test
    fun scheduledStartPersistsAndDeletingTheTrackerCascades() = runBlocking {
        val scheduledAt = now.plusSeconds(86_400)
        val editedStart = scheduledAt.plusSeconds(3_600)
        val ids = withDatabase { db ->
            val repo = RoomResetRepository(db)
            val scheduled = draft("Scheduled", scheduledAt).copy(milestones = listOf(MilestoneDraft(3_600, "First hour")))
            val id = repo.create(scheduled, now)
            val other = repo.create(draft("Keep"), now)
            repo.update(id, scheduled.copy(startedAt = editedStart), now)
            repo.addJournalEntry(id, "Planning note", now)
            id to other
        }

        withDatabase { db ->
            val (id, other) = ids
            val repo = RoomResetRepository(db)
            val scheduled = repo.snapshot().first { it.tracker.id == id }
            assertEquals(editedStart, scheduled.activeSession?.startedAt)
            assertEquals(0L, scheduled.progress(now).elapsedSeconds)
            assertEquals(60L, scheduled.progress(editedStart.plusSeconds(60)).elapsedSeconds)

            repo.deleteTracker(id)
            assertEquals(listOf(other), repo.snapshot().map { it.tracker.id })
            for (table in listOf("sessions", "milestones", "journal")) {
                db.openHelper.readableDatabase.query(
                    "SELECT COUNT(*) FROM $table WHERE trackerId = ?",
                    arrayOf(id.toString()),
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            }
        }
        withDatabase { db ->
            assertEquals(listOf(ids.second), RoomResetRepository(db).snapshot().map { it.tracker.id })
        }
    }

    @Test
    fun bulkDeletionRemovesPersonalContentFromDatabaseAndWal() = runBlocking {
        val marker = "personal-note-${UUID.randomUUID()}"
        val main = context.getDatabasePath(databaseName)
        val wal = File(main.path + "-wal")
        withDatabase { db ->
            val repo = RoomResetRepository(db)
            val id = repo.create(draft(marker), now)
            repo.addJournalEntry(id, marker, now)
            assertTrue(listOf(main, wal).any { it.exists() && marker in it.readText() })

            repo.deleteAll()
            assertTrue(repo.snapshot().isEmpty())
            assertFalse(listOf(main, wal).any { it.exists() && marker in it.readText() })
        }
        withDatabase { db ->
            assertTrue(RoomResetRepository(db).snapshot().isEmpty())
        }
    }

    private suspend fun assertRejected(action: suspend () -> Unit) {
        try {
            action()
        } catch (_: IllegalArgumentException) {
            return
        }
        fail("The change was accepted")
    }

    private inline fun <T> withDatabase(block: (ResetDatabase) -> T): T {
        val database = ResetDatabase.open(context, databaseName)
        return try {
            block(database)
        } finally {
            database.close()
        }
    }

    private fun draft(name: String, startedAt: Instant = start) = TrackerDraft(
        name = name,
        category = Category.CUSTOM,
        icon = "spark",
        color = "#886EFA",
        startedAt = startedAt,
    )
}
