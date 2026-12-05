package com.inndevs.reset.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

data class TrackerProgress(
    val elapsedSeconds: Long,
    val nextMilestone: Milestone?,
    val milestoneFraction: Float,
    val targetFraction: Float?,
    val savedMoney: BigDecimal?,
    val avoidedConsumption: Double?,
    val savedTime: Duration? = null,
    val startDelaySeconds: Long = 0,
) {
    fun remainingSeconds(afterStartSeconds: Long): Long =
        afterStartSeconds - elapsedSeconds + startDelaySeconds
}

enum class StatisticsPeriod {
    WEEK,
    MONTH,
    QUARTER,
    YEAR,
    ALL,
}

data class TrackerStatistics(
    val currentSeconds: Long,
    val longestSeconds: Long,
    val totalSeconds: Long,
    val abstinenceFraction: Double?,
    val resetCount: Int,
    val savedMoney: BigDecimal?,
    val avoidedConsumption: Double?,
    val savedTime: Duration? = null,
)

fun TrackerRecord.progress(now: Instant): TrackerProgress {
    val start = activeSession?.startedAt
    val elapsed = start?.let { elapsedBetween(it, now) } ?: Duration.ZERO
    var next: Milestone? = null
    var previous = 0L
    for (milestone in milestones) {
        val duration = milestone.durationSeconds
        if (duration <= elapsed.seconds) {
            previous = maxOf(previous, duration)
        } else if (next == null || duration < next.durationSeconds) {
            next = milestone
        }
    }
    val milestoneFraction = when {
        next != null -> ((elapsed.exactSeconds - previous) / (next.durationSeconds - previous)).fraction()
        milestones.isEmpty() -> 0f
        else -> 1f
    }
    val target = tracker.targetAt
    val targetFraction = if (start != null && target != null && target > start) {
        (elapsed.exactSeconds / Duration.between(start, target).exactSeconds).fraction()
    } else {
        null
    }
    return TrackerProgress(
        elapsedSeconds = elapsed.seconds,
        nextMilestone = next,
        milestoneFraction = milestoneFraction,
        targetFraction = targetFraction,
        savedMoney = tracker.savedMoney(elapsed),
        avoidedConsumption = tracker.avoidedConsumption(elapsed),
        savedTime = tracker.savedTime(elapsed),
        startDelaySeconds = if (start != null && start > now) -Duration.between(start, now).seconds else 0,
    )
}

/**
 * Period statistics clip phases to a trailing local calendar window. The rate uses
 * time since the first recorded phase, so earlier undocumented time never counts
 * and any gaps between recorded phases remain visible. The current streak remains
 * the full duration of the open phase regardless of the selected reporting period.
 */
fun TrackerRecord.statistics(
    now: Instant,
    period: StatisticsPeriod = StatisticsPeriod.ALL,
    zone: ZoneId = ZoneId.systemDefault(),
): TrackerStatistics {
    val current = activeSession?.startedAt?.let { elapsedBetween(it, now) } ?: Duration.ZERO
    val first = sessions.minOfOrNull { it.startedAt }
    val cutoff = period.cutoff(now, zone)
    val from = first?.let { if (cutoff != null) maxOf(cutoff, it) else it } ?: now
    var total = Duration.ZERO
    var longest = Duration.ZERO
    var resets = 0
    for (session in sessions) {
        val end = session.endedAt?.let { minOf(it, now) } ?: now
        val elapsed = elapsedBetween(maxOf(session.startedAt, from), end)
        total = total.plus(elapsed)
        longest = maxOf(longest, elapsed)
        if (session.endedAt != null && session.endedAt >= from && session.endedAt <= now) {
            resets++
        }
    }
    val documented = elapsedBetween(from, now)
    return TrackerStatistics(
        currentSeconds = current.seconds,
        longestSeconds = longest.seconds,
        totalSeconds = total.seconds,
        abstinenceFraction = if (documented.isZero) null else
            (total.exactSeconds / documented.exactSeconds).coerceIn(0.0, 1.0),
        resetCount = resets,
        savedMoney = tracker.savedMoney(total),
        avoidedConsumption = tracker.avoidedConsumption(total),
        savedTime = tracker.savedTime(total),
    )
}

/**
 * Seconds until this tracker next shows something new without user input: another
 * elapsed day, the end of a day's first hour (widgets write that hour out), a
 * milestone, or a recovery stage. Null when no session is running.
 */
fun TrackerRecord.secondsUntilNextStep(now: Instant): Long? {
    val start = activeSession?.startedAt ?: return null
    if (start > now) return Duration.between(now, start).seconds + 1
    val elapsed = Duration.between(start, now).seconds
    val day = elapsed / SECONDS_PER_DAY * SECONDS_PER_DAY
    val nextDay = day + SECONDS_PER_DAY
    val firstHour = (day + SECONDS_PER_HOUR).takeIf { it > elapsed }
    val nextMilestone = milestones.filter { it.durationSeconds > elapsed }.minOfOrNull { it.durationSeconds }
    val nextStage = recoveryProgress(tracker.category, elapsed).next?.afterSeconds
    return listOfNotNull(nextDay, firstHour, nextMilestone, nextStage).min() - elapsed
}

private fun StatisticsPeriod.cutoff(now: Instant, zone: ZoneId): Instant? {
    val local = now.atZone(zone)
    return when (this) {
        StatisticsPeriod.WEEK -> local.minusWeeks(1)
        StatisticsPeriod.MONTH -> local.minusMonths(1)
        StatisticsPeriod.QUARTER -> local.minusMonths(3)
        StatisticsPeriod.YEAR -> local.minusYears(1)
        StatisticsPeriod.ALL -> null
    }?.toInstant()
}

private fun elapsedBetween(start: Instant, end: Instant): Duration =
    if (end.isAfter(start)) Duration.between(start, end) else Duration.ZERO

private val Duration.exactSeconds: Double
    get() = seconds + nano / 1_000_000_000.0

private fun Double.fraction(): Float = coerceIn(0.0, 1.0).toFloat()

private val Duration.decimalSeconds: BigDecimal
    get() = BigDecimal.valueOf(seconds).add(BigDecimal.valueOf(nano.toLong(), 9))

private fun Tracker.savedMoney(elapsed: Duration): BigDecimal? = dailyCost?.let {
    it.multiply(elapsed.decimalSeconds).divide(BigDecimal.valueOf(SECONDS_PER_DAY), MathContext.DECIMAL128)
}

private fun Tracker.savedTime(elapsed: Duration): Duration? = dailyLostTime?.let {
    val seconds = it.decimalSeconds.multiply(elapsed.decimalSeconds)
        .divide(BigDecimal.valueOf(SECONDS_PER_DAY), 9, RoundingMode.DOWN)
    val nanos = seconds.remainder(BigDecimal.ONE).movePointRight(9)
    Duration.ofSeconds(seconds.toLong(), nanos.toLong())
}

private fun Tracker.avoidedConsumption(elapsed: Duration): Double? =
    dailyConsumption?.let { it * (elapsed.exactSeconds / SECONDS_PER_DAY) }
