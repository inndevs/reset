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

    var url: URL? {
        URL(string: "inndevs-reset://tracker/\(id.uuidString)")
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
