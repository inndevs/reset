import SwiftUI

struct TrackerEditorView: View {
    @EnvironmentObject private var store: TrackerStore
    @Environment(\.dismiss) private var dismiss
    private let record: TrackerRecord?
    @State private var category: Category
    @State private var name: String
    @State private var icon: String
    @State private var color: String
    @State private var startedAt: Date
    @State private var targetAt: Date?
    @State private var dailyCost: String
    @State private var currency: String
    @State private var dailyUse: String
    @State private var useUnit: String
    @State private var dailyLostMinutes: String
    @State private var milestones: [MilestoneDraft]
    @State private var editedName: Bool
    @State private var milestoneEditor: MilestoneEdit?
    @State private var error: String?
    @State private var showsEstimates: Bool
    @State private var showsDiscard = false
    @State private var initial: Fields

    /// Everything the form edits, to tell whether closing it would lose input.
    private struct Fields: Equatable {
        var category: Category
        var name, icon, color: String
        var startedAt: Date
        var targetAt: Date?
        var dailyCost, currency, dailyUse, useUnit, dailyLostMinutes: String
        var milestones: [MilestoneDraft]
    }

    private var fields: Fields {
        Fields(category: category, name: name, icon: icon, color: color, startedAt: startedAt, targetAt: targetAt,
               dailyCost: dailyCost, currency: currency, dailyUse: dailyUse, useUnit: useUnit,
               dailyLostMinutes: dailyLostMinutes, milestones: milestones)
    }

    /// `category` preselects the category of a new tracker, such as from the first-run tiles.
    init(record: TrackerRecord?, category: Category? = nil) {
        self.record = record
        let tracker = record?.tracker
        let initialCategory = tracker?.category ?? category ?? .nicotine
        // Held as state: a rebuilt view would otherwise compare against a newer "now".
        let fields = Fields(
            category: initialCategory, name: tracker?.name ?? (initialCategory == .custom ? "" : initialCategory.label),
            icon: tracker?.icon ?? initialCategory.iconKey, color: tracker?.color ?? initialCategory.defaultColor,
            startedAt: record?.activeSession?.startedAt ?? .now, targetAt: tracker?.targetAt,
            dailyCost: Self.costText(tracker?.dailyCost),
            currency: tracker?.currency ?? Locale.current.currency?.identifier ?? "EUR",
            dailyUse: Self.useText(tracker?.dailyConsumption), useUnit: tracker?.consumptionUnit ?? "",
            dailyLostMinutes: Self.minutesText(tracker?.dailyLostTime),
            milestones: record?.milestones.sorted { $0.durationSeconds < $1.durationSeconds }
                .map { MilestoneDraft(durationSeconds: $0.durationSeconds, title: $0.title) } ?? MilestoneDraft.defaults
        )
        _initial = State(initialValue: fields)
        _category = State(initialValue: fields.category)
        _name = State(initialValue: fields.name)
        _icon = State(initialValue: fields.icon)
        _color = State(initialValue: fields.color)
        _startedAt = State(initialValue: fields.startedAt)
        _targetAt = State(initialValue: fields.targetAt)
        _dailyCost = State(initialValue: fields.dailyCost)
        _currency = State(initialValue: fields.currency)
        _dailyUse = State(initialValue: fields.dailyUse)
        _useUnit = State(initialValue: fields.useUnit)
        _dailyLostMinutes = State(initialValue: fields.dailyLostMinutes)
        _milestones = State(initialValue: fields.milestones)
        _editedName = State(initialValue: tracker != nil)
        _showsEstimates = State(initialValue: tracker?.dailyCost != nil || tracker?.dailyConsumption != nil || tracker?.dailyLostTime != nil)
    }

