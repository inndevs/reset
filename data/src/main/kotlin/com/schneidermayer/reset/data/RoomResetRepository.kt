package com.schneidermayer.reset.data

import androidx.room.useWriterConnection
import androidx.room.withTransaction
import com.schneidermayer.reset.domain.AbstinenceSession
import com.schneidermayer.reset.domain.JournalEntry
import com.schneidermayer.reset.domain.Milestone
import com.schneidermayer.reset.domain.ResetRepository
import com.schneidermayer.reset.domain.TrackerDraft
import com.schneidermayer.reset.domain.TrackerRecord
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomResetRepository(private val database: ResetDatabase) : ResetRepository {
    private val dao = database.dao()

    override val records: Flow<List<TrackerRecord>> = dao.observeRecords()
        .map { it.map(TrackerRelations::toDomain) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    override suspend fun snapshot(): List<TrackerRecord> = withContext(Dispatchers.Default) {
        dao.records().map(TrackerRelations::toDomain)
    }

    override suspend fun create(draft: TrackerDraft, now: Instant): UUID {
        val id = UUID.randomUUID()
        val start = draft.startedAt.toStoragePrecision()
        require(start <= now)
        draft.targetAt?.let { require(it.toStoragePrecision() > start) }
        draft.milestones.validateMilestones()

        database.withTransaction {
            val sortOrder = nextSortOrder()
            val tracker = draft.toTracker(id, now.toStoragePrecision(), sortOrder)
            dao.insertTracker(tracker.toEntity())
            dao.insertSession(AbstinenceSession(UUID.randomUUID(), id, start).toEntity())
            dao.insertMilestones(draft.milestones.map {
                Milestone(UUID.randomUUID(), id, it.durationSeconds, it.title.trim()).toEntity()
            })
        }
        return id
    }

    override suspend fun update(id: UUID, draft: TrackerDraft, now: Instant) {
        val start = draft.startedAt.toStoragePrecision()
        require(start <= now)
        draft.milestones.validateMilestones()

        database.withTransaction {
            val existing = requireRecord(id)
            val previous = existing.tracker
            val updated = draft.toTracker(id, previous.createdAt, previous.sortOrder, previous.archivedAt)
            val target = updated.targetAt
            require(target == null || target > start || target == previous.targetAt)

            val active = requireNotNull(existing.activeSession)
            val lastEnd = existing.sessions.mapNotNull { it.endedAt }.maxOrNull()
            require(lastEnd == null || start >= lastEnd)
            dao.updateTracker(updated.toEntity())
            if (active.startedAt != start) dao.updateSession(active.copy(startedAt = start).toEntity())

            val priorMilestones = existing.milestones.associateBy { it.durationSeconds }
            val milestones = draft.milestones.map {
                val milestoneId = priorMilestones[it.durationSeconds]?.id ?: UUID.randomUUID()
                Milestone(milestoneId, id, it.durationSeconds, it.title.trim())
            }.sortedBy { it.durationSeconds }
            if (milestones != existing.milestones) {
                dao.deleteMilestones(id.toString())
                dao.insertMilestones(milestones.map(Milestone::toEntity))
            }
        }
    }

    override suspend fun reset(id: UUID, startedAt: Instant, note: String?, now: Instant) {
        val start = startedAt.toStoragePrecision()
        val resetNote = note?.trim()?.takeIf(String::isNotEmpty)
        require(start <= now)
        validateNote(resetNote)
        database.withTransaction {
            val active = requireNotNull(requireRecord(id).activeSession)
            require(start > active.startedAt)
            dao.updateSession(active.copy(endedAt = start, note = resetNote ?: active.note).toEntity())
            dao.insertSession(AbstinenceSession(UUID.randomUUID(), id, start).toEntity())
        }
    }

    override suspend fun setArchived(id: UUID, archived: Boolean, now: Instant) {
        database.withTransaction {
            val tracker = requireRecord(id).tracker
            val archivedAt = when {
                archived -> tracker.archivedAt ?: now.toStoragePrecision()
                else -> null
            }
            if (tracker.archivedAt != archivedAt) dao.updateTracker(tracker.copy(archivedAt = archivedAt).toEntity())
        }
    }

    override suspend fun reorder(activeIds: List<UUID>) {
        database.withTransaction {
            val ordered = activeIds.map(UUID::toString)
            val active = ordered.toSet()
            require(ordered.size == active.size && active == dao.activeIds().toSet())
            val archived = dao.orderedIds().filterNot(active::contains)
            (ordered + archived).forEachIndexed { index, id -> dao.updateSortOrder(id, index) }
        }
    }

    override suspend fun addJournalEntry(trackerId: UUID, content: String, now: Instant) {
        val trimmed = content.trim()
        validateJournalContent(trimmed)
        dao.insertJournalEntry(JournalEntry(UUID.randomUUID(), trackerId, now.toStoragePrecision(), trimmed).toEntity())
    }

    override suspend fun deleteJournalEntry(id: UUID) {
        dao.deleteJournalEntry(id.toString())
    }

    override suspend fun deleteAll() {
        withContext(Dispatchers.IO) { database.clearAllTables() }
        // Room's FULL checkpoint and VACUUM rewrite the database. Truncate the
        // log afterward so frames written before deletion are cleared as well.
        truncateWriteAheadLog()
    }

    override suspend fun exportJson(): String = withContext(Dispatchers.Default) {
        BackupCodec.encode(snapshot())
    }

    override suspend fun importJson(json: String) {
        val imported = withContext(Dispatchers.Default) { BackupCodec.decode(json) }
        database.withTransaction {
            dao.deleteTrackers()
            dao.insertTrackers(imported.map { it.tracker.toEntity() })
            dao.insertSessions(imported.flatMap { record -> record.sessions.map(AbstinenceSession::toEntity) })
            dao.insertMilestones(imported.flatMap { record -> record.milestones.map(Milestone::toEntity) })
            dao.insertJournal(imported.flatMap { record -> record.journalEntries.map(JournalEntry::toEntity) })
        }
        truncateWriteAheadLog()
    }

    override suspend fun exportCsv(): String = withContext(Dispatchers.Default) {
        encodeSessionCsv(snapshot())
    }

    private suspend fun truncateWriteAheadLog() {
        database.useWriterConnection { writer ->
            writer.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { result ->
                check(result.step() && result.getInt(0) == 0) { "SQLite checkpoint could not finish" }
            }
        }
    }

    private suspend fun requireRecord(id: UUID): TrackerRecord =
        requireNotNull(dao.record(id.toString())).toDomain()

    private suspend fun nextSortOrder(): Int {
        val max = dao.maxSortOrder() ?: -1
        if (max < Int.MAX_VALUE) return max + 1

        val ids = dao.orderedIds()
        ids.forEachIndexed { index, id -> dao.updateSortOrder(id, index) }
        return ids.size
    }
}
