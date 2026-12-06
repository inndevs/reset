import Foundation

enum BackupCodec {
    private struct Backup: Codable {
        let version: Int
        let trackers: [TrackerRecord]
    }

    static func encode(_ records: [TrackerRecord]) throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys, .withoutEscapingSlashes]
        encoder.dateEncodingStrategy = .custom { date, encoder in
            var container = encoder.singleValueContainer()
            try container.encode(BackupDate.format(date))
        }
        return try encoder.encode(Backup(version: 1, trackers: records))
    }

    static func decode(_ data: Data) throws -> [TrackerRecord] {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .custom { decoder in
            try BackupDate.parse(decoder.singleValueContainer().decode(String.self))
        }
        let bom: [UInt8] = [0xEF, 0xBB, 0xBF]
        let source = data.starts(with: bom) ? data.dropFirst(bom.count) : data
        guard let backup = try? decoder.decode(Backup.self, from: source), backup.version == 1 else {
            throw TrackerStoreError.invalidBackup
        }
        try validate(backup.trackers)
        return backup.trackers.map { record in
            var ordered = record
            ordered.sessions.sort { $0.startedAt < $1.startedAt }
            ordered.milestones.sort { $0.durationSeconds < $1.durationSeconds }
            ordered.journalEntries.sort { $0.createdAt > $1.createdAt }
            return ordered
        }.sorted { ($0.tracker.sortOrder, $0.id.uuidString) < ($1.tracker.sortOrder, $1.id.uuidString) }
    }

    private static func validate(_ records: [TrackerRecord]) throws {
        var trackerIDs = Set<UUID>()
        var sessionIDs = Set<UUID>()
        var milestoneIDs = Set<UUID>()
        var journalIDs = Set<UUID>()

        for record in records {
            let tracker = record.tracker
            guard TrackerValidation.isValid(tracker), trackerIDs.insert(tracker.id).inserted,
                  record.sessions.filter({ $0.endedAt == nil }).count == 1 else {
                throw TrackerStoreError.invalidBackup
            }
            var previousEnd: Date?
            let sessions = record.sessions.sorted { $0.startedAt < $1.startedAt }
            for (index, session) in sessions.enumerated() {
                guard session.trackerId == tracker.id, sessionIDs.insert(session.id).inserted,
                      session.note?.utf16.count ?? 0 <= 2_000 else {
                    throw TrackerStoreError.invalidBackup
                }
                if let previousEnd, previousEnd > session.startedAt { throw TrackerStoreError.invalidBackup }
                if let end = session.endedAt {
                    guard end > session.startedAt else { throw TrackerStoreError.invalidBackup }
                } else if index != sessions.count - 1 {
                    throw TrackerStoreError.invalidBackup
                }
                previousEnd = session.endedAt
            }
            let milestones = record.milestones.map { MilestoneDraft(durationSeconds: $0.durationSeconds, title: $0.title) }
            guard TrackerValidation.validMilestones(milestones) else { throw TrackerStoreError.invalidBackup }
            for milestone in record.milestones {
                guard milestone.trackerId == tracker.id, milestoneIDs.insert(milestone.id).inserted else {
                    throw TrackerStoreError.invalidBackup
                }
            }
            for entry in record.journalEntries {
                guard entry.trackerId == tracker.id, journalIDs.insert(entry.id).inserted,
                      TrackerValidation.validJournal(entry.content) else {
                    throw TrackerStoreError.invalidBackup
                }
            }
        }
    }

    static func sessionCSV(_ records: [TrackerRecord]) -> Data {
        // Excel reads a CSV without a byte order mark in the ANSI code page.
        var csv = "\u{FEFF}tracker_id,tracker_name,category,session_id,started_at,ended_at,note,archived_at\r\n"
        for record in records {
            for session in record.sessions {
                let columns = [
                    record.id.uuidString.lowercased(), record.tracker.name, record.tracker.category.rawValue,
                    session.id.uuidString.lowercased(), BackupDate.format(session.startedAt),
                    session.endedAt.map(BackupDate.format) ?? "", session.note ?? "",
                    record.tracker.archivedAt.map(BackupDate.format) ?? ""
                ]
                csv += columns.map(csvCell).joined(separator: ",") + "\r\n"
            }
        }
        return Data(csv.utf8)
    }

    private static func csvCell(_ source: String) -> String {
        let lead = source.unicodeScalars.first
        let leadContent = source.unicodeScalars.first { !CharacterSet.whitespacesAndNewlines.contains($0) }
        let escape = lead.map { "\t\r\n".unicodeScalars.contains($0) } ?? false
            || leadContent.map { "=+-@".unicodeScalars.contains($0) } ?? false
        let escaped = escape ? "'" + source : source
        return "\"" + escaped.replacingOccurrences(of: "\"", with: "\"\"") + "\""
    }
}

enum TrackerValidation {
    private static let currencies = Set(Locale.Currency.isoCurrencies.map(\.identifier))

    static func isValid(_ tracker: Tracker) -> Bool {
        guard !tracker.name.trackerTrimmed.isEmpty, tracker.name.utf16.count <= 100,
              !tracker.icon.trackerTrimmed.isEmpty, tracker.icon.utf16.count <= 40,
              tracker.color.wholeMatch(of: #/#[0-9A-Fa-f]{6}/#) != nil,
              (0...Int(Int32.max)).contains(tracker.sortOrder) else { return false }
        if let unit = tracker.consumptionUnit, unit.trackerTrimmed.isEmpty || unit.utf16.count > 40 { return false }
        if let consumption = tracker.dailyConsumption,
           !(0...1_000_000_000_000).contains(consumption) || tracker.consumptionUnit == nil { return false }
        if let currency = tracker.currency, !currencies.contains(currency) { return false }
        if let cost = tracker.dailyCost, !BackupDecimal.isValid(cost) || tracker.currency == nil { return false }
        if let seconds = tracker.dailyLostTime, !BackupDuration.isValid(seconds) { return false }
        return true
    }

    static func validMilestones(_ milestones: [MilestoneDraft]) -> Bool {
        var reached = Set<Int64>()
        return milestones.allSatisfy {
            (1...3_153_600_000).contains($0.durationSeconds) && $0.title.utf16.count <= 100 && reached.insert($0.durationSeconds).inserted
        }
    }

    static func validJournal(_ content: String) -> Bool {
        !content.trackerTrimmed.isEmpty && content.utf16.count <= 20_000
    }
}

extension String {
    var trackerTrimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}
