import SwiftUI

struct TrackerDetailView: View {
    @EnvironmentObject private var store: TrackerStore
    @EnvironmentObject private var celebrated: CelebratedStore
    @Environment(\.dismiss) private var dismiss
    @AppStorage("reset.seconds") private var showSeconds = false
    @AppStorage("reset.companion") private var companion = true
    let record: TrackerRecord
    @State private var showsEditor = false
    @State private var showsRestart = false
    @State private var showsJournal = false
    @State private var showsArchive = false
    @State private var showsDelete = false
    @State private var showsError = false
    @State private var run: CelebrationRun?

    private var tracker: Tracker { record.tracker }
    private var archived: Bool { tracker.archivedAt != nil }
    private var archiveAction: String { L10n.text(archived ? "tracker_restore" : "tracker_archive") }

    var body: some View {
        ResetScroll {
            // One clock for the hero and everything below it, so a reached milestone flips everywhere at once.
            TimelineView(.periodic(from: .now, by: showSeconds ? 1 : 5)) { timeline in
                let progress = record.progress(now: timeline.date)
                VStack(alignment: .leading, spacing: 14) {
                    hero(at: timeline.date, progress: progress)
                    if tracker.category == .alcohol { AlcoholWithdrawalNotice().resetCard() }
                    quickActions(at: timeline.date)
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
                RestartPeriodView(record: record, currentStart: active.startedAt)
            }
        }
        .sheet(isPresented: $showsJournal) { JournalEditorView(initial: record.id) }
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

    private func hero(at now: Date, progress: TrackerProgress) -> some View {
        let active = record.activeSession
        // An archived tracker rests: no line, no celebration.
        let live = archived ? CompanionCue(kind: .steady, mood: .sleepy, line: nil)
            : record.companionCue(now: now, celebratedSeconds: active.flatMap { celebrated.values[$0.id] } ?? 0)
        let cue = CelebrationRun.cue(live, during: run)
        let line = companion && (CueKind.restartFresh...CueKind.scheduled).contains(cue.kind) ? Companion.text(cue) : nil
        let scene = HeroScene(
            light: archived ? 0.3 : detailLight(elapsedSeconds: progress.elapsedSeconds, milestoneFraction: progress.milestoneFraction),
            seed: record.id.stableSeed, horizon: 0.84, glowFromEnd: 56, live: !archived
        )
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
                    if archived {
                        Text("tracker_archived_tracker").font(.subheadline).foregroundStyle(ResetColor.heroMuted)
                    }
                }
                Spacer(minLength: 0)
                if companion {
                    RiloView(mood: cue.mood, celebrateKey: run?.key, quiet: run?.quiet ?? false, grounded: false)
                        .frame(width: 56, height: 56)
                }
            }
            StreakTimer(seconds: progress.elapsedSeconds, showSeconds: showSeconds)
                // A new period swaps the digits plainly: nothing counts down.
                .id(active?.id)
                .accessibilityIdentifier("trackerDetail.timer")
            if let active {
                Text(L10n.text(active.startedAt > now ? "tracker_starts_at" : "tracker_started_at",
                               TrackerFormat.date(active.startedAt)))
                    .font(.footnote)
                    .foregroundStyle(ResetColor.heroMuted)
            }
            if let line {
                RiloBubble(text: line, tail: .none)
                    .accessibilityLabel(Text(verbatim: Companion.text(cue, spoken: true) ?? line))
            }
            if let next = progress.nextMilestone {
                progressRow(label: L10n.text("tracker_next_milestone"), value: TrackerFormat.milestone(next),
                            fraction: progress.milestoneFraction, glow: true)
            } else if !record.milestones.isEmpty {
                Label("tracker_all_milestones", systemImage: "checkmark.circle").font(.subheadline)
            }
            if let goal = tracker.targetAt {
                if let fraction = progress.targetFraction {
                    progressRow(label: L10n.text("tracker_goal_progress"), value: fraction == 1
                                ? L10n.text("tracker_goal_reached") : L10n.text("tracker_goal_date", goal.formatted(date: .abbreviated, time: .omitted)),
                                fraction: fraction, glow: false)
                } else {
                    Text("tracker_goal_before_start").font(.footnote).foregroundStyle(ResetColor.heroMuted)
                }
            }
        }
        .heroStyle(scene: scene, burstKey: run.flatMap { $0.quiet ? nil : $0.key })
        .celebrating(live, run: $run, announcement: companion ? Companion.text(live) : nil)
    }

    @ViewBuilder private func quickActions(at now: Date) -> some View {
        if let active = record.activeSession {
            HStack(spacing: 10) {
                Button {
                    showsJournal = true
                } label: {
                    Label("add_journal", systemImage: "square.and.pencil").frame(maxWidth: .infinity, minHeight: 30, maxHeight: .infinity)
                }
                .accessibilityIdentifier("trackerDetail.addJournal")
                // A period that has not begun cannot be followed by a new one: its start is changed in the editor.
                if active.startedAt <= now {
                    Button {
                        showsRestart = true
                    } label: {
                        Label("tracker_restart", systemImage: "arrow.clockwise").frame(maxWidth: .infinity, minHeight: 30, maxHeight: .infinity)
                    }
                    .accessibilityIdentifier("trackerDetail.newSession")
                }
            }
            .font(.subheadline.weight(.semibold))
            .multilineTextAlignment(.center)
            .buttonStyle(.bordered)
            .buttonBorderShape(.roundedRectangle(radius: 14))
            // Both as tall as the one whose label wraps.
            .fixedSize(horizontal: false, vertical: true)
        }
    }

    private func progressRow(label: String, value: String, fraction: Double, glow: Bool) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            MetricLine(label: label, value: value, labelColor: ResetColor.heroMuted)
            ResetProgressBar(fraction: fraction, color: ResetColor.mint, track: ResetColor.mint.opacity(0.16), glow: glow, label: label)
        }
    }

    private func milestones(progress: TrackerProgress) -> some View {
        let reachedCount = record.milestones.filter { $0.durationSeconds <= progress.elapsedSeconds }.count
        return VStack(alignment: .leading, spacing: 10) {
            CardHeader(title: "tracker_milestones", reached: reachedCount, total: record.milestones.count)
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
            // The running period is the longest one, and there is an earlier one to compare it with.
            let isLongest = stats.resetCount > 0 && stats.currentSeconds >= stats.longestSeconds
            MetricLine(label: L10n.text("tracker_longest"), value: TrackerFormat.remaining(stats.longestSeconds),
                       spokenValue: TrackerFormat.spokenRemaining(stats.longestSeconds),
                       valueColor: isLongest ? ResetColor.trackerAccent(tracker.color) : nil)
            MetricLine(label: L10n.text("tracker_total"), value: TrackerFormat.remaining(stats.totalSeconds),
                       spokenValue: TrackerFormat.spokenRemaining(stats.totalSeconds))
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
                    let seconds = Int64(max(0, end.timeIntervalSince(session.startedAt)))
                    VStack(alignment: .leading, spacing: 4) {
                        Text(TrackerFormat.remaining(seconds))
                            .font(.subheadline.weight(.semibold))
                            .accessibilityLabel(Text(TrackerFormat.spokenRemaining(seconds)))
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
    }

    let seconds: Int64
    let showSeconds: Bool
    @Environment(\.dynamicTypeSize) private var dynamicType
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let parts = [
            Digit(id: "tracker_day_digit", value: seconds / 86_400),
            Digit(id: "tracker_hour_digit", value: seconds / 3_600 % 24),
            Digit(id: "tracker_minute_digit", value: seconds / 60 % 60),
            Digit(id: "tracker_second_digit", value: seconds % 60)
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
        .accessibilityLabel(Text(TrackerFormat.spokenElapsed(seconds, showSeconds: showSeconds)))
    }

    private func cell(_ digit: Digit) -> some View {
        // Days, hours and minutes roll upward; seconds swap plainly.
        let rolls = digit.id != "tracker_second_digit" && !reduceMotion
        return VStack(spacing: 3) {
            Text(digit.value.formatted(.number.grouping(.never).precision(.integerLength(2...))))
                .font(.title.weight(.semibold)).monospacedDigit()
                .lineLimit(1).minimumScaleFactor(0.5)
                .contentTransition(rolls ? .numericText(countsDown: false) : .identity)
                .animation(rolls ? .snappy(duration: 0.3) : nil, value: digit.value)
            Text(L10n.text(digit.id)).font(.caption2.weight(.semibold))
                .foregroundStyle(ResetColor.heroMuted)
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 4).padding(.vertical, 12)
        .glassTile()
    }
}

/// A card title with how many of its steps are reached.
private struct CardHeader: View {
    let title: LocalizedStringKey
    let reached: Int
    let total: Int

    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(title).font(.headline)
            Spacer(minLength: 12)
            Text(L10n.text("reached_of_total", reached, total))
                .font(.subheadline).monospacedDigit().foregroundStyle(.secondary)
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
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
                CardHeader(title: "recovery_title", reached: progress.reachedCount, total: progress.stages.count)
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
    @AppStorage("reset.companion") private var companion = true
    let record: TrackerRecord
    let currentStart: Date
    @State private var usesNow = true
    @State private var customStart = Date.now
    @State private var note = ""
    @State private var error: String?
    @State private var showsDiscard = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    VStack(spacing: 10) {
                        if companion {
                            RiloView(mood: .tender, palette: .surface, grounded: false)
                                .frame(width: 56, height: 56)
                        }
                        Text("restart_kind").font(.headline).multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                    .listRowBackground(Color.clear)
                }
                Section("restart_kept_title") {
                    let stats = record.statistics(now: .now)
                    kept("restart_this_period", stats.currentSeconds)
                    kept("tracker_total", stats.totalSeconds)
                    kept("tracker_longest", stats.longestSeconds)
                }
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
                ToolbarItem(placement: .cancellationAction) {
                    Button("cancel") { if note.isEmpty { dismiss() } else { showsDiscard = true } }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("save", action: save)
                        .accessibilityIdentifier("newSession.save")
                        .disabled(note.utf16.count > 2_000)
                }
            }
            .discardConfirmation($showsDiscard, isDirty: !note.isEmpty) { dismiss() }
        }
    }

    private func kept(_ key: String, _ seconds: Int64) -> some View {
        MetricLine(label: L10n.text(key), value: TrackerFormat.remaining(seconds), spokenValue: TrackerFormat.spokenRemaining(seconds))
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
            try store.reset(record.id, startedAt: start, note: trimmed.isEmpty ? nil : trimmed, now: now)
            dismiss()
        } catch { self.error = L10n.text("data_error") }
    }
}

