import WidgetKit

struct TrackerEntry: TimelineEntry {
    let date: Date
    let trackers: [WidgetTracker]

    static func preview(at date: Date = .now) -> TrackerEntry {
        TrackerEntry(date: date, trackers: [
            WidgetTracker(
                id: UUID(),
                name: L10n.text("widget_preview_tracker"),
                category: "CAFFEINE",
                startedAt: date.addingTimeInterval(-540_000),
                milestones: [WidgetMilestone(duration: 604_800, title: "")]
            ),
            WidgetTracker(
                id: UUID(),
                name: L10n.text("widget_preview_second_tracker"),
                category: "SOCIAL_MEDIA",
                startedAt: date.addingTimeInterval(-210_600),
                milestones: []
            )
        ])
    }

    static func timeline(trackers: [WidgetTracker], at now: Date = .now) -> Timeline<Self> {
        // SwiftUI updates the timer. Timeline entries refresh the labels when a stage or milestone changes.
        let nextUpdate = now.addingTimeInterval(6 * 3_600)
        let boundaries = trackers.flatMap { tracker in
            let durations = tracker.milestones.map(\.duration)
                + RecoveryCatalog.stages(for: tracker.category).map { Double($0.afterSeconds) }
            return [tracker.startedAt] + durations.map { tracker.startedAt.addingTimeInterval($0) }
        }
        var dates = [now]
        var lastDate = now
        for boundary in boundaries.sorted() where boundary > lastDate && boundary < nextUpdate {
            let date = max(boundary, lastDate.addingTimeInterval(300))
            guard date < nextUpdate else { break }
            dates.append(date)
            lastDate = date
        }
        return Timeline(entries: dates.map { TrackerEntry(date: $0, trackers: trackers) }, policy: .after(nextUpdate))
    }
}

struct SingleTrackerProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> TrackerEntry {
        TrackerEntry.preview()
    }

    func snapshot(for configuration: TrackerIntent, in context: Context) async -> TrackerEntry {
        if context.isPreview { return TrackerEntry.preview() }
        return TrackerEntry(date: .now, trackers: trackers(for: configuration))
    }

    func timeline(for configuration: TrackerIntent, in context: Context) async -> Timeline<TrackerEntry> {
        TrackerEntry.timeline(trackers: trackers(for: configuration))
    }

    private func trackers(for configuration: TrackerIntent) -> [WidgetTracker] {
        let trackers = WidgetSnapshot.read()
        if let trackerID = configuration.tracker?.id {
            return trackers.filter { $0.id.uuidString == trackerID }
        }
        return Array(trackers.prefix(1))
    }
}

struct OverviewProvider: TimelineProvider {
    func placeholder(in context: Context) -> TrackerEntry {
        TrackerEntry.preview()
    }

    func getSnapshot(in context: Context, completion: @escaping (TrackerEntry) -> Void) {
        let entry = context.isPreview ? TrackerEntry.preview() : TrackerEntry(date: .now, trackers: WidgetSnapshot.read())
        completion(entry)
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<TrackerEntry>) -> Void) {
        let trackers = WidgetSnapshot.read()
        let visibleCount = context.family == .systemLarge ? 4 : 2
        let visibleTimeline = TrackerEntry.timeline(trackers: Array(trackers.prefix(visibleCount)))
        let entries = visibleTimeline.entries.map { TrackerEntry(date: $0.date, trackers: trackers) }
        completion(Timeline(entries: entries, policy: visibleTimeline.policy))
    }
}
