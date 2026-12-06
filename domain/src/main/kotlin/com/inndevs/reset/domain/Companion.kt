package com.inndevs.reset.domain

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

enum class RiloMood { CALM, EAGER, PROUD, TENDER, SLEEPY }

/** Ordered by how much a cue matters on the dashboard: the lowest ordinal among all trackers is shown. */
enum class CueKind { HELLO, RESTART_FRESH, REACHED, RECORD, GOAL, CLOSE, FIRST, RESTART_RECENT, SCHEDULED, NIGHT, STEADY }

enum class CueLine { HELLO, FIRST, STEADY_1, STEADY_2, STEADY_3, CLOSE, REACHED, RESTART, RESTART_TOTAL, SCHEDULED, RECORD, GOAL, NIGHT }

enum class Celebration { NONE, QUIET, FULL }

/**
 * What the companion shows for one tracker or for the dashboard. [milestone] is set
 * for REACHED and CLOSE, [seconds] is the total abstinent time for RESTART_TOTAL.
 */
data class CompanionCue(
    val kind: CueKind,
    val mood: RiloMood,
    val line: CueLine?,
    val trackerId: UUID? = null,
    val sessionId: UUID? = null,
    val milestone: Milestone? = null,
    val seconds: Long? = null,
    val celebration: Celebration = Celebration.NONE,
)

private const val FRESH_SECONDS = SECONDS_PER_DAY
private const val RECENT_SECONDS = 72 * SECONDS_PER_HOUR
private const val PROUD_SECONDS = 48 * SECONDS_PER_HOUR
private const val FIRST_SECONDS = 12 * SECONDS_PER_HOUR

/**
 * The first matching rule wins, in this order: scheduled start, fresh restart, reached
 * milestone, longest period, reached goal, close to a milestone, first hours, recent
 * restart, night, steady. [celebratedSeconds] is the highest milestone of the active
 * session that was already celebrated. During the first 72 hours of an alcohol period
 * the cue has no line and is never eager.
 */
fun TrackerRecord.companionCue(
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    celebratedSeconds: Long = 0,
): CompanionCue {
    val session = activeSession
    val elapsed = session?.startedAt?.takeIf { it < now }?.let { Duration.between(it, now).seconds } ?: 0L
    val quiet = tracker.category == Category.ALCOHOL && elapsed < RECENT_SECONDS
    fun cue(
        kind: CueKind,
        mood: RiloMood,
        line: CueLine,
        milestone: Milestone? = null,
        seconds: Long? = null,
        celebration: Celebration = Celebration.NONE,
    ) = CompanionCue(
        kind = kind,
        mood = if (quiet && mood == RiloMood.EAGER) RiloMood.CALM else mood,
        line = line.takeUnless { quiet },
        trackerId = tracker.id,
        sessionId = session?.id,
        milestone = milestone,
        seconds = seconds,
        celebration = celebration,
    )

    val local = now.atZone(zone)
    val steady = CueLine.entries[CueLine.STEADY_1.ordinal + Math.floorMod(local.toLocalDate().toEpochDay(), 3L).toInt()]
    if (session == null) return cue(CueKind.STEADY, RiloMood.CALM, steady)
    if (session.startedAt > now) return cue(CueKind.SCHEDULED, RiloMood.SLEEPY, CueLine.SCHEDULED)

    val ended = sessions.mapNotNull { past -> past.endedAt?.let { Duration.between(past.startedAt, it).seconds } }
    val restarted = ended.isNotEmpty()
    if (restarted && elapsed < FRESH_SECONDS) {
        val total = statistics(now, zone = zone).totalSeconds
        return if (total >= SECONDS_PER_DAY) cue(CueKind.RESTART_FRESH, RiloMood.TENDER, CueLine.RESTART_TOTAL, seconds = total)
        else cue(CueKind.RESTART_FRESH, RiloMood.TENDER, CueLine.RESTART)
    }

    val last = lastReached(elapsed)
    val next = milestones.filter { it.durationSeconds > elapsed }.minByOrNull { it.durationSeconds }
    if (last != null) {
        val sinceLast = elapsed - last.durationSeconds
        val window = next?.let { minOf(FIRST_SECONDS, (it.durationSeconds - last.durationSeconds) / 4) } ?: FIRST_SECONDS
        val uncelebrated = last.durationSeconds > celebratedSeconds
        if (sinceLast < SECONDS_PER_DAY && (uncelebrated || sinceLast < window)) {
            val celebration = when {
                !uncelebrated -> Celebration.NONE
                quiet || restarted && elapsed < RECENT_SECONDS -> Celebration.QUIET
                else -> Celebration.FULL
            }
            return cue(CueKind.REACHED, RiloMood.PROUD, CueLine.REACHED, milestone = last, celebration = celebration)
        }
    }

    val previousLongest = ended.maxOrNull() ?: 0L
    if (restarted && elapsed > previousLongest && elapsed - previousLongest < PROUD_SECONDS) {
        return cue(CueKind.RECORD, RiloMood.PROUD, CueLine.RECORD)
    }

    val target = tracker.targetAt
    if (target != null && target > session.startedAt && target <= now && Duration.between(target, now).seconds < PROUD_SECONDS) {
        return cue(CueKind.GOAL, RiloMood.PROUD, CueLine.GOAL)
    }

    if (next != null) {
        val reach = ((next.durationSeconds - (last?.durationSeconds ?: 0L)) / 10).coerceIn(SECONDS_PER_HOUR, SECONDS_PER_DAY)
        if (next.durationSeconds - elapsed <= reach) return cue(CueKind.CLOSE, RiloMood.EAGER, CueLine.CLOSE, milestone = next)
    }

    return when {
        !restarted && elapsed < FIRST_SECONDS -> cue(CueKind.FIRST, RiloMood.CALM, CueLine.FIRST)
        restarted && elapsed < RECENT_SECONDS -> cue(CueKind.RESTART_RECENT, RiloMood.TENDER, CueLine.RESTART)
        local.hour >= 23 || local.hour < 5 -> cue(CueKind.NIGHT, RiloMood.SLEEPY, CueLine.NIGHT)
        else -> cue(CueKind.STEADY, RiloMood.CALM, steady)
    }
}