struct MetricLine: View {
    let label: String
    let value: String
    var labelColor: Color = .secondary
    /// What VoiceOver says instead of an abbreviated `value`.
    var spokenValue: String? = nil
    var valueColor: Color? = nil

    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .firstTextBaseline, spacing: 12) {
                Text(label).foregroundStyle(labelColor)
                Spacer(minLength: 0)
                valueText
            }
            VStack(alignment: .leading, spacing: 4) {
                Text(label).foregroundStyle(labelColor)
                valueText
            }
        }
        .font(.subheadline)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(label))
        .accessibilityValue(Text(spokenValue ?? value))
    }

    @ViewBuilder private var valueText: some View {
        if let valueColor { Text(value).fontWeight(.semibold).foregroundStyle(valueColor) }
        else { Text(value).fontWeight(.semibold) }
    }
}

struct EstimateMetrics: View {
    let tracker: Tracker
    let money: Decimal?
    let savedTime: TimeInterval?
    let consumption: Double?

    var body: some View {
        if let money, let currency = tracker.currency {
            MetricLine(label: L10n.text("stats_money"), value: money.formatted(.currency(code: currency)))
        }
        if let savedTime {
            MetricLine(label: L10n.text("tracker_saved_time"), value: TrackerFormat.remaining(Int64(savedTime)),
                       spokenValue: TrackerFormat.spokenRemaining(Int64(savedTime)))
        }
        if let consumption {
            MetricLine(label: L10n.text("stats_consumption"), value: TrackerFormat.consumption(consumption, unit: tracker.consumptionUnit))
        }
    }
}
