package com.schneidermayer.reset.domain

import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.Flow

interface ResetRepository {
    val records: Flow<List<TrackerRecord>>

    suspend fun snapshot(): List<TrackerRecord>
    suspend fun create(draft: TrackerDraft, now: Instant = Instant.now()): UUID
    suspend fun update(id: UUID, draft: TrackerDraft, now: Instant = Instant.now())
    suspend fun reset(id: UUID, startedAt: Instant, note: String?, now: Instant = Instant.now())
    suspend fun setArchived(id: UUID, archived: Boolean, now: Instant = Instant.now())
    suspend fun deleteTracker(id: UUID)
    suspend fun reorder(activeIds: List<UUID>)
    suspend fun addJournalEntry(trackerId: UUID, content: String, now: Instant = Instant.now())
    suspend fun deleteJournalEntry(id: UUID)
    suspend fun deleteAll()
    suspend fun exportJson(): String
    suspend fun importJson(json: String)
    suspend fun exportCsv(): String
}
