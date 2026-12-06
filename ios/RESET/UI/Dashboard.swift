import SwiftUI

struct DashboardView: View {
    private struct NextUp {
        let record: TrackerRecord
        let milestone: Milestone
        let remaining: Int64
        let fraction: Double
    }

    @EnvironmentObject private var store: TrackerStore
    @EnvironmentObject private var celebrated: CelebratedStore
    @AppStorage("reset.compact") private var compact = false
    @AppStorage("reset.seconds") private var showSeconds = false
    @AppStorage("reset.estimates") private var showEstimates = true
    @AppStorage("reset.companion") private var companion = true
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @State private var run: CelebrationRun?
    let addTracker: (Category?) -> Void

    var body: some View {
        ResetScroll {
            if store.activeRecords.isEmpty {
                firstRun
            } else {
                TimelineView(.periodic(from: .now, by: showSeconds ? 1 : 5)) { timeline in
                    dashboard(at: timeline.date)
                }
            }
        }
    }

    private var firstRun: some View {
        VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 16) {
                if companion && dynamicTypeSize >= .xxLarge {
                    // Large text gets the full width; Rilo sits above the end of its bubble.
                    RiloView(mood: .calm, greet: true, interactive: true)
                        .frame(width: 80, height: 80)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                    RiloBubble(text: L10n.text("rilo_hello", L10n.text("rilo_name")), lineLimit: nil)
                } else if companion {
                    HStack(spacing: 6) {
                        RiloView(mood: .calm, greet: true, interactive: true)
                            .frame(width: 96, height: 96)
                        RiloBubble(text: L10n.text("rilo_hello", L10n.text("rilo_name")), tail: .start, lineLimit: nil)
                    }
                } else {
                    Image("ResetMark")
                        .resizable().scaledToFit().frame(width: 56, height: 56)
                        .accessibilityHidden(true)
                }
                Text("first_run_title")
                    .font(.title2.weight(.bold))
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityAddTraits(.isHeader)
            }
            .heroStyle(scene: HeroScene(light: 0.12, seed: 0, horizon: 0.72))
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible())], spacing: 10) {
                ForEach(Category.allCases) { category in
                    Button {
                        addTracker(category)
                    } label: {
                        HStack(spacing: 10) {
                            let accent = ResetColor.trackerAccent(category.defaultColor)
                            Image(systemName: category.symbol)
                                .font(.callout.weight(.medium))
                                .foregroundStyle(accent)
                                .frame(width: 34, height: 34)
                                .background(accent.opacity(0.13), in: RoundedRectangle(cornerRadius: 11))
                                .accessibilityHidden(true)
                            Text(category.label).font(.subheadline.weight(.semibold))
                                .multilineTextAlignment(.leading)
                            Spacer(minLength: 0)
                        }
                        .frame(minHeight: 52)
                        .resetCard(padding: 10)
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("dashboard.firstRun.\(category.iconKey)")
                }
            }
            Label("first_run_private", systemImage: "lock")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .padding(.horizontal, 3)
        }
    }

    private func dashboard(at now: Date) -> some View {
        let rows = store.activeRecords.map { (record: $0, progress: $0.progress(now: now)) }
        let nearest = rows.compactMap { row -> NextUp? in
            guard let next = row.progress.nextMilestone, let start = row.record.activeSession?.startedAt else { return nil }
            let due = start.addingTimeInterval(Double(next.durationSeconds))
            return NextUp(record: row.record, milestone: next, remaining: Int64(due.timeIntervalSince(now).rounded(.up)),
                          fraction: row.progress.milestoneFraction)
        }.min { $0.remaining < $1.remaining }
        let cue = Companion.dashboardCue(records: store.activeRecords, now: now, celebrated: celebrated.values)
        let reached = rows.reduce(0) { count, row in
            count + (row.record.activeSession.map { $0.startedAt <= now } ?? false
                     ? row.record.milestones.filter { $0.durationSeconds <= row.progress.elapsedSeconds }.count : 0)
        }

        return LazyVStack(alignment: .leading, spacing: 14) {
            hero(nearest, cue: cue, reached: reached, seed: (nearest?.record ?? rows.first?.record)?.id.stableSeed ?? 0)
            Text("your_trackers").font(.headline)
                .accessibilityAddTraits(.isHeader)
                .padding(.horizontal, 3)
            ForEach(rows, id: \.record.id) { row in
                let pending = row.record.activeSession.map {
                    row.record.companionCue(now: now, celebratedSeconds: celebrated.values[$0.id] ?? 0).celebration != .none
                } ?? false
                NavigationLink(value: row.record.id) {
                    trackerRow(row.record.tracker, progress: row.progress, pending: pending)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("dashboard.trackers.row")
            }
        }
    }

    private func hero(_ nearest: NextUp?, cue live: CompanionCue, reached: Int, seed: Int) -> some View {
        let cue = CelebrationRun.cue(live, during: run)
        let line = companion && !compact ? Companion.text(cue) : nil
        // A line about another tracker than the one in the headline shows whose it is and leads there.
        // The night and steady lines are about no tracker in particular, so they carry no symbol.
        let other = cue.kind < .night
            ? cue.trackerId.flatMap { id in id == nearest?.record.id ? nil : store.activeRecords.first { $0.id == id } } : nil
        // On the dashboard a reached milestone can be any tracker's, so VoiceOver hears the name first.
        let reachedLine = companion && !compact ? Companion.text(live) : nil
        let owner = store.activeRecords.first { $0.id == live.trackerId }?.tracker.name
        let announcement = reachedLine.map { line in owner.map { "\($0): \(line)" } ?? line }
        return VStack(alignment: .leading, spacing: 12) {
            if let nearest {
                NavigationLink(value: nearest.record.id) {
                    heroTitle(nearest, cue: cue, reached: reached)
                }
                .buttonStyle(.plain)
            } else {
                heroTitle(nil, cue: cue, reached: reached)
            }
            if let line {
                if let other {
                    NavigationLink(value: other.id) { RiloBubble(text: line, leading: other.tracker.symbol) }
                        .buttonStyle(.plain)
                        // Spoken with the tracker's name in front: the symbol alone says nothing to VoiceOver.
                        .accessibilityLabel(Text(verbatim: "\(other.tracker.name): \(Companion.text(cue, spoken: true) ?? line)"))
                } else {
                    RiloBubble(text: line)
                        .accessibilityLabel(Text(verbatim: Companion.text(cue, spoken: true) ?? line))
                }
            }
        }
        .heroStyle(scene: HeroScene(light: nearest.map { 0.12 + 0.88 * $0.fraction } ?? 1, seed: seed),
                   burstKey: run.flatMap { $0.quiet ? nil : $0.key })
        .celebrating(live, run: $run, announcement: announcement)
    }

    private func heroTitle(_ nearest: NextUp?, cue: CompanionCue, reached: Int) -> some View {
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 6) {
                if let nearest {
                    Text("next_up").font(.caption.weight(.semibold)).textCase(.uppercase).tracking(1)
                        .foregroundStyle(ResetColor.mint)
                    Text(L10n.text("time_left", TrackerFormat.remaining(nearest.remaining)))
                        .font(.largeTitle.weight(.semibold)).monospacedDigit()
                        .lineLimit(2).minimumScaleFactor(0.6)
                        .accessibilityLabel(Text(L10n.text("time_left", TrackerFormat.spokenRemaining(nearest.remaining))))
                        .accessibilityAddTraits(.isHeader)
                    Text(L10n.text("recovery_stage_label", TrackerFormat.milestone(nearest.milestone), nearest.record.tracker.name))
                        .font(.subheadline)
                        .foregroundStyle(ResetColor.heroMuted)
                } else {
                    Text("dashboard_heading").font(.title.weight(.semibold))
                        .accessibilityAddTraits(.isHeader)
                    Label("all_milestones_done", systemImage: "checkmark.circle").font(.subheadline)
                        .foregroundStyle(ResetColor.heroMuted)
                }
                if reached > 0 && !compact {
                    Text(L10n.text("reached_milestone_count", reached))
                        .font(.caption.weight(.medium))
                        .padding(.horizontal, 10).padding(.vertical, 5)
                        .background(ResetColor.heroInk.opacity(0.09), in: Capsule())
                        .padding(.top, 4)
                }
            }
            Spacer(minLength: 0)
            RiloRing(fraction: nearest?.fraction, mood: cue.mood, size: compact ? 76 : 104, celebrateKey: run?.key,
                     quiet: run?.quiet ?? false, glyph: nearest?.record.tracker.symbol)
        }
        .contentShape(Rectangle())
    }

    private func trackerRow(_ tracker: Tracker, progress: TrackerProgress, pending: Bool) -> some View {
        let accent = ResetColor.trackerAccent(tracker.color)
        return VStack(alignment: .leading, spacing: compact ? 7 : 12) {
            HStack(spacing: 11) {
                TrackerBadge(tracker: tracker)
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 7) {
                        Text(tracker.name).font(.headline)
                        if pending { Circle().fill(accent).frame(width: 8, height: 8).accessibilityHidden(true) }
                    }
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
                .accessibilityLabel(Text(TrackerFormat.spokenElapsed(progress.elapsedSeconds, showSeconds: showSeconds)))
            if let next = progress.nextMilestone {
                Text(L10n.text("next_milestone_short", TrackerFormat.milestone(next)))
                    .font(.footnote.weight(.medium))
                    .foregroundStyle(.secondary)
                ResetProgressBar(fraction: progress.milestoneFraction, color: accent, label: L10n.text("tracker_next_milestone"))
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
            if !compact, let stage = RecoveryCatalog.progress(for: tracker.category.rawValue, elapsedSeconds: progress.elapsedSeconds).latest {
                Label(stage.title, systemImage: stage.area.symbol)
                    .font(.caption.weight(.medium))
                    .lineLimit(1)
                    .foregroundStyle(stage.area.accent)
                    .padding(.horizontal, 9).padding(.vertical, 5)
                    .background(stage.area.accent.opacity(0.12), in: RoundedRectangle(cornerRadius: 8))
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
