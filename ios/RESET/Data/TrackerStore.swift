import Combine
import Foundation

enum TrackerStoreError: Equatable, LocalizedError {
    case invalidInput
    case invalidBackup
    case storageUnavailable

    var errorDescription: String? {
        switch self {
        case .invalidInput:
            String(localized: "tracker_invalid_input", defaultValue: "Check the tracker details and try again.")
        case .invalidBackup:
            String(localized: "import_error", defaultValue: "Couldn’t restore this backup. Check that it is a valid RESET JSON backup.")
        case .storageUnavailable:
            String(localized: "data_error", defaultValue: "Couldn’t save or load your data. Please try again.")
        }
    }
}

@MainActor
final class TrackerStore: ObservableObject {
    @Published private(set) var records: [TrackerRecord] = []
    @Published private(set) var loadError: Error?

    private let customURL: URL?
    private let didChange: (([TrackerRecord]) -> Void)?

    var activeRecords: [TrackerRecord] { records.filter { $0.tracker.archivedAt == nil } }
    var archivedRecords: [TrackerRecord] { records.filter { $0.tracker.archivedAt != nil } }

    init(fileURL: URL? = nil, didChange: (([TrackerRecord]) -> Void)? = nil) {
        customURL = fileURL
        self.didChange = didChange
        try? reload()
    }

    func reload() throws {
        do {
            let url = try storageURL()
            let data: Data
            do {
                data = try Data(contentsOf: url)
            } catch let error as CocoaError where error.code == .fileReadNoSuchFile {
                publish([])
                return
            }
            let loaded = try BackupCodec.decode(data)
            if customURL == nil { try? excludeFromBackup(url.deletingLastPathComponent()) }
            publish(loaded)
        } catch {
            loadError = TrackerStoreError.storageUnavailable
            throw TrackerStoreError.storageUnavailable
        }
    }

    @discardableResult
    func create(_ draft: TrackerDraft, now: Date = .now) throws -> UUID {
        let draft = try validatedDraft(draft)
        if let target = draft.targetAt, target <= draft.startedAt { throw TrackerStoreError.invalidInput }

        var updated = records
        var order = updated.map(\.tracker.sortOrder).max().map { $0 + 1 } ?? 0
        if order > Int(Int32.max) {
            for index in updated.indices { updated[index].tracker.sortOrder = index }
            order = updated.count
        }

        let id = UUID()
        let tracker = Tracker(id: id, draft: draft, createdAt: try BackupDate.atStoragePrecision(now), sortOrder: order)
        guard TrackerValidation.isValid(tracker) else { throw TrackerStoreError.invalidInput }
        updated.append(TrackerRecord(
            tracker: tracker,
            sessions: [AbstinenceSession(id: UUID(), trackerId: id, startedAt: draft.startedAt)],
            milestones: makeMilestones(draft.milestones, id: id)
        ))
        try save(updated)
        return id
    }

    func update(_ id: UUID, draft: TrackerDraft, now: Date = .now) throws {
        let draft = try validatedDraft(draft)
        try updateRecord(id) { record in
            if let target = draft.targetAt, target <= draft.startedAt, target != record.tracker.targetAt {
                throw TrackerStoreError.invalidInput
            }
            if let lastEnd = record.sessions.compactMap(\.endedAt).max(), draft.startedAt < lastEnd {
                throw TrackerStoreError.invalidInput
            }
            guard let index = record.sessions.lastIndex(where: { $0.endedAt == nil }) else {
                throw TrackerStoreError.invalidInput
            }

            record.tracker.apply(draft)
            guard TrackerValidation.isValid(record.tracker) else { throw TrackerStoreError.invalidInput }
            record.sessions[index].startedAt = draft.startedAt
            record.milestones = makeMilestones(draft.milestones, id: id, previous: record.milestones)
        }
    }

