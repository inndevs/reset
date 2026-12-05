import SwiftUI

struct TrackerDetailView: View {
    @EnvironmentObject private var store: TrackerStore
    @Environment(\.dismiss) private var dismiss
    @AppStorage("reset.seconds") private var showSeconds = false
    let record: TrackerRecord
    @State private var showsEditor = false
    @State private var showsRestart = false
    @State private var showsArchive = false
    @State private var showsDelete = false
    @State private var showsError = false

    private var tracker: Tracker { record.tracker }
    private var archived: Bool { tracker.archivedAt != nil }
    private var archiveAction: String { L10n.text(archived ? "tracker_restore" : "tracker_archive") }

    var body: some View {
        ResetScroll {
            TimelineView(.periodic(from: .now, by: showSeconds ? 1 : 5)) { timeline in
                hero(at: timeline.date)
            }
            if tracker.category == .alcohol { AlcoholWithdrawalNotice().resetCard() }
            TimelineView(.periodic(from: .now, by: 30)) { timeline in
                let progress = record.progress(now: timeline.date)
                VStack(spacing: 14) {
                    RecoveryCard(category: tracker.category, elapsedSeconds: progress.elapsedSeconds)
                    milestones(progress: progress)
                    records(at: timeline.date)
                }
            }
            history
            notes
            Button(action: { showsArchive = true }) {
                Label(archiveAction, systemImage: archived ? "arrow.uturn.backward" : "archivebox")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
            .padding(.top, 4)
            .accessibilityIdentifier("trackerDetail.archive")
            Button(role: .destructive, action: { showsDelete = true }) {
                Label("tracker_delete", systemImage: "trash")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
            .accessibilityIdentifier("trackerDetail.delete")
        }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button("tracker_detail_edit") { showsEditor = true }
                    .accessibilityIdentifier("trackerDetail.edit")
            }
        }
        .sheet(isPresented: $showsEditor) { TrackerEditorView(record: record) }
        .sheet(isPresented: $showsRestart) {
            if let active = record.activeSession {
                RestartPeriodView(trackerID: record.id, currentStart: active.startedAt)
            }
        }
        .alert(archiveAction, isPresented: $showsArchive) {
            Button("cancel", role: .cancel) {}
            Button(archiveAction, role: archived ? nil : .destructive) {
                do {
                    try store.setArchived(record.id, archived: !archived)
                    dismiss()
                } catch { showsError = true }
            }
        } message: { Text(L10n.text(archived ? "tracker_restore_help" : "tracker_archive_help")) }
        .alert("tracker_delete", isPresented: $showsDelete) {
            Button("delete", role: .destructive) {
                do {
                    try store.deleteTracker(record.id)
                    dismiss()
                } catch { showsError = true }
            }
            Button("cancel", role: .cancel) {}
        } message: { Text("tracker_delete_help") }
        .dataErrorAlert($showsError)
    }

