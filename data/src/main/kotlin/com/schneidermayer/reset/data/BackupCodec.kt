package com.schneidermayer.reset.data

import com.schneidermayer.reset.domain.MilestoneDraft
import com.schneidermayer.reset.domain.TrackerRecord
import java.time.DateTimeException
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val FORMAT_VERSION = 1

@Serializable
private data class Backup(
    val version: Int,
    val trackers: List<TrackerRecord>,
)

internal object BackupCodec {
    // Optional fields are added without a version bump, so older releases must skip keys they do not know.
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun encode(records: List<TrackerRecord>): String = json.encodeToString(Backup(FORMAT_VERSION, records))

    fun decode(source: String): List<TrackerRecord> {
        val backup = try {
            json.decodeFromString<Backup>(source.removePrefix("\uFEFF"))
        } catch (e: DateTimeException) {
            throw IllegalArgumentException(e)
        }
        require(backup.version == FORMAT_VERSION)
        validateRecords(backup.trackers)
        return backup.trackers
    }

    private fun validateRecords(records: List<TrackerRecord>) {
        val trackerIds = hashSetOf<UUID>()
        val sessionIds = hashSetOf<UUID>()
        val milestoneIds = hashSetOf<UUID>()
        val journalIds = hashSetOf<UUID>()
        for ((tracker, sessions, milestones, journalEntries) in records) {
            tracker.validate()
            require(trackerIds.add(tracker.id))
            require(sessions.count { it.endedAt == null } == 1)

            var lastEnd: Instant? = null
            for ((index, session) in sessions.sortedBy { it.startedAt }.withIndex()) {
                require(session.trackerId == tracker.id && sessionIds.add(session.id))
                require(session.startedAt == session.startedAt.toStoragePrecision())
                val end = session.endedAt
                require(end == end?.toStoragePrecision())
                require(if (end == null) index == sessions.lastIndex else end > session.startedAt)
                require(lastEnd == null || session.startedAt >= lastEnd)
                validateNote(session.note)
                lastEnd = end
            }

            milestones.map { milestone ->
                require(milestone.trackerId == tracker.id && milestoneIds.add(milestone.id))
                MilestoneDraft(milestone.durationSeconds, milestone.title)
            }.validateMilestones()

            for (entry in journalEntries) {
                require(entry.trackerId == tracker.id && journalIds.add(entry.id))
                require(entry.createdAt == entry.createdAt.toStoragePrecision())
                validateJournalContent(entry.content)
            }
        }
    }
}

internal fun encodeSessionCsv(records: List<TrackerRecord>): String = buildString {
    // Excel reads a CSV without a byte order mark in the ANSI code page.
    append('\uFEFF')
    append("tracker_id,tracker_name,category,session_id,started_at,ended_at,note,archived_at\r\n")
    for ((tracker, sessions) in records) {
        for (session in sessions) {
            listOf(
                tracker.id.toString(),
                tracker.name,
                tracker.category.name,
                session.id.toString(),
                session.startedAt.toString(),
                session.endedAt?.toString().orEmpty(),
                session.note.orEmpty(),
                tracker.archivedAt?.toString().orEmpty(),
            ).joinTo(this, separator = ",", transform = String::csvCell)
            append("\r\n")
        }
    }
}

private fun String.csvCell(): String {
    val firstContent = trimStart().firstOrNull()
    val needsEscape = firstContent in listOf('=', '+', '-', '@') || firstOrNull() in listOf('\t', '\r', '\n')
    val escaped = if (needsEscape) "'$this" else this
    return "\"${escaped.replace("\"", "\"\"")}\""
}
