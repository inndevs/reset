import Foundation

enum StatisticsPeriod: String, CaseIterable, Identifiable {
    case week, month, quarter, year, all

    var id: String { rawValue }

    fileprivate func cutoff(_ now: Date, calendar: Calendar) -> Date? {
        switch self {
        case .week: calendar.date(byAdding: .weekOfYear, value: -1, to: now)
        case .month: calendar.date(byAdding: .month, value: -1, to: now)
        case .quarter: calendar.date(byAdding: .month, value: -3, to: now)
        case .year: calendar.date(byAdding: .year, value: -1, to: now)
        case .all: nil
        }
    }
}

struct TrackerProgress {
    let elapsedSeconds: Int64
    let nextMilestone: Milestone?
    let milestoneFraction: Double
    let targetFraction: Double?
    let savedMoney: Decimal?
    let avoidedConsumption: Double?
    let savedTime: TimeInterval?
}

/// Abstinent stretches and restart marks inside a statistics window, each as a fraction of the window from its start (0) to now (1), oldest first.
struct PeriodRibbon: Equatable {
    let stretches: [ClosedRange<Double>]
    let restarts: [Double]
}

struct TrackerStatistics {
    let currentSeconds: Int64
    let longestSeconds: Int64
    let totalSeconds: Int64
    let abstinenceFraction: Double?
    let resetCount: Int
    let savedMoney: Decimal?
    let avoidedConsumption: Double?
    let savedTime: TimeInterval?
}

extension TrackerRecord {
    func progress(now: Date) -> TrackerProgress {
        let start = activeSession?.startedAt
        let elapsed = start.map { elapsedTime(from: $0, to: now) } ?? 0
        var next: Milestone?
        var previous: Int64 = 0
        for milestone in milestones {
            let duration = milestone.durationSeconds
            if Double(duration) <= elapsed {
                previous = max(previous, duration)
            } else if duration < next?.durationSeconds ?? Int64.max {
                next = milestone
            }
        }
        let milestoneFraction = next.map {
            percentage((elapsed - Double(previous)) / Double($0.durationSeconds - previous))
        } ?? (milestones.isEmpty ? 0 : 1)

        let targetFraction: Double?
        if let start, let target = tracker.targetAt, target > start {
            targetFraction = percentage(elapsed / elapsedTime(from: start, to: target))
        } else {
            targetFraction = nil
        }
        let estimates = estimates(for: elapsed)
        return TrackerProgress(
            elapsedSeconds: Int64(elapsed), nextMilestone: next, milestoneFraction: milestoneFraction,
            targetFraction: targetFraction, savedMoney: estimates.money, avoidedConsumption: estimates.consumption,
            savedTime: estimates.time
        )
    }

    func statistics(now: Date, period: StatisticsPeriod = .all, calendar: Calendar = .current) -> TrackerStatistics {
        let first = sessions.map(\.startedAt).min() ?? now
        var gregorian = Calendar(identifier: .gregorian)
        gregorian.timeZone = calendar.timeZone
        let from = period.cutoff(now, calendar: gregorian).map { max(first, $0) } ?? first
        let current = activeSession.map { elapsedTime(from: $0.startedAt, to: now) } ?? 0
        var total: TimeInterval = 0
        var longest: TimeInterval = 0
        var resets = 0
        for session in sessions {
            let end = session.endedAt.map { min($0, now) } ?? now
            let elapsed = elapsedTime(from: max(session.startedAt, from), to: end)
            total += elapsed
            // The longest period is the full length of any period overlapping the window, so it is never shorter than the current one.
            if end > from { longest = max(longest, elapsedTime(from: session.startedAt, to: end)) }
            if let endedAt = session.endedAt, endedAt >= from, endedAt <= now {
                resets += 1
            }
        }

        let documented = elapsedTime(from: from, to: now)
        let estimates = estimates(for: total)
        return TrackerStatistics(
            currentSeconds: wholeSeconds(current), longestSeconds: wholeSeconds(longest), totalSeconds: wholeSeconds(total),
            abstinenceFraction: documented > 0 ? percentage(total / documented) : nil, resetCount: resets,
            savedMoney: estimates.money, avoidedConsumption: estimates.consumption, savedTime: estimates.time
        )
    }

    /// The window matches `statistics`. Nil while it is empty, such as before a scheduled first start.
    func ribbon(now: Date, period: StatisticsPeriod = .all, calendar: Calendar = .current) -> PeriodRibbon? {
        guard let first = sessions.map(\.startedAt).min() else { return nil }
        var gregorian = Calendar(identifier: .gregorian)
        gregorian.timeZone = calendar.timeZone
        let from = period.cutoff(now, calendar: gregorian).map { max(first, $0) } ?? first
        let span = elapsedTime(from: from, to: now)
        guard span > 0 else { return nil }
        func at(_ time: Date) -> Double { percentage(elapsedTime(from: from, to: time) / span) }
        let ordered = sessions.sorted { $0.startedAt < $1.startedAt }
        return PeriodRibbon(
            stretches: ordered.compactMap { session in
                let start = max(session.startedAt, from)
                let end = session.endedAt.map { min($0, now) } ?? now
                return end > start ? at(start)...at(end) : nil
            },
            restarts: ordered.compactMap(\.endedAt).filter { $0 >= from && $0 <= now }.map(at)
        )
    }

    /// Whole seconds between two instants, rounded like every other duration of a record.
    func wholeSeconds(from start: Date, to end: Date) -> Int64 {
        wholeSeconds(elapsedTime(from: start, to: end))
    }

    private func estimates(for elapsed: TimeInterval) -> (money: Decimal?, consumption: Double?, time: TimeInterval?) {
        let days = elapsed / 86_400
        let money = tracker.dailyCost.map { $0 * Decimal(elapsed) / 86_400 }
        return (money, tracker.dailyConsumption.map { $0 * days }, tracker.dailyLostTime.map { $0 * days })
    }

    private func elapsedTime(from start: Date, to end: Date) -> TimeInterval {
        let duration = max(0, end.timeIntervalSince(start))
        let nearestMillisecond = (duration * 1_000).rounded() / 1_000
        let precision = max(start.timeIntervalSinceReferenceDate.ulp, end.timeIntervalSinceReferenceDate.ulp)
        return abs(nearestMillisecond - duration) <= precision ? nearestMillisecond : duration
    }

    private func wholeSeconds(_ duration: TimeInterval) -> Int64 {
        let nearest = duration.rounded()
        return Int64(abs(nearest - duration) <= duration.ulp * 4 ? nearest : duration)
    }

    private func percentage(_ fraction: Double) -> Double {
        min(max(fraction, 0), 1)
    }
}
