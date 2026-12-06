import SwiftUI

struct TrackerEditorView: View {
    @EnvironmentObject private var store: TrackerStore
    @Environment(\.dismiss) private var dismiss
    private let record: TrackerRecord?
    // State, not a constant: a rebuilt view would otherwise compare against a newer "now".
    @State private var initial: Fields
    @State private var fields: Fields
    @State private var editedName: Bool
    @State private var showsEstimates: Bool
    @State private var milestoneEditor: MilestoneEdit?
    @State private var error: String?
    @State private var showsDiscard = false

    private struct Fields: Equatable {
        var category: Category
        var name, icon, color: String
        var startedAt: Date
        var targetAt: Date?
        var dailyCost, currency, dailyUse, useUnit, dailyLostMinutes: String
        var milestones: [MilestoneDraft]
    }

    /// `category` preselects the category of a new tracker, such as from the first-run tiles.
    init(record: TrackerRecord?, category: Category? = nil) {
        self.record = record
        let tracker = record?.tracker
        let initialCategory = tracker?.category ?? category ?? .nicotine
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
        _fields = State(initialValue: fields)
        _editedName = State(initialValue: tracker != nil)
        _showsEstimates = State(initialValue: tracker?.dailyCost != nil || tracker?.dailyConsumption != nil || tracker?.dailyLostTime != nil)
    }

    var body: some View {
        NavigationStack {
            Form {
                categorySection
                dateSection
                if fields.category == .alcohol { Section { AlcoholWithdrawalNotice() } }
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
                Button("tracker_dialog_ok", role: .cancel) {}
            } message: { Text(error ?? "") }
            .sheet(item: $milestoneEditor) { editing in
                let replaced = editing.draft?.durationSeconds
                MilestoneEditorView(
                    initial: editing.draft,
                    usedDurations: Set(fields.milestones.map(\.durationSeconds).filter { $0 != replaced }),
                    save: { changed in
                        fields.milestones.removeAll { $0.durationSeconds == replaced }
                        fields.milestones.append(changed)
                        fields.milestones.sort { $0.durationSeconds < $1.durationSeconds }
                    }
                )
            }
        }
    }

    private var categorySection: some View {
        Section("tracker_editor_category") {
            Picker("tracker_editor_category", selection: Binding(get: { fields.category }, set: selectCategory)) {
                ForEach(Category.allCases, id: \.self) { option in
                    Label(option.label, systemImage: option.symbol).tag(option)
                }
            }
            TextField("tracker_editor_name", text: Binding(get: { fields.name }, set: {
                fields.name = $0
                editedName = true
            }))
            .accessibilityIdentifier("trackerEditor.name")
        }
    }

    private var dateSection: some View {
        Section("tracker_editor_time") {
            DatePicker("tracker_started", selection: $fields.startedAt)
            if let target = fields.targetAt {
                DatePicker("tracker_editor_target", selection: Binding(get: { target }, set: { fields.targetAt = $0 }))
                Button("tracker_editor_remove_target", role: .destructive) { fields.targetAt = nil }
            } else {
                Button("tracker_editor_set_target") {
                    fields.targetAt = Calendar.current.date(byAdding: .day, value: 30, to: max(fields.startedAt, .now))
                }
            }
        }
    }

    private var appearanceSection: some View {
        Section {
            DisclosureGroup("tracker_editor_appearance") {
                Picker("tracker_editor_icon", selection: $fields.icon) {
                    if !Category.allCases.contains(where: { $0.iconKey == fields.icon }) {
                        Text(fields.category.label).tag(fields.icon)
                    }
                    ForEach(Category.allCases, id: \.self) { option in
                        Label(option.label, systemImage: option.symbol).tag(option.iconKey)
                    }
                }
                Picker("tracker_editor_color", selection: $fields.color) {
                    if !Self.palette.contains(where: { $0.hex == fields.color }) {
                        swatch(fields.color, name: fields.color)
                    }
                    ForEach(Self.palette, id: \.hex) { swatch($0.hex, name: L10n.text($0.key)) }
                }
            }
        }
    }

    private func swatch(_ hex: String, name: String) -> some View {
        Label {
            Text(name)
        } icon: {
            Image(systemName: "circle.fill").foregroundStyle(ResetColor.swatch(hex))
        }
        .tag(hex)
    }