    var body: some View {
        NavigationStack {
            Form {
                categorySection
                dateSection
                if category == .alcohol { Section { AlcoholWithdrawalNotice() } }
                appearanceSection
                milestoneSection
                estimateSection
            }
            .scrollContentBackground(.hidden)
            .background(ResetColor.background)
            .navigationTitle(L10n.text(record == nil ? "tracker_editor_add" : "tracker_editor_edit"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("cancel") { if fields == initial { dismiss() } else { showsDiscard = true } }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("save", action: save)
                        .accessibilityIdentifier("trackerEditor.save")
                }
            }
            .discardConfirmation($showsDiscard, isDirty: fields != initial) { dismiss() }
            .alert("tracker_editor_save", isPresented: .init(get: { error != nil }, set: { if !$0 { error = nil } })) {
                Button("tracker_dialog_ok", role: .cancel) { error = nil }
            } message: { Text(error ?? "") }
            .sheet(item: $milestoneEditor) { editing in
                MilestoneEditorView(
                    initial: editing.draft,
                    usedDurations: Set(milestones.map(\.durationSeconds)).subtracting(editing.draft.map { [$0.durationSeconds] } ?? []),
                    save: { changed in
                        if let duration = editing.draft?.durationSeconds {
                            milestones.removeAll { $0.durationSeconds == duration }
                        }
                        milestones.append(changed)
                        milestones.sort { $0.durationSeconds < $1.durationSeconds }
                    }
                )
            }
        }
    }

    private var categorySection: some View {
        Section("tracker_editor_category") {
            Picker("tracker_editor_category", selection: Binding(get: { category }, set: selectCategory)) {
                ForEach(Category.allCases, id: \.self) { option in
                    Label(option.label, systemImage: option.symbol).tag(option)
                }
            }
            TextField("tracker_editor_name", text: Binding(get: { name }, set: {
                name = $0
                editedName = true
            }))
            .accessibilityIdentifier("trackerEditor.name")
        }
    }

    private var dateSection: some View {
        Section("tracker_editor_time") {
            DatePicker("tracker_started", selection: $startedAt)
            if let date = targetAt {
                DatePicker("tracker_editor_target", selection: Binding(get: { targetAt ?? date }, set: { targetAt = $0 }))
                Button("tracker_editor_remove_target", role: .destructive) { targetAt = nil }
            } else {
                Button("tracker_editor_set_target") {
                    let start = max(startedAt, .now)
                    targetAt = Calendar.current.date(byAdding: .day, value: 30, to: start)
                }
            }
        }
    }

    private var appearanceSection: some View {
        Section {
            DisclosureGroup("tracker_editor_appearance") {
                Picker("tracker_editor_icon", selection: $icon) {
                    if !Category.allCases.contains(where: { $0.iconKey == icon }) {
                        Text(category.label).tag(icon)
                    }
                    ForEach(Category.allCases, id: \.self) { option in
                        Label(option.label, systemImage: option.symbol).tag(option.iconKey)
                    }
                }
                Picker("tracker_editor_color", selection: $color) {
                    if !Self.palette.contains(where: { $0.hex == color }) {
                        Label {
                            Text(color)
                        } icon: {
                            Image(systemName: "circle.fill").foregroundStyle(ResetColor.swatch(color))
                        }.tag(color)
                    }
                    ForEach(Self.palette, id: \.hex) { entry in
                        Label {
                            Text(L10n.text(entry.key))
                        } icon: {
                            Image(systemName: "circle.fill").foregroundStyle(ResetColor.swatch(entry.hex))
                        }.tag(entry.hex)
                    }
                }
            }
        }
    }

    private var milestoneSection: some View {
        Section {
            DisclosureGroup("tracker_milestones") {
                ForEach(milestones, id: \.durationSeconds) { milestone in
                    Button {
                        milestoneEditor = MilestoneEdit(draft: milestone)
                    } label: {
                        VStack(alignment: .leading, spacing: 3) {
                            let duration = TrackerFormat.duration(milestone.durationSeconds)
                            Text(milestone.title.isEmpty ? duration : milestone.title)
                            if !milestone.title.isEmpty { Text(duration).font(.caption).foregroundStyle(.secondary) }
                        }
                    }
                    .contextMenu {
                        Button("delete", systemImage: "trash", role: .destructive) {
                            milestones.removeAll { $0.durationSeconds == milestone.durationSeconds }
                        }
                    }
                }
                .onDelete { milestones.remove(atOffsets: $0) }
                Button("tracker_editor_add_milestone", systemImage: "plus") {
                    milestoneEditor = MilestoneEdit(draft: nil)
                }
            }
        }
    }

