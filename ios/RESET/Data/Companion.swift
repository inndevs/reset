import Foundation

enum RiloMood: Equatable { case calm, eager, proud, tender, sleepy }

/// Ordered by how much a cue matters on the dashboard: the lowest value among all trackers is shown.
enum CueKind: Int, Comparable {
    case hello, restartFresh, reached, record, goal, close, first, restartRecent, scheduled, night, steady

    static func < (left: CueKind, right: CueKind) -> Bool { left.rawValue < right.rawValue }
}

enum CueLine: Int, Equatable {
    case hello, first, steady1, steady2, steady3, close, reached, restart, restartTotal, scheduled, record, goal, night
}

enum Celebration: Equatable { case none, quiet, full }

/// What the companion shows for one tracker or for the dashboard. `milestone` is set for
/// reached and close, `seconds` is the total abstinent time for restartTotal.
struct CompanionCue: Equatable {
    var kind: CueKind
    var mood: RiloMood
    var line: CueLine?
    var trackerId: UUID? = nil
    var sessionId: UUID? = nil
    var milestone: Milestone? = nil
    var seconds: Int64? = nil
    var celebration: Celebration = .none
}

private let hour: Int64 = 3_600
private let day: Int64 = 86_400
private let freshSeconds = day
private let recentSeconds = 72 * hour
private let proudSeconds = 48 * hour
private let firstSeconds = 12 * hour

extension TrackerRecord {
    /// The first matching rule wins, in this order: scheduled start, fresh restart, reached
    /// milestone, longest period, reached goal, close to a milestone, first hours, recent
    /// restart, night, steady. `celebratedSeconds` is the highest milestone of the active
    /// session that was already celebrated. During the first 72 hours of an alcohol period
    /// the cue has no line and is never eager.
    func companionCue(now: Date, calendar: Calendar = .current, celebratedSeconds: Int64 = 0) -> CompanionCue {
        let session = activeSession
        let elapsed = session.flatMap { $0.startedAt < now ? wholeSeconds(from: $0.startedAt, to: now) : nil } ?? 0
        let quiet = tracker.category == .alcohol && elapsed < recentSeconds
        func cue(_ kind: CueKind, _ mood: RiloMood, _ line: CueLine, milestone: Milestone? = nil,
                 seconds: Int64? = nil, celebration: Celebration = .none) -> CompanionCue {
            CompanionCue(
                kind: kind, mood: quiet && mood == .eager ? .calm : mood, line: quiet ? nil : line,
                trackerId: tracker.id, sessionId: session?.id, milestone: milestone, seconds: seconds, celebration: celebration
            )
        }

        var gregorian = Calendar(identifier: .gregorian)
        gregorian.timeZone = calendar.timeZone
        let local = gregorian.dateComponents([.year, .month, .day, .hour], from: now)
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(secondsFromGMT: 0) ?? calendar.timeZone
        let midnight = utc.date(from: DateComponents(year: local.year, month: local.month, day: local.day)) ?? now
        let epochDay = Int((midnight.timeIntervalSince1970 / 86_400).rounded(.down))
        let steady = CueLine(rawValue: CueLine.steady1.rawValue + ((epochDay % 3) + 3) % 3) ?? .steady1
        guard let session else { return cue(.steady, .calm, steady) }
        if session.startedAt > now { return cue(.scheduled, .sleepy, .scheduled) }

        let ended = sessions.compactMap { past in past.endedAt.map { wholeSeconds(from: past.startedAt, to: $0) } }
        let restarted = !ended.isEmpty
        if restarted && elapsed < freshSeconds {
            let total = statistics(now: now, calendar: calendar).totalSeconds
            return total >= day ? cue(.restartFresh, .tender, .restartTotal, seconds: total) : cue(.restartFresh, .tender, .restart)
        }

        let last = lastReached(elapsed)
        let next = milestones.filter { $0.durationSeconds > elapsed }.min { $0.durationSeconds < $1.durationSeconds }
        if let last {
            let sinceLast = elapsed - last.durationSeconds
            let window = next.map { min(firstSeconds, ($0.durationSeconds - last.durationSeconds) / 4) } ?? firstSeconds
            let uncelebrated = last.durationSeconds > celebratedSeconds
            if sinceLast < day && (uncelebrated || sinceLast < window) {
                let celebration: Celebration = !uncelebrated ? .none
                    : quiet || restarted && elapsed < recentSeconds ? .quiet : .full
                return cue(.reached, .proud, .reached, milestone: last, celebration: celebration)
            }
        }

        let previousLongest = ended.max() ?? 0
        if restarted && elapsed > previousLongest && elapsed - previousLongest < proudSeconds {
            return cue(.record, .proud, .record)
        }

        if let target = tracker.targetAt, target > session.startedAt, target <= now,
           wholeSeconds(from: target, to: now) < proudSeconds {
            return cue(.goal, .proud, .goal)
        }

        if let next {
            let reach = min(max((next.durationSeconds - (last?.durationSeconds ?? 0)) / 10, hour), day)
            if next.durationSeconds - elapsed <= reach { return cue(.close, .eager, .close, milestone: next) }
        }

        let localHour = local.hour ?? 12
        if !restarted && elapsed < firstSeconds { return cue(.first, .calm, .first) }
        if restarted && elapsed < recentSeconds { return cue(.restartRecent, .tender, .restart) }
        if localHour >= 23 || localHour < 5 { return cue(.night, .sleepy, .night) }
        return cue(.steady, .calm, steady)
    }

