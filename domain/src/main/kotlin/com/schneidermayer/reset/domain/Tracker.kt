@file:UseSerializers(
    UuidSerializer::class,
    InstantSerializer::class,
    DecimalSerializer::class,
    DurationSerializer::class,
)

package com.schneidermayer.reset.domain

import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

@Serializable
enum class Category {
    NICOTINE,
    ALCOHOL,
    CANNABIS,
    CAFFEINE,
    SUGAR,
    SOCIAL_MEDIA,
    GAMBLING,
    CUSTOM,
}

@Serializable
data class Tracker(
    val id: UUID,
    val name: String,
    val category: Category,
    val icon: String,
    val color: String,
    val createdAt: Instant,
    val targetAt: Instant? = null,
    val dailyConsumption: Double? = null,
    val consumptionUnit: String? = null,
    val dailyCost: BigDecimal? = null,
    val currency: String? = null,
    val sortOrder: Int,
    val archivedAt: Instant? = null,
    val dailyLostTime: Duration? = null,
)

@Serializable
data class AbstinenceSession(
    val id: UUID,
    val trackerId: UUID,
    val startedAt: Instant,
    val endedAt: Instant? = null,
    val note: String? = null,
)

@Serializable
data class Milestone(
    val id: UUID,
    val trackerId: UUID,
    val durationSeconds: Long,
    val title: String,
)

@Serializable
data class JournalEntry(
    val id: UUID,
    val trackerId: UUID,
    val createdAt: Instant,
    val content: String,
)

@Serializable
data class TrackerRecord(
    val tracker: Tracker,
    val sessions: List<AbstinenceSession>,
    val milestones: List<Milestone>,
    val journalEntries: List<JournalEntry> = emptyList(),
) {
    val activeSession: AbstinenceSession?
        get() = sessions.lastOrNull { it.endedAt == null }
}

data class TrackerDraft(
    val name: String,
    val category: Category,
    val icon: String,
    val color: String,
    val startedAt: Instant,
    val targetAt: Instant? = null,
    val dailyConsumption: Double? = null,
    val consumptionUnit: String? = null,
    val dailyCost: BigDecimal? = null,
    val currency: String? = null,
    val milestones: List<MilestoneDraft> = defaultMilestones,
    val dailyLostTime: Duration? = null,
)

data class MilestoneDraft(val durationSeconds: Long, val title: String)

const val SECONDS_PER_DAY = 86_400L
const val SECONDS_PER_HOUR = 3_600L

val defaultMilestoneSeconds = listOf(12 * 3_600L, SECONDS_PER_DAY) +
    listOf(3, 7, 14, 30, 60, 90, 180, 365, 730, 1_095, 1_460, 1_825).map {
        it * SECONDS_PER_DAY
    }

val defaultMilestones = defaultMilestoneSeconds.map { MilestoneDraft(it, "") }
