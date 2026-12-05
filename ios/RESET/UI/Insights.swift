import SwiftUI

struct StatisticsView: View {
    @EnvironmentObject private var store: TrackerStore
    @State private var period: StatisticsPeriod = .all

    var body: some View {
        ResetScroll {
            if store.records.isEmpty {
                ContentUnavailableView {
                    Label("tab_statistics", systemImage: "chart.bar.xaxis")
                } description: { Text("stats_empty") }
            } else {
                Picker("reporting_period", selection: $period) {
                    ForEach(StatisticsPeriod.allCases) { option in
                        Text(L10n.text("period_\(option.rawValue)")).tag(option)
                    }
                }
                .pickerStyle(.menu)
                TimelineView(.periodic(from: .now, by: 30)) { context in
                    LazyVStack(spacing: 14) {
                        ForEach(store.records) { record in
                            NavigationLink(value: record.id) {
                                statisticsCard(record: record, now: context.date)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
        }
    }

    private func statisticsCard(record: TrackerRecord, now: Date) -> some View {
        let stats = record.statistics(now: now, period: period)
        let tracker = record.tracker
        return VStack(alignment: .leading, spacing: 11) {
            HStack(spacing: 10) {
                TrackerBadge(tracker: tracker)
                Text(tracker.name).font(.headline).accessibilityAddTraits(.isHeader)
                Spacer(minLength: 0)
                Image(systemName: "chevron.forward").font(.caption.weight(.semibold))
                    .foregroundStyle(.tertiary)
                    .accessibilityHidden(true)
            }
            MetricLine(label: L10n.text("stats_current"), value: TrackerFormat.elapsed(stats.currentSeconds))
            MetricLine(label: L10n.text("stats_longest"), value: TrackerFormat.remaining(stats.longestSeconds))
            MetricLine(label: L10n.text("stats_total"), value: TrackerFormat.remaining(stats.totalSeconds))
            MetricLine(label: L10n.text("stats_resets"), value: stats.resetCount.formatted())
            if let fraction = stats.abstinenceFraction {
                MetricLine(label: L10n.text("stats_fraction"), value: fraction.formatted(.percent.precision(.fractionLength(0))))
                ProgressView(value: fraction)
                    .tint(ResetColor.trackerAccent(tracker.color))
                    .accessibilityLabel(Text("stats_fraction"))
            }
            EstimateMetrics(tracker: tracker, money: stats.savedMoney, savedTime: stats.savedTime, consumption: stats.avoidedConsumption)
        }
        .resetCard()
    }
}

struct TrackerTimelineView: View {
    @EnvironmentObject private var store: TrackerStore
    @State private var selected: UUID?
    @State private var pendingDelete: UUID?
    @State private var showsDelete = false
    @State private var showsJournal = false
    @State private var showsError = false

    private var filteredRecords: [TrackerRecord] {
        guard let selected else { return store.records }
        return store.records.filter { $0.id == selected }
    }

    var body: some View {
        ResetScroll {
            if !store.records.isEmpty {
                HStack {
                    Picker("your_trackers", selection: $selected) {
                        Text("all_trackers").tag(nil as UUID?)
                        ForEach(store.records) { Text($0.tracker.name).tag($0.id as UUID?) }
                    }
                    .pickerStyle(.menu)
                    Spacer(minLength: 0)
                    Button {
                        showsJournal = true
                    } label: { Label("add_journal", systemImage: "square.and.pencil") }
                        .labelStyle(.iconOnly)
                        .buttonStyle(.bordered)
                        .accessibilityIdentifier("timeline.addJournal")
                }
            }
            TimelineView(.periodic(from: .now, by: 30)) { context in
                timeline(at: context.date)
            }
        }
        .onChange(of: store.records.map(\.id)) { _, ids in
            if let selected, !ids.contains(selected) { self.selected = nil }
        }
        .sheet(isPresented: $showsJournal) {
            if let initial = selected ?? store.records.first?.id {
                JournalEditorView(initial: initial)
            }
        }
        .alert("delete_journal", isPresented: $showsDelete) {
            Button("delete", role: .destructive, action: deleteEntry)
            Button("cancel", role: .cancel) { pendingDelete = nil }
        }
        .dataErrorAlert($showsError)
    }

    @ViewBuilder private func timeline(at now: Date) -> some View {
        let events = TimelineEntry.events(records: filteredRecords, now: now)
        let calendar = Calendar.current
        let groups = Dictionary(grouping: events) { calendar.startOfDay(for: $0.date) }
        if groups.isEmpty {
            ContentUnavailableView {
                Label("tab_timeline", systemImage: "calendar")
            } description: { Text("timeline_empty") }
        } else {
            LazyVStack(alignment: .leading, spacing: 15) {
                ForEach(groups.keys.sorted(by: >), id: \.self) { date in
                    Text(date.formatted(date: .complete, time: .omitted))
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .accessibilityAddTraits(.isHeader)
                    LazyVStack(alignment: .leading, spacing: 11) {
                        ForEach(groups[date] ?? []) { entry in
                            entryRow(entry)
                        }
                    }
                    .resetCard()
                }
            }
        }
    }

    private func entryRow(_ entry: TimelineEntry) -> some View {
        let accent = entry.stage?.area.accent ?? ResetColor.trackerAccent(entry.tracker.color)
        return HStack(alignment: .top, spacing: 8) {
            NavigationLink(value: entry.tracker.id) {
                HStack(alignment: .top, spacing: 10) {
                    Image(systemName: entry.symbol)
                        .font(.body.weight(.medium))
                        .foregroundStyle(accent)
                        .frame(width: 38, height: 38)
                        .background(accent.opacity(0.13), in: Circle())
                        .accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(entry.title).font(.subheadline.weight(.semibold))
                        Text(entry.context).font(.caption).foregroundStyle(.secondary)
                        if let note = entry.note { Text(note).font(.subheadline) }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            if let id = entry.journalID {
                Button(role: .destructive) {
                    pendingDelete = id
                    showsDelete = true
                } label: { Label("delete_journal", systemImage: "trash") }
                    .labelStyle(.iconOnly)
                    .buttonStyle(.borderless)
                    .padding(6)
            }
        }
    }

    private func deleteEntry() {
        guard let pendingDelete else { return }
        defer { self.pendingDelete = nil }
        do { try store.deleteJournalEntry(pendingDelete) }
        catch { showsError = true }
    }
}

private struct TimelineEntry: Identifiable {
    enum Kind {
        case start, restart, milestone(Milestone), recovery(RecoveryStage), journal(UUID)
    }

    let id: String
    let date: Date
    let tracker: Tracker
    let kind: Kind
    let note: String?

    var title: String {
        switch kind {
        case .start: return L10n.text("event_start")
        case .restart: return L10n.text("event_restart")
        case .milestone(let milestone): return L10n.text("event_milestone", TrackerFormat.milestone(milestone))
        case .recovery(let stage): return stage.title
        case .journal: return L10n.text("journal_entry")
        }
    }

    var stage: RecoveryStage? {
        if case .recovery(let stage) = kind { return stage }
        return nil
    }

    var journalID: UUID? {
        if case .journal(let id) = kind { return id }
        return nil
    }

    var context: String {
        stage.map { L10n.text("recovery_stage_label", tracker.name, $0.area.label) } ?? tracker.name
    }

    var symbol: String {
        switch kind {
        case .start: return "play.circle"
        case .restart: return "arrow.clockwise"
        case .milestone: return "flag"
        case .recovery(let stage): return stage.area.symbol
        case .journal: return "text.book.closed"
        }
    }

    static func events(records: [TrackerRecord], now: Date) -> [TimelineEntry] {
        var result: [TimelineEntry] = []
        for record in records {
            let tracker = record.tracker
            let sessions = record.sessions.sorted { $0.startedAt < $1.startedAt }
            let stages = RecoveryCatalog.stages(for: tracker.category.rawValue)
            for (index, session) in sessions.enumerated() where session.startedAt <= now {
                let prefix = session.id.uuidString
                result.append(TimelineEntry(id: "session/\(prefix)", date: session.startedAt, tracker: tracker,
                                            kind: index == 0 ? .start : .restart,
                                            note: index == 0 ? nil : sessions[index - 1].note))
                let elapsed = min(session.endedAt ?? now, now).timeIntervalSince(session.startedAt)
                for milestone in record.milestones where Double(milestone.durationSeconds) <= elapsed {
                    let date = session.startedAt.addingTimeInterval(Double(milestone.durationSeconds))
                    result.append(TimelineEntry(id: "milestone/\(prefix)/\(milestone.id)", date: date, tracker: tracker,
                                                kind: .milestone(milestone), note: nil))
                }
                for stage in stages where Double(stage.afterSeconds) <= elapsed {
                    let date = session.startedAt.addingTimeInterval(Double(stage.afterSeconds))
                    result.append(TimelineEntry(id: "recovery/\(prefix)/\(stage.id)", date: date, tracker: tracker,
                                                kind: .recovery(stage), note: nil))
                }
            }
            for entry in record.journalEntries {
                result.append(TimelineEntry(id: "journal/\(entry.id)", date: entry.createdAt, tracker: tracker,
                                            kind: .journal(entry.id), note: entry.content))
            }
        }
        return result.sorted { $0.date == $1.date ? $0.id < $1.id : $0.date > $1.date }
    }
}

private struct JournalEditorView: View {
    @EnvironmentObject private var store: TrackerStore
    @Environment(\.dismiss) private var dismiss
    @State private var trackerID: UUID
    @State private var note = ""
    @State private var showsError = false

    init(initial: UUID) { _trackerID = State(initialValue: initial) }

    var body: some View {
        NavigationStack {
            Form {
                Picker("your_trackers", selection: $trackerID) {
                    ForEach(store.records) { Text($0.tracker.name).tag($0.id) }
                }
                TextField("note", text: $note, axis: .vertical)
                    .lineLimit(4...9)
                    .accessibilityIdentifier("journal.note")
            }
            .navigationTitle(L10n.text("add_journal"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("save", action: save)
                        .disabled(trimmed.isEmpty || trimmed.utf16.count > 20_000)
                        .accessibilityIdentifier("journal.save")
                }
            }
            .dataErrorAlert($showsError)
        }
    }

    private var trimmed: String { note.trimmingCharacters(in: .whitespacesAndNewlines) }

    private func save() {
        do {
            try store.addJournalEntry(trackerID: trackerID, content: trimmed)
            dismiss()
        } catch { showsError = true }
    }
}