    private func hero(at now: Date) -> some View {
        let progress = record.progress(now: now)
        return VStack(alignment: .leading, spacing: 16) {
            HStack(spacing: 12) {
                Image(systemName: tracker.symbol)
                    .font(.title3)
                    .foregroundStyle(ResetColor.mint)
                    .frame(width: 44, height: 44)
                    .background(ResetColor.mint.opacity(0.13), in: RoundedRectangle(cornerRadius: 13))
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 3) {
                    Text(tracker.name).font(.title2.weight(.semibold))
                        .accessibilityAddTraits(.isHeader)
                    Text(L10n.text(archived ? "tracker_archived_tracker" : "tracker_current_period"))
                        .font(.subheadline)
                        .foregroundStyle(ResetColor.heroMuted)
                }
            }
            StreakTimer(seconds: progress.elapsedSeconds, showSeconds: showSeconds)
                .accessibilityIdentifier("trackerDetail.timer")
            if let active = record.activeSession {
                Text(L10n.text(active.startedAt > now ? "tracker_starts_at" : "tracker_started_at",
                               TrackerFormat.date(active.startedAt)))
                    .font(.footnote)
                    .foregroundStyle(ResetColor.heroMuted)
            }
            if let next = progress.nextMilestone {
                progressRow(label: L10n.text("tracker_next_milestone"), value: TrackerFormat.milestone(next),
                            fraction: progress.milestoneFraction)
            } else if !record.milestones.isEmpty {
                Label("tracker_all_milestones", systemImage: "checkmark.circle").font(.subheadline)
            }
            if let goal = tracker.targetAt {
                if let fraction = progress.targetFraction {
                    progressRow(label: L10n.text("tracker_goal_progress"), value: fraction == 1
                                ? L10n.text("tracker_goal_reached") : L10n.text("tracker_goal_date", goal.formatted(date: .abbreviated, time: .omitted)),
                                fraction: fraction)
                } else {
                    Text("tracker_goal_before_start").font(.footnote).foregroundStyle(ResetColor.heroMuted)
                }
            }
            if record.activeSession != nil {
                Button {
                    showsRestart = true
                } label: {
                    Label("tracker_restart", systemImage: "arrow.clockwise")
                        .font(.subheadline.weight(.semibold))
                        .padding(.horizontal, 12).padding(.vertical, 10)
                        .overlay { RoundedRectangle(cornerRadius: 13).strokeBorder(ResetColor.mint.opacity(0.6)) }
                }
                .buttonStyle(.plain)
                .foregroundStyle(ResetColor.mint)
                .accessibilityIdentifier("trackerDetail.newSession")
            }
        }
        .heroStyle()
    }

    private func progressRow(label: String, value: String, fraction: Double) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            MetricLine(label: label, value: value, labelColor: ResetColor.heroMuted)
            ProgressView(value: fraction)
                .tint(ResetColor.mint)
                .accessibilityLabel(Text(label))
        }
    }

    private func milestones(progress: TrackerProgress) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("tracker_milestones").font(.headline).accessibilityAddTraits(.isHeader)
            if record.milestones.isEmpty {
                Text("tracker_milestone_none").font(.subheadline).foregroundStyle(.secondary)
            } else {
                ForEach(record.milestones.sorted { $0.durationSeconds < $1.durationSeconds }) { milestone in
                    let reached = milestone.durationSeconds <= progress.elapsedSeconds
                    HStack(alignment: .top, spacing: 9) {
                        Image(systemName: reached ? "checkmark.circle.fill" : "circle")
                            .foregroundStyle(reached ? ResetColor.trackerAccent(tracker.color) : .secondary)
                            .accessibilityHidden(true)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(TrackerFormat.milestone(milestone)).font(.subheadline.weight(.medium))
                                .accessibilityLabel(Text(reached ? L10n.text("event_milestone", TrackerFormat.milestone(milestone))
                                                         : TrackerFormat.milestone(milestone)))
                            if !milestone.title.isEmpty {
                                Text(TrackerFormat.duration(milestone.durationSeconds)).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        Spacer(minLength: 0)
                        if let active = record.activeSession {
                            let date = active.startedAt.addingTimeInterval(Double(milestone.durationSeconds))
                            Text(date.formatted(date: .abbreviated, time: .omitted))
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
            }
        }
        .resetCard()
    }

    private func records(at now: Date) -> some View {
        let stats = record.statistics(now: now)
        return VStack(alignment: .leading, spacing: 10) {
            Text("tracker_records").font(.headline).accessibilityAddTraits(.isHeader)
            MetricLine(label: L10n.text("tracker_longest"), value: TrackerFormat.remaining(stats.longestSeconds))
            MetricLine(label: L10n.text("tracker_total"), value: TrackerFormat.remaining(stats.totalSeconds))
            EstimateMetrics(tracker: tracker, money: stats.savedMoney, savedTime: stats.savedTime, consumption: stats.avoidedConsumption)
        }
        .resetCard()
    }

    private var history: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("tracker_history").font(.headline).accessibilityAddTraits(.isHeader)
            let completed = record.sessions.filter { $0.endedAt != nil }.sorted { $0.startedAt > $1.startedAt }
            if completed.isEmpty {
                Text("tracker_history_empty").font(.subheadline).foregroundStyle(.secondary)
            }
            ForEach(completed) { session in
                if let end = session.endedAt {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(TrackerFormat.remaining(Int64(max(0, end.timeIntervalSince(session.startedAt)))))
                            .font(.subheadline.weight(.semibold))
                        Text(L10n.text("tracker_history_range", TrackerFormat.date(session.startedAt), TrackerFormat.date(end)))
                            .font(.caption).foregroundStyle(.secondary)
                        if let note = session.note { Text(note).font(.subheadline) }
                    }
                }
            }
        }
        .resetCard()
    }

    @ViewBuilder private var notes: some View {
        if !record.journalEntries.isEmpty {
            VStack(alignment: .leading, spacing: 9) {
                Text("tracker_notes").font(.headline).accessibilityAddTraits(.isHeader)
                ForEach(record.journalEntries.sorted { $0.createdAt > $1.createdAt }) { entry in
                    Text(TrackerFormat.date(entry.createdAt)).font(.caption).foregroundStyle(.secondary)
                    Text(entry.content).font(.subheadline)
                }
            }
            .resetCard()
        }
    }
}