    private var milestoneSection: some View {
        Section {
            DisclosureGroup("tracker_milestones") {
                ForEach(fields.milestones, id: \.durationSeconds) { milestone in
                    Button {
                        milestoneEditor = MilestoneEdit(draft: milestone)
                    } label: {
                        let duration = TrackerFormat.duration(milestone.durationSeconds)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(milestone.title.isEmpty ? duration : milestone.title)
                            if !milestone.title.isEmpty { Text(duration).font(.caption).foregroundStyle(.secondary) }
                        }
                    }
                }
                .onDelete { fields.milestones.remove(atOffsets: $0) }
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
                TextField("tracker_daily_cost", text: $fields.dailyCost).keyboardType(.decimalPad)
                TextField("tracker_currency", text: $fields.currency).textInputAutocapitalization(.characters)
                TextField("tracker_daily_lost_time", text: $fields.dailyLostMinutes).keyboardType(.decimalPad)
                TextField("tracker_daily_use", text: $fields.dailyUse).keyboardType(.decimalPad)
                TextField("tracker_use_unit", text: $fields.useUnit)
            }
        }
    }

    private func selectCategory(_ new: Category) {
        let old = fields.category
        if !editedName { fields.name = new == .custom ? "" : new.label }
        if fields.icon == old.iconKey { fields.icon = new.iconKey }
        if fields.color == old.defaultColor { fields.color = new.defaultColor }
        fields.category = new
    }

    private func save() {
        func trim(_ text: String) -> String { text.trimmingCharacters(in: .whitespacesAndNewlines) }
        let f = fields
        let name = trim(f.name)
        let unit = trim(f.useUnit)
        let currency = trim(f.currency).uppercased()
        let existing = record?.tracker
        let cost = f.dailyCost == Self.costText(existing?.dailyCost) ? existing?.dailyCost : Self.decimal(f.dailyCost)
        let use = f.dailyUse == Self.useText(existing?.dailyConsumption) ? existing?.dailyConsumption
            : Self.decimal(f.dailyUse, fractionLimit: 16).map { NSDecimalNumber(decimal: $0).doubleValue }
        let minutes = Self.decimal(f.dailyLostMinutes)

        guard !name.isEmpty, name.utf16.count <= 100 else { return fail("tracker_editor_name_error") }
        if let latest = record?.sessions.compactMap(\.endedAt).max(), f.startedAt < latest {
            return fail("tracker_editor_start_history_error")
        }
        if let target = f.targetAt, target != existing?.targetAt, target <= f.startedAt {
            return fail("tracker_editor_target_error")
        }
        if !trim(f.dailyCost).isEmpty {
            guard let cost, cost >= 0 else { return fail("tracker_bad_number") }
            guard currency == existing?.currency || Locale.Currency.isoCurrencies.contains(where: { $0.identifier == currency }) else {
                return fail("tracker_bad_currency")
            }
        }
        if !trim(f.dailyUse).isEmpty {
            guard let use, (0...1_000_000_000_000).contains(use) else { return fail("tracker_bad_number") }
            guard !unit.isEmpty, unit.utf16.count <= 40 else { return fail("tracker_bad_unit") }
        }
        if !trim(f.dailyLostMinutes).isEmpty {
            guard let minutes, (0...1_440).contains(minutes) else { return fail("tracker_bad_lost_time") }
        }

        let lostTime = f.dailyLostMinutes == Self.minutesText(existing?.dailyLostTime) ? existing?.dailyLostTime
            : minutes.map { (NSDecimalNumber(decimal: $0).doubleValue * 60).rounded() }
        let draft = TrackerDraft(
            name: name, category: f.category, icon: f.icon, color: f.color, startedAt: f.startedAt, targetAt: f.targetAt,
            dailyConsumption: use, consumptionUnit: use == nil ? nil : unit,
            dailyCost: cost, currency: cost == nil ? nil : currency, milestones: f.milestones, dailyLostTime: lostTime
        )
        do {
            if let record { try store.update(record.id, draft: draft, now: .now) }
            else { _ = try store.create(draft, now: .now) }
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

    /// Parses digits of any script with the locale's decimal separator; rejects anything else.
    private static func decimal(_ input: String, fractionLimit: Int = 12) -> Decimal? {
        let input = input.trimmingCharacters(in: .whitespacesAndNewlines)
        let parts = input.components(separatedBy: Locale.current.decimalSeparator ?? ".")
        let digits = parts.joined()
        guard !digits.isEmpty, digits.count <= 40, parts.count <= 2, (parts.count == 1 || parts[1].count <= fractionLimit),
              digits.allSatisfy({ (0...9).contains($0.wholeNumberValue ?? -1) }) else { return nil }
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
        let unit = initial.flatMap { value in Unit.allCases.last { value.durationSeconds.isMultiple(of: $0.rawValue) } } ?? .days
        _title = State(initialValue: initial?.title ?? "")
        _amount = State(initialValue: initial.map { ($0.durationSeconds / unit.rawValue).formatted(.number.grouping(.never)) } ?? "")
        _unit = State(initialValue: unit)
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
        guard number.count == amount.count, let count = Int64(number),
              count > 0, count <= 100 * Unit.years.rawValue / unit.rawValue else {
            error = L10n.text("tracker_milestone_bad_amount")
            return
        }
        let seconds = count * unit.rawValue
        let title = self.title.trimmingCharacters(in: .whitespacesAndNewlines)
        if usedDurations.contains(seconds) {
            error = L10n.text("tracker_milestone_duplicate")
        } else if title.utf16.count > 100 {
            error = L10n.text("milestone_name_too_long")
        } else {
            save(MilestoneDraft(durationSeconds: seconds, title: title))
            dismiss()
        }
    }
}
