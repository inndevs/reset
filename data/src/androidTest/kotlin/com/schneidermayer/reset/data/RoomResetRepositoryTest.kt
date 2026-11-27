package com.schneidermayer.reset.data

import androidx.test.platform.app.InstrumentationRegistry
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.TrackerDraft
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RoomResetRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "reset-test-${UUID.randomUUID()}.db"
    private val start = Instant.parse("2026-01-01T12:00:00Z")
    private val now = start.plusSeconds(14_400)

    @After
    fun removeTestDatabase() {
        context.deleteDatabase(databaseName)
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
            val id = repo.create(draft("Caffeine"), now)
            repo.reset(id, start.plusSeconds(300), "Prior phase", now)
            val before = repo.snapshot()

            try {
                repo.update(id, draft("An overlapping edit"), now)
                fail("An edit cannot overlap recorded sessions")
            } catch (_: IllegalArgumentException) {
            }
            try {
                repo.importJson("""{"version":99,"trackers":[]}""")
                fail("An unsupported backup cannot replace the database")
            } catch (_: IllegalArgumentException) {
            }
            assertEquals(before, repo.snapshot())

            val backup = repo.exportJson()
            repo.deleteAll()
            assertTrue(repo.snapshot().isEmpty())
            repo.importJson(backup)
            assertEquals(before, repo.snapshot())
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
