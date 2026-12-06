import SwiftUI
import WidgetKit

@main
struct ResetWidgets: WidgetBundle {
    var body: some Widget {
        CompactWidget()
        ProgressWidget()
        OverviewWidget()
    }
}

private struct CompactWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "ResetCompact", intent: TrackerIntent.self, provider: SingleTrackerProvider()) { entry in
            TrackerWidgetView(entry: entry, showsProgress: false)
        }
        .configurationDisplayName(Text(verbatim: L10n.text("widget_compact_name")))
        .description(Text(verbatim: L10n.text("widget_compact_description")))
        .supportedFamilies([.systemSmall])
    }
}

private struct ProgressWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "ResetProgress", intent: TrackerIntent.self, provider: SingleTrackerProvider()) { entry in
            TrackerWidgetView(entry: entry, showsProgress: true)
        }
        .configurationDisplayName(Text(verbatim: L10n.text("widget_progress_name")))
        .description(Text(verbatim: L10n.text("widget_progress_description")))
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

private struct OverviewWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "ResetOverview", provider: OverviewProvider()) { entry in
            OverviewWidgetView(entry: entry)
        }
        .configurationDisplayName(Text(verbatim: L10n.text("widget_overview_name")))
        .description(Text(verbatim: L10n.text("widget_overview_description")))
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct TrackerWidgetView: View {
    let entry: TrackerEntry
    let showsProgress: Bool

    @Environment(\.widgetFamily) private var family

    var body: some View {
        Group {
            if let tracker = entry.trackers.first {
                VStack(alignment: .leading, spacing: showsProgress ? 4 : 6) {
                    Text(verbatim: tracker.name)
                        .font(.subheadline.weight(.semibold))
                        .lineLimit(1)
                    Spacer(minLength: 0)
                    TrackerTime(tracker: tracker, date: entry.date)
                        .font(.title2.weight(.semibold))
                    if showsProgress {
                        milestone(for: tracker)
                            .layoutPriority(1)
                    }
                    if showsProgress || family == .systemSmall {
                        Spacer(minLength: 0)
                        RecoveryLine(tracker: tracker, date: entry.date, showsNext: showsProgress)
                    }
                }
                .privacySensitive()
            } else {
                EmptyWidget(message: L10n.text("widget_choose"))
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .widgetURL(entry.trackers.first?.url ?? dashboardURL)
        .resetWidgetBackground()
    }

    @ViewBuilder
    private func milestone(for tracker: WidgetTracker) -> some View {
        if let reached = tracker.recentMilestone(at: entry.date) {
            // For a day the widget stays on the milestone that was just reached.
            ProgressView(value: 1) {
                milestoneLabel(L10n.text("event_milestone", reached.title.isEmpty ? durationLabel(reached.duration) : reached.title))
            }
            .tint(WidgetPalette.mint)
        } else if let next = tracker.nextMilestone(at: entry.date) {
            let previous = tracker.milestones.last { $0.duration < next.duration }?.duration ?? 0
            let start = tracker.startedAt.addingTimeInterval(previous)
            let end = tracker.startedAt.addingTimeInterval(next.duration)
            let label = L10n.text("widget_next", next.title.isEmpty ? durationLabel(next.duration) : next.title)
            if start < end {
                ProgressView(timerInterval: start...end, countsDown: false) {
                    milestoneLabel(label)
                } currentValueLabel: {
                    EmptyView()
                }
                .tint(WidgetPalette.mint)
            } else {
                milestoneLabel(label)
            }
        } else if tracker.milestones.isEmpty {
            milestoneLabel(L10n.text("widget_no_milestones"))
        } else {
            ProgressView(value: 1) {
                milestoneLabel(L10n.text("widget_milestones_complete"))
            }
            .tint(WidgetPalette.mint)
        }
    }

    private func milestoneLabel(_ label: String) -> some View {
        Text(verbatim: label)
            .font(.caption.weight(.medium))
            .foregroundStyle(WidgetPalette.mint)
            .lineLimit(1)
    }

    private func durationLabel(_ duration: TimeInterval) -> String {
        let formatter = DateComponentsFormatter()
        formatter.allowedUnits = [.day, .hour, .minute, .second]
        formatter.maximumUnitCount = 2
        formatter.unitsStyle = .abbreviated
        return formatter.string(from: duration) ?? ""
    }
}

private struct OverviewWidgetView: View {
    let entry: TrackerEntry

    @Environment(\.widgetFamily) private var family

    var body: some View {
        Group {
            if entry.trackers.isEmpty {
                EmptyWidget(message: L10n.text("widget_empty"))
            } else {
                let capacity = family == .systemLarge ? 4 : 2
                let visible = entry.trackers.prefix(capacity)
                let remaining = entry.trackers.count - visible.count
                VStack(alignment: .leading, spacing: 7) {
                    Text("RESET")
                        .font(.caption.weight(.bold))
                        .tracking(2)
                        .foregroundStyle(WidgetPalette.mint)
                        .widgetAccentable()
                    Spacer(minLength: 0)
                    ForEach(visible) { tracker in
                        if let url = tracker.url {
                            Link(destination: url) {
                                row(for: tracker)
                            }
                        } else {
                            row(for: tracker)
                        }
                    }
                    if remaining > 0 {
                        Text(verbatim: L10n.text("widget_more", Int64(remaining)))
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(WidgetPalette.muted)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 0)
                }
                .privacySensitive()
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .widgetURL(dashboardURL)
        .resetWidgetBackground()
    }

    private func row(for tracker: WidgetTracker) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 8) {
                Text(verbatim: tracker.name)
                    .font(.subheadline.weight(.medium))
                    .lineLimit(1)
                Spacer(minLength: 0)
                TrackerTime(tracker: tracker, date: entry.date)
                    .font(.subheadline.weight(.semibold))
                    .fixedSize(horizontal: true, vertical: false)
            }
            if family == .systemLarge {
                RecoveryLine(tracker: tracker, date: entry.date, showsNext: true)
            }
        }
    }
}

private struct TrackerTime: View {
    let tracker: WidgetTracker
    let date: Date

    @Environment(\.layoutDirection) private var direction

    var body: some View {
        Group {
            if tracker.startedAt <= date {
                let days = Int64((date.timeIntervalSince(tracker.startedAt) / 86_400).rounded(.down))
                if days == 0 {
                    Text(tracker.startedAt, style: .timer)
                } else {
                    // The timer style has no days: count them and let the rest of the day tick.
                    let dayStart = tracker.startedAt.addingTimeInterval(Double(days) * 86_400)
                    // Under one hour the timer reads M:SS, under ten minutes with a single minute digit;
                    // the prefix keeps it H:MM:SS.
                    let hours = direction != .leftToRight || date >= dayStart.addingTimeInterval(3_600) ? ""
                        : date < dayStart.addingTimeInterval(600) ? "0:0" : "0:"
                    Text(verbatim: L10n.text("widget_days", days) + " " + hours) + Text(dayStart, style: .timer)
                }
            } else {
                Text("0:00")
            }
        }
        .monospacedDigit()
        .lineLimit(1)
        .minimumScaleFactor(0.65)
        .widgetAccentable()
    }
}

private struct RecoveryLine: View {
    let tracker: WidgetTracker
    let date: Date
    let showsNext: Bool

    var body: some View {
        let elapsed = Int64(max(0, date.timeIntervalSince(tracker.startedAt)).rounded(.down))
        let progress = RecoveryCatalog.progress(for: tracker.category, elapsedSeconds: elapsed)
        if let stage = progress.latest {
            caption(stage.title, systemImage: "checkmark.circle")
        } else if showsNext, let stage = progress.next {
            caption(L10n.text("widget_next", stage.title), systemImage: "clock")
        }
    }

    private func caption(_ title: String, systemImage: String) -> some View {
        Label {
            Text(verbatim: title)
                .lineLimit(1)
        } icon: {
            Image(systemName: systemImage)
        }
        .font(.caption2)
        .foregroundStyle(WidgetPalette.muted)
    }
}

private struct EmptyWidget: View {
    let message: String

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("RESET")
                .font(.headline.weight(.bold))
                .tracking(2)
                .foregroundStyle(WidgetPalette.mint)
                .widgetAccentable()
            Text(verbatim: message)
                .font(.caption)
                .foregroundStyle(WidgetPalette.muted)
        }
    }
}

private let dashboardURL = URL(string: "inndevs-reset://dashboard")

private enum WidgetPalette {
    static let surface = Color(red: 0.07, green: 0.16, blue: 0.14)
    static let ink = Color(red: 0.96, green: 0.98, blue: 0.96)
    static let mint = Color(red: 0.64, green: 0.91, blue: 0.82)
    static let muted = Color(red: 0.74, green: 0.83, blue: 0.79)
}

private extension View {
    func resetWidgetBackground() -> some View {
        foregroundStyle(WidgetPalette.ink)
            .containerBackground(for: .widget) { WidgetPalette.surface }
    }
}
