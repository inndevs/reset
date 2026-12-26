package com.schneidermayer.reset.data

import com.schneidermayer.reset.domain.MilestoneDraft
import com.schneidermayer.reset.domain.SECONDS_PER_DAY
import com.schneidermayer.reset.domain.Tracker
import com.schneidermayer.reset.domain.TrackerDraft
import java.time.Duration
import java.time.Instant
import java.util.Currency
import java.util.Locale
import java.util.UUID

private val colorPattern = Regex("#[0-9a-fA-F]{6}")
private const val MAX_DAILY_CONSUMPTION = 1_000_000_000_000.0
private const val MAX_MILESTONE_DURATION = 100 * 365 * SECONDS_PER_DAY
private val maxDailyLostTime = Duration.ofDays(1)
private val supportedCalendar = Instant.parse("0001-01-01T00:00:00Z")..Instant.parse("9999-12-31T23:59:59.999Z")

internal fun TrackerDraft.toTracker(
    id: UUID,
    createdAt: Instant,
    sortOrder: Int,
    archivedAt: Instant? = null,
): Tracker = Tracker(
    id = id,
    name = name.trim(),
    category = category,
    icon = icon.trim(),
    color = color.uppercase(Locale.ROOT),
    createdAt = createdAt,
    targetAt = targetAt?.toStoragePrecision(),
    dailyConsumption = dailyConsumption,
    consumptionUnit = consumptionUnit?.trim()?.takeIf(String::isNotEmpty),
    dailyCost = dailyCost,
    currency = currency?.trim()?.uppercase(Locale.ROOT)?.takeIf(String::isNotEmpty),
    sortOrder = sortOrder,
    archivedAt = archivedAt,
    dailyLostTime = dailyLostTime,
).also(Tracker::validate)

internal fun Tracker.validate() {
    require(name.isNotBlank() && name.length <= 100)
    require(icon.isNotBlank() && icon.length <= 40)
    require(colorPattern.matches(color))
    require(sortOrder >= 0)
    require(createdAt == createdAt.toStoragePrecision())
    require(targetAt == targetAt?.toStoragePrecision())
    require(archivedAt == archivedAt?.toStoragePrecision())
    consumptionUnit?.let { require(it.isNotBlank() && it.length <= 40) }
    dailyConsumption?.let { require(it in 0.0..MAX_DAILY_CONSUMPTION && consumptionUnit != null) }
    currency?.let {
        require(it.length == 3)
        Currency.getInstance(it)
    }
    dailyCost?.let {
        require(it.signum() >= 0 && it.precision() <= 32 && it.scale() in -8..12)
        require(currency != null)
    }
    dailyLostTime?.let { require(it in Duration.ZERO..maxDailyLostTime) }
}

internal fun List<MilestoneDraft>.validateMilestones() {
    val durations = HashSet<Long>(size)
    for (milestone in this) {
        require(milestone.durationSeconds in 1..MAX_MILESTONE_DURATION && durations.add(milestone.durationSeconds))
        require(milestone.title.length <= 100)
    }
}

internal fun validateNote(note: String?) {
    require(note == null || note.length <= 2_000)
}

internal fun validateJournalContent(content: String) {
    require(content.isNotBlank() && content.length <= 20_000)
}

internal fun Instant.toStoragePrecision(): Instant {
    require(this in supportedCalendar)
    return Instant.ofEpochMilli(toEpochMilli())
}