    private var estimateSection: some View {
        Section {
            DisclosureGroup("tracker_estimates", isExpanded: $showsEstimates) {
                Text("tracker_estimates_help").font(.footnote).foregroundStyle(.secondary)
                TextField("tracker_daily_cost", text: $dailyCost).keyboardType(.decimalPad)
                TextField("tracker_currency", text: $currency).textInputAutocapitalization(.characters)
                TextField("tracker_daily_lost_time", text: $dailyLostMinutes).keyboardType(.decimalPad)
                TextField("tracker_daily_use", text: $dailyUse).keyboardType(.decimalPad)
                TextField("tracker_use_unit", text: $useUnit)
            }
        }
    }

    private func selectCategory(_ new: Category) {
        if !editedName { name = new == .custom ? "" : new.label }
        if icon == category.iconKey { icon = new.iconKey }
        if color == category.defaultColor { color = new.defaultColor }
        category = new
    }

    private func save() {
        let trimmedName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let now = Date.now
        let trimmedUnit = useUnit.trimmingCharacters(in: .whitespacesAndNewlines)
        let currencyCode = currency.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        let existing = record?.tracker
        let cost = dailyCost == Self.costText(existing?.dailyCost) ? existing?.dailyCost : Self.decimal(dailyCost)
        let use = dailyUse == Self.useText(existing?.dailyConsumption) ? existing?.dailyConsumption
            : Self.decimal(dailyUse, fractionLimit: 16).map { NSDecimalNumber(decimal: $0).doubleValue }
        let timeMinutes = Self.decimal(dailyLostMinutes)

        guard !trimmedName.isEmpty, trimmedName.utf16.count <= 100 else { fail("tracker_editor_name_error"); return }
        if let latest = record?.sessions.compactMap(\.endedAt).max(), startedAt < latest {
            fail("tracker_editor_start_history_error")
            return
        }
        if let targetAt, targetAt != record?.tracker.targetAt, targetAt <= startedAt {
            fail("tracker_editor_target_error")
            return
        }
        if !dailyCost.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            guard let cost, cost >= 0 else { fail("tracker_bad_number"); return }
            guard currencyCode == existing?.currency || Locale.Currency.isoCurrencies.contains(where: { $0.identifier == currencyCode }) else {
                fail("tracker_bad_currency")
                return
            }
        }
        if !dailyUse.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            guard let use, (0...1_000_000_000_000).contains(use) else { fail("tracker_bad_number"); return }
            guard !trimmedUnit.isEmpty, trimmedUnit.utf16.count <= 40 else { fail("tracker_bad_unit"); return }
        }
        if !dailyLostMinutes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            guard let timeMinutes, timeMinutes >= 0, timeMinutes <= 1_440 else { fail("tracker_bad_lost_time"); return }
        }

        let savedTime = (dailyLostMinutes == Self.minutesText(existing?.dailyLostTime)) ? existing?.dailyLostTime
            : timeMinutes.map { (NSDecimalNumber(decimal: $0).doubleValue * 60).rounded() }
        let draft = TrackerDraft(
            name: trimmedName, category: category, icon: icon, color: color, startedAt: startedAt, targetAt: targetAt,
            dailyConsumption: use, consumptionUnit: use == nil ? nil : trimmedUnit,
            dailyCost: cost, currency: cost == nil ? nil : currencyCode, milestones: milestones, dailyLostTime: savedTime
        )
        do {
            if let record { try store.update(record.id, draft: draft, now: now) }
            else { _ = try store.create(draft, now: now) }
            dismiss()
        } catch { fail("data_error") }
    }

    private func fail(_ key: String) { error = L10n.text(key) }

    private static let palette = [
        ("#087A68", "tracker_color_teal"), ("#3269BA", "tracker_color_blue"), ("#7655A9", "tracker_color_purple"),
        ("#B0503A", "tracker_color_terracotta"), ("#A16618", "tracker_color_ochre"), ("#984C77", "tracker_color_berry"),
        ("#566C35", "tracker_color_olive"), ("#455976", "tracker_color_slate")
    ].map { (hex: $0.0, key: $0.1) }

    private static func costText(_ value: Decimal?) -> String {
        value?.formatted(.number.grouping(.never).precision(.fractionLength(0...12))) ?? ""
    }

    private static func useText(_ value: Double?) -> String {
        value?.formatted(.number.grouping(.never).precision(.fractionLength(0...16))) ?? ""
    }

    private static func minutesText(_ value: TimeInterval?) -> String {
        value.map { ($0 / 60).formatted(.number.grouping(.never).precision(.fractionLength(0...3))) } ?? ""
    }

    private static func decimal(_ input: String, fractionLimit: Int = 12) -> Decimal? {
        let input = input.trimmingCharacters(in: .whitespacesAndNewlines)
        let separator = Locale.current.decimalSeparator ?? "."
        let parts = input.components(separatedBy: separator)
        guard !input.isEmpty, parts.count <= 2 else { return nil }
        let digits = parts.joined()
        guard !digits.isEmpty, digits.count <= 40, digits.allSatisfy({ (0...9).contains($0.wholeNumberValue ?? -1) }),
              parts.count != 2 || parts[1].count <= fractionLimit else { return nil }
        let normalized = parts.map { $0.compactMap(\.wholeNumberValue).map(String.init).joined() }
        return Decimal(string: normalized.joined(separator: "."), locale: Locale(identifier: "en_US_POSIX"))
    }
}

