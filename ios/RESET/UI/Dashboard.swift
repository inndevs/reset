import SwiftUI

struct DashboardView: View {
    @EnvironmentObject private var store: TrackerStore
    @AppStorage("reset.compact") private var compact = false
    @AppStorage("reset.seconds") private var showSeconds = false
    @AppStorage("reset.estimates") private var showEstimates = true
    let addTracker: () -> Void

    var body: some View {
        ResetScroll {
            if store.activeRecords.isEmpty {
                emptyDashboard
            } else {
                TimelineView(.periodic(from: .now, by: showSeconds ? 1 : 5)) { timeline in
                    dashboard(at: timeline.date)
                }
            }
        }
    }

    private var emptyDashboard: some View {
        VStack(alignment: .leading, spacing: 15) {
            Image("ResetMark")
                .resizable().scaledToFit().frame(width: 56, height: 56)
                .accessibilityHidden(true)
            Text("dashboard_first_steps")
                .font(.largeTitle.weight(.semibold))
                .accessibilityAddTraits(.isHeader)
            Button(action: addTracker) {
                Label("add_tracker", systemImage: "plus")
                    .font(.headline)
                    .foregroundStyle(ResetColor.color(0x103D30))
                    .padding(.horizontal, 15).padding(.vertical, 11)
                    .background(ResetColor.mint, in: RoundedRectangle(cornerRadius: 13))
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("dashboard.empty.addTracker")
        }
        .heroStyle()
    }

    private func dashboard(at now: Date) -> some View {
        let rows = store.activeRecords.map { (record: $0, progress: $0.progress(now: now)) }
        let nearest = rows.compactMap { row -> (TrackerRecord, Milestone, Int64, Double)? in
            guard let next = row.progress.nextMilestone, let start = row.record.activeSession?.startedAt else { return nil }
            let due = start.addingTimeInterval(Double(next.durationSeconds))
            let remaining = Int64(due.timeIntervalSince(now).rounded(.up))
            return (row.record, next, remaining, row.progress.milestoneFraction)
        }.min { $0.2 < $1.2 }

        return LazyVStack(alignment: .leading, spacing: 14) {
            if let (record, milestone, remaining, fraction) = nearest {
                NavigationLink(value: record.id) {
                    VStack(alignment: .leading, spacing: 11) {
                        Text("dashboard_heading").font(.title2.weight(.semibold))
                            .accessibilityAddTraits(.isHeader)
                        Text(L10n.text("next_milestone_short", TrackerFormat.milestone(milestone)))
                            .font(.title3.weight(.semibold))
                        Text(L10n.text("recovery_stage_label", record.tracker.name,
                                       L10n.text("time_left", TrackerFormat.remaining(remaining))))
                            .font(.subheadline)
                            .foregroundStyle(ResetColor.heroMuted)
                        ProgressView(value: fraction)
                            .tint(ResetColor.mint)
                            .accessibilityLabel(Text("tracker_next_milestone"))
                            .accessibilityValue(Text(fraction.formatted(.percent.precision(.fractionLength(0)))))
                    }
                    .heroStyle()
                }
                .buttonStyle(.plain)
            }

            Text("your_trackers").font(.headline)
                .accessibilityAddTraits(.isHeader)
                .padding(.horizontal, 3)
            ForEach(rows, id: \.record.id) { row in
                NavigationLink(value: row.record.id) {
                    trackerRow(row.record.tracker, progress: row.progress)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("dashboard.trackers.row")
            }
        }
    }

    private func trackerRow(_ tracker: Tracker, progress: TrackerProgress) -> some View {
        VStack(alignment: .leading, spacing: compact ? 7 : 12) {
            HStack(spacing: 11) {
                TrackerBadge(tracker: tracker)
                VStack(alignment: .leading, spacing: 2) {
                    Text(tracker.name).font(.headline)
                    if !compact && tracker.name != tracker.category.label {
                        Text(tracker.category.label).font(.caption).foregroundStyle(.secondary)
                    }
                }
                Spacer(minLength: 3)
                Image(systemName: "chevron.forward").font(.caption.weight(.semibold))
                    .foregroundStyle(.tertiary)
                    .accessibilityHidden(true)
            }
            Text(TrackerFormat.elapsed(progress.elapsedSeconds, showSeconds: showSeconds))
                .font(compact ? .title3.weight(.semibold) : .title.weight(.semibold))
                .monospacedDigit()
                .contentTransition(.numericText())
            if let next = progress.nextMilestone {
                Text(L10n.text("next_milestone_short", TrackerFormat.milestone(next)))
                    .font(.footnote.weight(.medium))
                    .foregroundStyle(.secondary)
                ProgressView(value: progress.milestoneFraction)
                    .tint(ResetColor.trackerAccent(tracker.color))
                    .accessibilityLabel(Text("tracker_next_milestone"))
            } else if progress.milestoneFraction == 1 {
                Label("all_milestones_done", systemImage: "checkmark.circle")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            if let goal = progress.targetFraction, !compact {
                Text(L10n.text("goal_progress", goal.formatted(.percent.precision(.fractionLength(0)))))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            if showEstimates && !compact {
                estimates(tracker, progress: progress)
            }
        }
        .resetCard(padding: compact ? 13 : 17)
    }

    @ViewBuilder private func estimates(_ tracker: Tracker, progress: TrackerProgress) -> some View {
        let money = progress.savedMoney.flatMap { amount in
            tracker.currency.map { L10n.text("money_saved_short", TrackerFormat.money(amount, currency: $0)) }
        }
        let time = progress.savedTime.map {
            L10n.text("time_saved_short", TrackerFormat.remaining(Int64($0)))
        }
        let use = progress.avoidedConsumption.map {
            L10n.text("consumption_avoided_short", $0.formatted(.number.precision(.fractionLength(0...1))),
                      tracker.consumptionUnit ?? "")
        }
        let values = [money, time, use].compactMap { $0 }
        if !values.isEmpty {
            Text(values.joined(separator: " · "))
                .font(.footnote)
                .foregroundStyle(.secondary)
        }
    }
}

extension View {
    func heroStyle() -> some View {
        self.foregroundStyle(ResetColor.heroInk)
            .padding(22)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(ResetColor.hero, in: RoundedRectangle(cornerRadius: 29))
    }
}