    func reset(_ id: UUID, startedAt: Date, note: String?, now: Date = .now) throws {
        let start = try BackupDate.atStoragePrecision(startedAt)
        let note = note?.nonemptyTrackerTrimmed
        guard start <= now, note?.utf16.count ?? 0 <= 2_000 else { throw TrackerStoreError.invalidInput }
        try updateRecord(id) { record in
            guard let index = record.sessions.lastIndex(where: { $0.endedAt == nil }),
                  start > record.sessions[index].startedAt else { throw TrackerStoreError.invalidInput }
            record.sessions[index].endedAt = start
            if let note { record.sessions[index].note = note }
            record.sessions.append(AbstinenceSession(id: UUID(), trackerId: id, startedAt: start))
        }
    }

    func setArchived(_ id: UUID, archived: Bool, now: Date = .now) throws {
        try updateRecord(id) { record in
            if archived {
                if record.tracker.archivedAt == nil { record.tracker.archivedAt = try BackupDate.atStoragePrecision(now) }
            } else {
                record.tracker.archivedAt = nil
            }
        }
    }

    func deleteTracker(_ id: UUID) throws {
        try requireLoaded()
        if records.contains(where: { $0.id == id }) {
            try save(records.filter { $0.id != id })
        }
    }

    func reorder(_ activeIDs: [UUID]) throws {
        let active = Set(activeIDs)
        guard active.count == activeIDs.count, active == Set(activeRecords.map(\.id)) else {
            throw TrackerStoreError.invalidInput
        }
        let ordered = activeIDs + archivedRecords.map(\.id)
        let positions = Dictionary(uniqueKeysWithValues: ordered.enumerated().map { ($0.element, $0.offset) })
        let updated = try records.map { current in
            guard let index = positions[current.id] else { throw TrackerStoreError.invalidInput }
            var record = current
            record.tracker.sortOrder = index
            return record
        }.sorted { $0.tracker.sortOrder < $1.tracker.sortOrder }
        try save(updated)
    }

    func addJournalEntry(trackerID: UUID, content: String, now: Date = .now) throws {
        let content = content.trackerTrimmed
        guard TrackerValidation.validJournal(content) else { throw TrackerStoreError.invalidInput }
        let createdAt = try BackupDate.atStoragePrecision(now)
        try updateRecord(trackerID) { record in
            record.journalEntries.append(JournalEntry(id: UUID(), trackerId: trackerID, createdAt: createdAt, content: content))
            record.journalEntries.sort { $0.createdAt > $1.createdAt }
        }
    }

    func deleteJournalEntry(_ id: UUID) throws {
        guard let record = records.first(where: { $0.journalEntries.contains { $0.id == id } }) else { return }
        try updateRecord(record.id) { $0.journalEntries.removeAll { $0.id == id } }
    }

    func deleteAll() throws {
        try save([])
        removeKeptCopies()
    }

    func exportJSON() throws -> Data {
        try requireLoaded()
        return try BackupCodec.encode(records)
    }

    func importJSON(_ data: Data) throws {
        try requireLoaded()
        try save(BackupCodec.decode(data))
    }

    /// The stored file as it is, while it cannot be loaded: the only way to take its contents off the device.
    func unreadableData() throws -> Data {
        guard loadError != nil else { throw TrackerStoreError.invalidInput }
        do {
            return try Data(contentsOf: storageURL())
        } catch {
            throw TrackerStoreError.storageUnavailable
        }
    }

    /// The way out of a failed load: starts from `backup` or from nothing. A restore keeps the unreadable
    /// file beside the store, one copy at most, until the local data is deleted. Starting from nothing is
    /// that deletion and leaves no copy behind.
    func recover(with backup: Data? = nil, now: Date = .now) throws {
        guard loadError != nil else { throw TrackerStoreError.invalidInput }
        let restored = try backup.map(BackupCodec.decode) ?? []
        if backup != nil {
            do {
                let url = try storageURL()
                if FileManager.default.fileExists(atPath: url.path) {
                    removeKeptCopies()
                    let stamp = Int64((now.timeIntervalSince1970 * 1_000).rounded())
                    let kept = url.deletingLastPathComponent().appendingPathComponent("\(Self.keptPrefix)\(stamp).json")
                    try FileManager.default.copyItem(at: url, to: kept)
                }
            } catch {
                throw TrackerStoreError.storageUnavailable
            }
        }
        try write(restored)
        if backup == nil { removeKeptCopies() }
    }

