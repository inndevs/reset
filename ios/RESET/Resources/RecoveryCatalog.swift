import Foundation

enum RecoveryArea: String, CaseIterable, Sendable {
    case body, brain, mind

    var label: String { L10n.text("recovery_area_\(rawValue)") }
}

struct RecoveryCitation: Sendable {
    let label: String
    let url: URL
}

struct RecoveryStage: Identifiable, Sendable {
    let id: String
    let category: String
    let afterSeconds: Int64
    let area: RecoveryArea
    let citation: RecoveryCitation
    let textKey: String

    var title: String { L10n.text("\(textKey)_title") }
    var detail: String { L10n.text("\(textKey)_text") }

    var timeLabel: String {
        let day: Int64 = 86_400
        let units: [(Int64, String)] = [
            (365 * day, "tracker_years"),
            (30 * day, "recovery_months"),
            (7 * day, "recovery_weeks"),
            (day, "tracker_days"),
            (3_600, "tracker_hours"),
            (60, "tracker_minutes")
        ]
        for (seconds, key) in units where afterSeconds.isMultiple(of: seconds) {
            return L10n.text(key, afterSeconds / seconds)
        }
        return L10n.text("tracker_seconds", afterSeconds)
    }
}

struct RecoveryProgress: Sendable {
    let stages: [RecoveryStage]
    let reachedCount: Int
    let latest: RecoveryStage?
    let next: RecoveryStage?
    let fraction: Double
}

enum RecoveryCatalog {
    static let sources: [RecoveryCitation] = {
        var seen = Set<URL>()
        return recoveryEntries.map(\.citation).filter { seen.insert($0.url).inserted }
    }()

    private static let byCategory = Dictionary(grouping: recoveryEntries, by: \.category)
        .mapValues { $0.sorted { $0.afterSeconds < $1.afterSeconds } }

    static func stages(for category: String) -> [RecoveryStage] {
        byCategory[category] ?? []
    }

    static func progress(for category: String, elapsedSeconds: Int64) -> RecoveryProgress {
        let stages = stages(for: category)
        let reached = stages.prefix { $0.afterSeconds <= elapsedSeconds }
        let latest = reached.last
        let next = stages.dropFirst(reached.count).first
        let fraction: Double
        if let next {
            let start = latest?.afterSeconds ?? 0
            fraction = min(1, max(0, Double(elapsedSeconds - start) / Double(next.afterSeconds - start)))
        } else {
            fraction = stages.isEmpty ? 0 : 1
        }
        return RecoveryProgress(
            stages: stages,
            reachedCount: reached.count,
            latest: latest,
            next: next,
            fraction: fraction
        )
    }
}
