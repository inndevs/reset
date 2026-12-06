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
        // SwiftUI ticks the timer. Entries refresh the day count and the labels.
        let dates = WidgetTracker.timelineDates(for: trackers, at: now)
        return Timeline(entries: dates.map { TrackerEntry(date: $0, trackers: trackers) }, policy: .after(now.addingTimeInterval(6 * 3_600)))
    }
}

struct SingleTrackerProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> TrackerEntry {
        .preview()
    }

    func snapshot(for configuration: TrackerIntent, in context: Context) async -> TrackerEntry {
        context.isPreview ? .preview() : TrackerEntry(date: .now, trackers: trackers(for: configuration))
    }

    func timeline(for configuration: TrackerIntent, in context: Context) async -> Timeline<TrackerEntry> {
        TrackerEntry.timeline(trackers: trackers(for: configuration))
    }

    private func trackers(for configuration: TrackerIntent) -> [WidgetTracker] {
        let trackers = WidgetSnapshot.read()
        guard let id = configuration.tracker?.id else { return Array(trackers.prefix(1)) }
        return trackers.filter { $0.id.uuidString == id }
    }
}

struct OverviewProvider: TimelineProvider {
    func placeholder(in context: Context) -> TrackerEntry {
        .preview()
    }

    func getSnapshot(in context: Context, completion: @escaping (TrackerEntry) -> Void) {
        completion(context.isPreview ? .preview() : TrackerEntry(date: .now, trackers: WidgetSnapshot.read()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<TrackerEntry>) -> Void) {
        // Entries follow the trackers on screen; the entry keeps all of them for the "more" line.
        let trackers = WidgetSnapshot.read()
        let timeline = TrackerEntry.timeline(trackers: Array(trackers.prefix(overviewCapacity(context.family))))
        let entries = timeline.entries.map { TrackerEntry(date: $0.date, trackers: trackers) }
        completion(Timeline(entries: entries, policy: timeline.policy))
    }
}

/// How many trackers the overview widget lists.
func overviewCapacity(_ family: WidgetFamily) -> Int {
    family == .systemLarge ? 4 : 2
}