private struct MilestoneEdit: Identifiable {
    let id = UUID()
    let draft: MilestoneDraft?
}

private struct MilestoneEditorView: View {
    private enum Unit: Int64, CaseIterable {
        case seconds = 1, minutes = 60, hours = 3_600, days = 86_400, years = 31_536_000

        var label: String {
            switch self {
            case .seconds: return L10n.text("tracker_unit_seconds")
            case .minutes: return L10n.text("tracker_unit_minutes")
            case .hours: return L10n.text("tracker_unit_hours")
            case .days: return L10n.text("tracker_unit_days")
            case .years: return L10n.text("tracker_unit_years")
            }
        }
    }

    @Environment(\.dismiss) private var dismiss
    let initial: MilestoneDraft?
    let usedDurations: Set<Int64>
    let save: (MilestoneDraft) -> Void
    @State private var title: String
    @State private var amount: String
    @State private var unit: Unit
    @State private var error: String?

    init(initial: MilestoneDraft?, usedDurations: Set<Int64>, save: @escaping (MilestoneDraft) -> Void) {
        self.initial = initial
        self.usedDurations = usedDurations
        self.save = save
        let exactUnit = initial.flatMap { value in Unit.allCases.last { value.durationSeconds.isMultiple(of: $0.rawValue) } } ?? .days
        _title = State(initialValue: initial?.title ?? "")
        _amount = State(initialValue: initial.map { ($0.durationSeconds / exactUnit.rawValue).formatted(.number.grouping(.never)) } ?? "")
        _unit = State(initialValue: exactUnit)
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField("tracker_milestone_title", text: $title)
                TextField("tracker_milestone_amount", text: $amount).keyboardType(.numberPad)
                Picker("tracker_milestone_amount", selection: $unit) {
                    ForEach(Unit.allCases, id: \.self) { Text($0.label).tag($0) }
                }
                if let error { Text(error).font(.footnote).foregroundStyle(.red) }
            }
            .scrollContentBackground(.hidden)
            .background(ResetColor.background)
            .navigationTitle(L10n.text(initial == nil ? "tracker_editor_add_milestone" : "tracker_editor_edit_milestone_title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("save", action: commit) }
            }
        }
    }

    private func commit() {
        let number = amount.compactMap(\.wholeNumberValue).map(String.init).joined()
        guard number.count == amount.count, let amount = Int64(number),
              amount > 0, amount <= (100 * Unit.years.rawValue) / unit.rawValue else {
            error = L10n.text("tracker_milestone_bad_amount")
            return
        }
        let seconds = amount * unit.rawValue
        guard !usedDurations.contains(seconds) else { error = L10n.text("tracker_milestone_duplicate"); return }
        let finalTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard finalTitle.utf16.count <= 100 else { error = L10n.text("milestone_name_too_long"); return }
        save(MilestoneDraft(durationSeconds: seconds, title: finalTitle))
        dismiss()
    }
}