private struct StreakTimer: View {
    struct Digit: Identifiable {
        let id: String
        let value: Int64
        let plural: String
    }

    let seconds: Int64
    let showSeconds: Bool
    @Environment(\.dynamicTypeSize) private var dynamicType

    var body: some View {
        let parts = [
            Digit(id: "tracker_day_digit", value: seconds / 86_400, plural: "tracker_days"),
            Digit(id: "tracker_hour_digit", value: seconds / 3_600 % 24, plural: "tracker_hours"),
            Digit(id: "tracker_minute_digit", value: seconds / 60 % 60, plural: "tracker_minutes"),
            Digit(id: "tracker_second_digit", value: seconds % 60, plural: "tracker_seconds")
        ]
        let digits = showSeconds ? parts : Array(parts.prefix(3))
        let minimum = dynamicType.isAccessibilitySize ? 108.0 : 61.0
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 7) {
                ForEach(digits) { digit in
                    cell(digit).frame(minWidth: minimum)
                }
            }
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 7) {
                ForEach(digits, content: cell)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(digits.map { L10n.text($0.plural, Int($0.value)) }.formatted(.list(type: .and))))
    }

    private func cell(_ digit: Digit) -> some View {
        VStack(spacing: 3) {
            Text(digit.value.formatted(.number.grouping(.never).precision(.integerLength(2...))))
                .font(.title.weight(.semibold)).monospacedDigit()
                .lineLimit(1).minimumScaleFactor(0.5)
            Text(L10n.text(digit.id)).font(.caption2.weight(.semibold))
                .foregroundStyle(ResetColor.heroMuted)
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 4).padding(.vertical, 9)
        .background(ResetColor.heroMuted.opacity(0.12), in: RoundedRectangle(cornerRadius: 12))
    }
}

private struct RecoveryCard: View {
    let category: Category
    let elapsedSeconds: Int64
    @State private var area: RecoveryArea?
    @State private var expanded = false

    var body: some View {
        let progress = RecoveryCatalog.progress(for: category.rawValue, elapsedSeconds: elapsedSeconds)
        if !progress.stages.isEmpty {
            VStack(alignment: .leading, spacing: 12) {
                Text("recovery_title").font(.headline).accessibilityAddTraits(.isHeader)
                ProgressView(value: Double(progress.reachedCount), total: Double(progress.stages.count))
                    .accessibilityLabel(Text("recovery_title"))
                    .accessibilityValue(Text(L10n.text("reached_of_total", progress.reachedCount, progress.stages.count)))
                Picker("recovery_title", selection: $area) {
                    Text("recovery_all").tag(nil as RecoveryArea?)
                    ForEach(RecoveryArea.allCases.filter { area in progress.stages.contains { $0.area == area } }, id: \.self) { candidate in
                        Text(candidate.label).tag(candidate as RecoveryArea?)
                    }
                }
                .pickerStyle(.segmented)
                let visible = progress.stages.filter { area == nil || $0.area == area }
                let reached = visible.filter { $0.afterSeconds <= elapsedSeconds }
                let next = visible.first { $0.afterSeconds > elapsedSeconds }
                let summary = Array(reached.suffix(2)) + (next.map { [$0] } ?? [])
                ForEach(expanded ? visible : summary) { stage in
                    stageRow(stage, isNext: stage.id == next?.id)
                }
                if visible.count > summary.count {
                    Button(L10n.text(expanded ? "show_less" : "show_all")) { expanded.toggle() }
                        .font(.subheadline.weight(.semibold))
                }
                Text("recovery_disclaimer").font(.caption).foregroundStyle(.secondary)
            }
            .resetCard()
        }
    }