    /// The newest milestone of the running period, while it was reached less than `windowSeconds` ago.
    func recentMilestone(now: Date, windowSeconds: Int64 = 86_400) -> Milestone? {
        guard let start = activeSession?.startedAt, start <= now else { return nil }
        let elapsed = wholeSeconds(from: start, to: now)
        return lastReached(elapsed).flatMap { elapsed - $0.durationSeconds < windowSeconds ? $0 : nil }
    }

    fileprivate func lastReached(_ elapsedSeconds: Int64) -> Milestone? {
        milestones.filter { $0.durationSeconds <= elapsedSeconds }.max { $0.durationSeconds < $1.durationSeconds }
    }
}

enum Companion {
    /// The one cue for the dashboard hero: a greeting without trackers, otherwise the most
    /// important cue among the trackers that are not archived, in the order given. A fresh
    /// restart therefore outranks another tracker's milestone. `celebrated` maps a session
    /// id to its highest celebrated milestone.
    static func dashboardCue(records: [TrackerRecord], now: Date, calendar: Calendar = .current,
                             celebrated: [UUID: Int64] = [:]) -> CompanionCue {
        var best: CompanionCue?
        for record in records where record.tracker.archivedAt == nil {
            guard let session = record.activeSession else { continue }
            let cue = record.companionCue(now: now, calendar: calendar, celebratedSeconds: celebrated[session.id] ?? 0)
            if best.map({ cue.kind < $0.kind }) ?? true { best = cue }
        }
        return best ?? CompanionCue(kind: .hello, mood: .calm, line: .hello)
    }

    /// `celebrated` without anything that should no longer play: a tracker's newest reached
    /// milestone counts as celebrated once it is a day old or while a fresh restart outranks
    /// it, and sessions that are no longer running are dropped. A stored value never stays above
    /// what is reached now, so milestones that come round again after the start was moved forward
    /// are celebrated again.
    static func settledCelebrations(records: [TrackerRecord], now: Date, celebrated: [UUID: Int64]) -> [UUID: Int64] {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(secondsFromGMT: 0) ?? .current
        var result: [UUID: Int64] = [:]
        for record in records {
            guard let session = record.activeSession else { continue }
            let elapsed = session.startedAt < now ? record.wholeSeconds(from: session.startedAt, to: now) : -1
            let reached = record.lastReached(elapsed)?.durationSeconds ?? 0
            let stored = celebrated[session.id].map { min($0, reached) }.flatMap { $0 > 0 ? $0 : nil }
            var settled = stored
            if reached > stored ?? 0,
               elapsed - reached >= day
                || record.companionCue(now: now, calendar: utc, celebratedSeconds: stored ?? 0).kind == .restartFresh {
                settled = reached
            }
            if let settled { result[session.id] = settled }
        }
        return result
    }

    /// The line Rilo says for `cue`, or nil when it stays silent. The name is never translated.
    /// `spoken` writes a duration in full words, for VoiceOver.
    static func text(_ cue: CompanionCue, spoken: Bool = false) -> String? {
        switch cue.line {
        case nil: return nil
        case .hello: return L10n.text("rilo_hello", L10n.text("rilo_name"))
        case .first: return L10n.text("rilo_first")
        case .steady1: return L10n.text("rilo_steady_1")
        case .steady2: return L10n.text("rilo_steady_2")
        case .steady3: return L10n.text("rilo_steady_3")
        case .close: return cue.milestone.map { L10n.text("rilo_close", TrackerFormat.milestone($0)) }
        case .reached: return cue.milestone.map { L10n.text("rilo_reached", TrackerFormat.milestone($0)) }
        case .restart: return L10n.text("rilo_restart")
        case .restartTotal:
            let total = cue.seconds ?? 0
            return L10n.text("rilo_restart_total", spoken ? TrackerFormat.spokenRemaining(total) : TrackerFormat.remaining(total))
        case .scheduled: return L10n.text("rilo_scheduled")
        case .record: return L10n.text("rilo_record")
        case .goal: return L10n.text("rilo_goal")
        case .night: return L10n.text("rilo_night")
        }
    }
}