/**
 * The one cue for the dashboard hero: a greeting without trackers, otherwise the most
 * important cue among the trackers that are not archived, in the order given. A fresh
 * restart therefore outranks another tracker's milestone. [celebrated] maps a session
 * id to its highest celebrated milestone.
 */
fun dashboardCue(
    records: List<TrackerRecord>,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    celebrated: Map<UUID, Long> = emptyMap(),
): CompanionCue = records.asSequence()
    .filter { it.tracker.archivedAt == null && it.activeSession != null }
    .map { it.companionCue(now, zone, celebrated[it.activeSession?.id] ?: 0) }
    .minByOrNull { it.kind.ordinal }
    ?: CompanionCue(CueKind.HELLO, RiloMood.CALM, CueLine.HELLO)

/**
 * [celebrated] without anything that should no longer play: a tracker's newest reached
 * milestone counts as celebrated once it is a day old or while a fresh restart outranks
 * it, and sessions that are no longer running are dropped. A stored value never stays above
 * what is reached now, so milestones that come round again after the start was moved forward
 * are celebrated again. After an update or a restored backup this leaves at most one
 * celebration per tracker.
 */
fun settledCelebrations(records: List<TrackerRecord>, now: Instant, celebrated: Map<UUID, Long>): Map<UUID, Long> = buildMap {
    for (record in records) {
        val session = record.activeSession ?: continue
        val elapsed = if (session.startedAt < now) Duration.between(session.startedAt, now).seconds else -1L
        val reached = record.lastReached(elapsed)?.durationSeconds ?: 0L
        val stored = celebrated[session.id]?.coerceAtMost(reached)?.takeIf { it > 0 }
        val last = reached.takeIf { it > (stored ?: 0L) }
        val settled = last?.takeIf {
            elapsed - it >= SECONDS_PER_DAY ||
                record.companionCue(now, ZoneOffset.UTC, stored ?: 0L).kind == CueKind.RESTART_FRESH
        } ?: stored
        if (settled != null) put(session.id, settled)
    }
}

/** The newest milestone of the running period, while it was reached less than [windowSeconds] ago. */
fun TrackerRecord.recentMilestone(now: Instant, windowSeconds: Long = SECONDS_PER_DAY): Milestone? {
    val start = activeSession?.startedAt?.takeIf { it <= now } ?: return null
    val elapsed = Duration.between(start, now).seconds
    return lastReached(elapsed)?.takeIf { elapsed - it.durationSeconds < windowSeconds }
}

private fun TrackerRecord.lastReached(elapsedSeconds: Long): Milestone? =
    milestones.filter { it.durationSeconds <= elapsedSeconds }.maxByOrNull { it.durationSeconds }
