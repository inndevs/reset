package com.schneidermayer.reset.data

import com.schneidermayer.reset.domain.AbstinenceSession
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.JournalEntry
import com.schneidermayer.reset.domain.Milestone
import com.schneidermayer.reset.domain.Tracker
import com.schneidermayer.reset.domain.TrackerRecord
import java.time.Duration
import java.time.Instant
import java.util.UUID

internal fun TrackerRelations.toDomain() = TrackerRecord(
    tracker = tracker.toDomain(),
    sessions = sessions.sortedBy { it.startedAt }.map(SessionEntity::toDomain),
    milestones = milestones.sortedBy { it.durationSeconds }.map(MilestoneEntity::toDomain),
    journalEntries = journalEntries.sortedByDescending { it.createdAt }.map(JournalEntity::toDomain),
)

private fun TrackerEntity.toDomain() = Tracker(
    id = UUID.fromString(id),
    name = name,
    category = Category.valueOf(category),
    icon = icon,
    color = color,
    createdAt = Instant.ofEpochMilli(createdAt),
    targetAt = targetAt?.let(Instant::ofEpochMilli),
    dailyConsumption = dailyConsumption,
    consumptionUnit = consumptionUnit,
    dailyCost = dailyCost?.toBigDecimal(),
    currency = currency,
    sortOrder = sortOrder,
    archivedAt = archivedAt?.let(Instant::ofEpochMilli),
    dailyLostTime = dailyLostTimeNanos?.let(Duration::ofNanos),
)

private fun SessionEntity.toDomain() = AbstinenceSession(
    id = UUID.fromString(id),
    trackerId = UUID.fromString(trackerId),
    startedAt = Instant.ofEpochMilli(startedAt),
    endedAt = endedAt?.let(Instant::ofEpochMilli),
    note = note,
)

private fun MilestoneEntity.toDomain() = Milestone(
    id = UUID.fromString(id),
    trackerId = UUID.fromString(trackerId),
    durationSeconds = durationSeconds,
    title = title,
)

private fun JournalEntity.toDomain() = JournalEntry(
    id = UUID.fromString(id),
    trackerId = UUID.fromString(trackerId),
    createdAt = Instant.ofEpochMilli(createdAt),
    content = content,
)

internal fun Tracker.toEntity() = TrackerEntity(
    id = id.toString(),
    name = name,
    category = category.name,
    icon = icon,
    color = color,
    createdAt = createdAt.toEpochMilli(),
    targetAt = targetAt?.toEpochMilli(),
    dailyConsumption = dailyConsumption,
    consumptionUnit = consumptionUnit,
    dailyCost = dailyCost?.toString(),
    currency = currency,
    sortOrder = sortOrder,
    archivedAt = archivedAt?.toEpochMilli(),
    dailyLostTimeNanos = dailyLostTime?.toNanos(),
)

internal fun AbstinenceSession.toEntity() = SessionEntity(
    id = id.toString(),
    trackerId = trackerId.toString(),
    startedAt = startedAt.toEpochMilli(),
    endedAt = endedAt?.toEpochMilli(),
    note = note,
)

internal fun Milestone.toEntity() = MilestoneEntity(
    id = id.toString(),
    trackerId = trackerId.toString(),
    durationSeconds = durationSeconds,
    title = title,
)

internal fun JournalEntry.toEntity() = JournalEntity(
    id = id.toString(),
    trackerId = trackerId.toString(),
    createdAt = createdAt.toEpochMilli(),
    content = content,
)
