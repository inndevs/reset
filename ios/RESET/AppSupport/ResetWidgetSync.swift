import OSLog
import WidgetKit

enum ResetWidgetSync {
    private static let logger = Logger(subsystem: "com.inndevs.reset", category: "Widgets")

    static func publish(_ records: [TrackerRecord]) {
        let trackers = records
            .filter { $0.tracker.archivedAt == nil }
            .sorted { ($0.tracker.sortOrder, $0.id.uuidString) < ($1.tracker.sortOrder, $1.id.uuidString) }
            .compactMap { record -> WidgetTracker? in
                guard let session = record.activeSession else { return nil }
                let milestones = record.milestones
                    .sorted { $0.durationSeconds < $1.durationSeconds }
                    .map { WidgetMilestone(duration: Double($0.durationSeconds), title: $0.title) }
                return WidgetTracker(
                    id: record.id,
                    name: record.tracker.name,
                    category: record.tracker.category.rawValue,
                    startedAt: session.startedAt,
                    milestones: milestones
                )
            }

        do {
            if try WidgetSnapshot.write(trackers) {
                WidgetCenter.shared.reloadAllTimelines()
            }
        } catch {
            logger.error("Unable to refresh the widget snapshot.")
            try? WidgetSnapshot.discard()
            WidgetCenter.shared.reloadAllTimelines()
        }
    }
}
