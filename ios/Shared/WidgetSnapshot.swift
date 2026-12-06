import Foundation

struct WidgetTracker: Codable, Identifiable, Sendable {
    let id: UUID
    let name: String
    let category: String
    let startedAt: Date
    let milestones: [WidgetMilestone]

    func nextMilestone(at date: Date) -> WidgetMilestone? {
        milestones.first { startedAt.addingTimeInterval($0.duration) > date }
    }

    /// The first 72 hours of an alcohol period stay plain, as they do in the app.
    private var quietEnd: Date? {
        category == "ALCOHOL" ? startedAt.addingTimeInterval(72 * 3_600) : nil
    }

    /// The newest reached milestone, for the day after it was reached.
    func recentMilestone(at date: Date) -> WidgetMilestone? {
        if let quietEnd, date < quietEnd { return nil }
        guard let last = milestones.last(where: { startedAt.addingTimeInterval($0.duration) <= date }) else { return nil }
        return date < startedAt.addingTimeInterval(last.duration + 86_400) ? last : nil
    }

    var url: URL? {
        URL(string: "inndevs-reset://tracker/\(id.uuidString)")
    }

    /// When a widget showing `trackers` must be drawn again within `window` seconds after `now`.
    /// Starts, day rollovers and the end of a day's first ten minutes and first hour change the timer
    /// itself and get an entry at the exact moment. Milestones, the end of a milestone's day, the end
    /// of the plain first days of an alcohol period and recovery stages only change labels: the first
    /// is exact, later ones keep five minutes between entries, and one moment gets one entry.
    ///
    /// Reloads are often late, so the timer's entries run past the window: a day rollover up to an
    /// hour after it is included, and a rollover never comes without the entries that end its first
    /// ten minutes and its first hour. The next reload replaces whatever lies beyond it.
    static func timelineDates(for trackers: [WidgetTracker], at now: Date, window: TimeInterval = 6 * 3_600) -> [Date] {
        let end = now.addingTimeInterval(window)
        let rolloverEnd = end.addingTimeInterval(3_600)
        var boundaries: [(date: Date, exact: Bool, limit: Date)] = []
        for tracker in trackers {
            let start = tracker.startedAt
            boundaries.append((start, true, end))
            let firstDay = max(1, (now.timeIntervalSince(start) / 86_400).rounded(.down))
            for day in stride(from: firstDay, through: firstDay + ((window + 3_600) / 86_400).rounded(.up), by: 1) {
                boundaries.append((start.addingTimeInterval(day * 86_400), true, rolloverEnd))
                boundaries.append((start.addingTimeInterval(day * 86_400 + 600), true, rolloverEnd.addingTimeInterval(600)))
                boundaries.append((start.addingTimeInterval(day * 86_400 + 3_600), true, rolloverEnd.addingTimeInterval(3_600)))
            }
            for milestone in tracker.milestones {
                boundaries.append((start.addingTimeInterval(milestone.duration), false, end))
                boundaries.append((start.addingTimeInterval(milestone.duration + 86_400), false, end))
            }
            if let quietEnd = tracker.quietEnd { boundaries.append((quietEnd, false, end)) }
            for stage in RecoveryCatalog.stages(for: tracker.category) {
                boundaries.append((start.addingTimeInterval(Double(stage.afterSeconds)), false, end))
            }
        }
        var dates: Set<Date> = [now]
        var last: Date?
        var lastLabel: Date?
        for boundary in boundaries.sorted(by: { $0.date < $1.date }) where boundary.date > now && boundary.date < boundary.limit {
            var date = boundary.date
            if !boundary.exact {
                guard date != lastLabel else { continue }
                lastLabel = date
            }
            if !boundary.exact, let last, date < last.addingTimeInterval(300) { date = last.addingTimeInterval(300) }
            guard date < boundary.limit else { continue }
            dates.insert(date)
            if !boundary.exact { last = date }
        }
        return dates.sorted()
    }
}

struct WidgetMilestone: Codable, Sendable {
    let duration: TimeInterval
    let title: String
}

enum WidgetSnapshot {
    private static let appGroup = "group.com.inndevs.reset"

    static var directory: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroup)?
            .appendingPathComponent("Widget", isDirectory: true)
    }

    static func read() -> [WidgetTracker] {
        guard let file = directory?.appendingPathComponent("trackers.json"),
              let data = try? Data(contentsOf: file) else { return [] }
        return (try? JSONDecoder().decode([WidgetTracker].self, from: data)) ?? []
    }

    static func write(_ trackers: [WidgetTracker]) throws -> Bool {
        guard var directory else { return false }
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        var properties = URLResourceValues()
        properties.isExcludedFromBackup = true
        try directory.setResourceValues(properties)

        let file = directory.appendingPathComponent("trackers.json")
        let encoder = JSONEncoder()
        encoder.outputFormatting = .sortedKeys
        let data = try encoder.encode(trackers)
        guard (try? Data(contentsOf: file)) != data else { return false }
        try data.write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        return true
    }

    static func discard() throws {
        guard let file = directory?.appendingPathComponent("trackers.json") else { return }
        do {
            try FileManager.default.removeItem(at: file)
        } catch let error as CocoaError where error.code == .fileNoSuchFile {
            return
        }
    }
}