    func exportCSV() throws -> Data {
        try requireLoaded()
        return BackupCodec.sessionCSV(records)
    }

    private static let keptPrefix = "trackers.unreadable-"

    /// Removes every copy of an unreadable store that a restore left beside the store. Best effort.
    private func removeKeptCopies() {
        guard let directory = try? storageURL().deletingLastPathComponent(),
              let files = try? FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil) else { return }
        for file in files where file.lastPathComponent.hasPrefix(Self.keptPrefix) {
            try? FileManager.default.removeItem(at: file)
        }
    }

    private func requireLoaded() throws {
        if let loadError { throw loadError }
    }

    private func storageURL() throws -> URL {
        if let customURL { return customURL }
        guard let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else {
            throw TrackerStoreError.storageUnavailable
        }
        return base.appendingPathComponent("RESET", isDirectory: true).appendingPathComponent("trackers.json")
    }

    private func excludeFromBackup(_ directory: URL) throws {
        #if os(iOS)
        var url = directory
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try url.setResourceValues(values)
        #endif
    }

    private func save(_ updated: [TrackerRecord]) throws {
        try requireLoaded()
        try write(updated)
    }

    private func write(_ updated: [TrackerRecord]) throws {
        let data = try BackupCodec.encode(updated)
        do {
            let url = try storageURL()
            let directory = url.deletingLastPathComponent()
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            if customURL == nil { try excludeFromBackup(directory) }
            var options: Data.WritingOptions = .atomic
            #if os(iOS)
            options.insert(.completeFileProtectionUntilFirstUserAuthentication)
            #endif
            try data.write(to: url, options: options)
        } catch {
            throw TrackerStoreError.storageUnavailable
        }
        publish(updated)
    }

    private func publish(_ updated: [TrackerRecord]) {
        loadError = nil
        records = updated
        didChange?(updated)
    }

    private func updateRecord(_ id: UUID, change: (inout TrackerRecord) throws -> Void) throws {
        try requireLoaded()
        guard let index = records.firstIndex(where: { $0.id == id }) else { throw TrackerStoreError.invalidInput }
        var updated = records
        try change(&updated[index])
        if updated != records { try save(updated) }
    }

    private func validatedDraft(_ draft: TrackerDraft) throws -> TrackerDraft {
        var normalized = draft
        normalized.name = draft.name.trackerTrimmed
        normalized.icon = draft.icon.trackerTrimmed
        normalized.color = draft.color.uppercased()
        normalized.startedAt = try BackupDate.atStoragePrecision(draft.startedAt)
        normalized.targetAt = try draft.targetAt.map(BackupDate.atStoragePrecision)
        normalized.consumptionUnit = draft.consumptionUnit?.nonemptyTrackerTrimmed
        normalized.currency = draft.currency?.nonemptyTrackerTrimmed?.uppercased()
        guard TrackerValidation.validMilestones(draft.milestones) else {
            throw TrackerStoreError.invalidInput
        }
        return normalized
    }

    private func makeMilestones(_ drafts: [MilestoneDraft], id: UUID, previous: [Milestone] = []) -> [Milestone] {
        let ids = Dictionary(uniqueKeysWithValues: previous.map { ($0.durationSeconds, $0.id) })
        return drafts.map {
            Milestone(id: ids[$0.durationSeconds] ?? UUID(), trackerId: id, durationSeconds: $0.durationSeconds, title: $0.title.trackerTrimmed)
        }.sorted { $0.durationSeconds < $1.durationSeconds }
    }
}

private extension String {
    var nonemptyTrackerTrimmed: String? {
        let value = trackerTrimmed
        return value.isEmpty ? nil : value
    }
}