    private func stageRow(_ stage: RecoveryStage, isNext: Bool) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            if isNext { Text("next_up").font(.caption.weight(.semibold)).foregroundStyle(ResetColor.accent) }
            Label {
                Text(stage.title).font(.subheadline.weight(.semibold))
            } icon: {
                Image(systemName: stage.area.symbol).foregroundStyle(stage.area.accent)
            }
            Text(L10n.text("recovery_stage_label", stage.area.label, stage.timeLabel))
                .font(.caption).foregroundStyle(.secondary)
            Text(stage.detail).font(.subheadline)
        }
        .padding(.vertical, 4)
    }
}

private struct RestartPeriodView: View {
    @EnvironmentObject private var store: TrackerStore
    @Environment(\.dismiss) private var dismiss
    let trackerID: UUID
    let currentStart: Date
    @State private var usesNow = true
    @State private var customStart = Date.now
    @State private var note = ""
    @State private var error: String?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Toggle("tracker_restart_now", isOn: $usesNow)
                    if !usesNow { DatePicker("tracker_restart_timestamp", selection: $customStart, in: ...Date.now) }
                    TextField("tracker_restart_note", text: $note, axis: .vertical)
                        .lineLimit(3...7)
                        .accessibilityIdentifier("newSession.note")
                } footer: { Text("tracker_restart_help") }
                if let error { Section { Text(error).font(.footnote).foregroundStyle(.red) } }
            }
            .navigationTitle(L10n.text("tracker_restart"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("save", action: save)
                        .accessibilityIdentifier("newSession.save")
                        .disabled(note.utf16.count > 2_000)
                }
            }
        }
    }

    private func save() {
        let now = Date.now
        let start = usesNow ? now : customStart
        guard start > currentStart, start <= now else {
            error = L10n.text(usesNow ? "tracker_restart_wait" : "tracker_restart_error")
            return
        }
        let trimmed = note.trimmingCharacters(in: .whitespacesAndNewlines)
        do {
            try store.reset(trackerID, startedAt: start, note: trimmed.isEmpty ? nil : trimmed, now: now)
            dismiss()
        } catch { self.error = L10n.text("data_error") }
    }
}

struct MetricLine: View {
    let label: String
    let value: String
    var labelColor: Color = .secondary

    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .firstTextBaseline, spacing: 12) {
                Text(label).foregroundStyle(labelColor)
                Spacer(minLength: 0)
                Text(value).fontWeight(.semibold)
            }
            VStack(alignment: .leading, spacing: 4) {
                Text(label).foregroundStyle(labelColor)
                Text(value).fontWeight(.semibold)
            }
        }
        .font(.subheadline)
        .accessibilityElement(children: .combine)
    }
}

struct EstimateMetrics: View {
    let tracker: Tracker
    let money: Decimal?
    let savedTime: TimeInterval?
    let consumption: Double?

    var body: some View {
        if let money, let currency = tracker.currency {
            MetricLine(label: L10n.text("stats_money"), value: TrackerFormat.money(money, currency: currency))
        }
        if let savedTime {
            MetricLine(label: L10n.text("tracker_saved_time"), value: TrackerFormat.remaining(Int64(savedTime)))
        }
        if let consumption {
            MetricLine(label: L10n.text("stats_consumption"), value: TrackerFormat.consumption(consumption, unit: tracker.consumptionUnit))
        }
    }
}
