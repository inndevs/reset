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
 * the full duration of the open phase regardless of the selected reporting period,
 * and the longest phase is the full length of any phase that overlaps the window,
 * so it is never shorter than the current one.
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
        if (end > from) longest = maxOf(longest, elapsedBetween(session.startedAt, end))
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
 * Abstinent stretches and restart marks inside a statistics window, each as a
 * fraction of the window from its start (0) to now (1), oldest first.
 */
data class PeriodRibbon(val stretches: List<Pair<Float, Float>>, val restarts: List<Float>)

/** The window matches [statistics]. Null while it is empty, such as before a scheduled first start. */
fun TrackerRecord.ribbon(
    now: Instant,
    period: StatisticsPeriod = StatisticsPeriod.ALL,
    zone: ZoneId = ZoneId.systemDefault(),
): PeriodRibbon? {
    val first = sessions.minOfOrNull { it.startedAt } ?: return null
    val from = period.cutoff(now, zone)?.let { maxOf(it, first) } ?: first
    val span = elapsedBetween(from, now).exactSeconds
    if (span <= 0.0) return null
    fun at(time: Instant) = (elapsedBetween(from, time).exactSeconds / span).fraction()
    val ordered = sessions.sortedBy { it.startedAt }
    return PeriodRibbon(
        stretches = ordered.mapNotNull { session ->
            val start = maxOf(session.startedAt, from)
            val end = session.endedAt?.let { minOf(it, now) } ?: now
            if (end > start) at(start) to at(end) else null
        },
        restarts = ordered.mapNotNull { it.endedAt }.filter { it >= from && it <= now }.map(::at),
    )
}

/**
 * Seconds until this tracker next shows something new without user input: another
 * elapsed day, the end of a day's first hour (widgets write that hour out), a
 * milestone, the end of the day a reached milestone stays highlighted, or a
 * recovery stage. Null when no session is running.
 */
fun TrackerRecord.secondsUntilNextStep(now: Instant): Long? {
    val start = activeSession?.startedAt ?: return null
    if (start > now) return Duration.between(now, start).seconds + 1
    val elapsed = Duration.between(start, now).seconds
    val day = elapsed / SECONDS_PER_DAY * SECONDS_PER_DAY
    val nextDay = day + SECONDS_PER_DAY
    val firstHour = (day + SECONDS_PER_HOUR).takeIf { it > elapsed }
    val nextMilestone = milestones.filter { it.durationSeconds > elapsed }.minOfOrNull { it.durationSeconds }
    val milestoneDayEnd = milestones.filter { it.durationSeconds <= elapsed }.maxOfOrNull { it.durationSeconds }
        ?.plus(SECONDS_PER_DAY)?.takeIf { it > elapsed }
    val nextStage = recoveryProgress(tracker.category, elapsed).next?.afterSeconds
    return listOfNotNull(nextDay, firstHour, nextMilestone, milestoneDayEnd, nextStage).min() - elapsed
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
