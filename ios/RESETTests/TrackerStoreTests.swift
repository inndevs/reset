import Foundation
import Testing
@testable import RESET

struct TrackerStoreTests {
    private func androidBackup() throws -> String {
        let bundle = Bundle(for: BackupFixtureBundle.self)
        let url = try #require(bundle.url(forResource: "backup-v1", withExtension: "json"))
        return try String(contentsOf: url, encoding: .utf8)
    }

    @Test func androidBackupRoundTripsWithoutDroppingFields() throws {
        let fixture = try Data(androidBackup().utf8)
        let records = try BackupCodec.decode(fixture)
        let record = try #require(records.first)
        #expect(record.tracker.category == .custom)
        #expect(record.tracker.dailyLostTime == 2_700.5)
        #expect(record.tracker.dailyCost == Decimal(string: "1.20"))
        #expect(record.sessions.count == 2)
        #expect(record.milestones.count == 1)
        #expect(record.journalEntries.first?.content == "Eintrag")
        let exported = try BackupCodec.encode(records)
        #expect(try BackupCodec.decode(exported) == records)
        let expected = try #require(JSONSerialization.jsonObject(with: fixture) as? NSDictionary)
        let actual = try #require(JSONSerialization.jsonObject(with: exported) as? NSDictionary)
        #expect(actual == expected)
        let source = String(decoding: exported, as: UTF8.self)
        #expect(source.contains("\"1.20\""))
        #expect(source.contains("\"PT45M0.5S\""))
        #expect(source.contains("2026-10-25T01:30:00.123Z"))

        let csvData = BackupCodec.sessionCSV(records)
        // A byte order mark, so spreadsheets read the export as UTF-8.
        #expect(Array(csvData.prefix(3)) == [0xEF, 0xBB, 0xBF])
        let csv = String(decoding: csvData, as: UTF8.self)
        #expect(csv.hasPrefix("\u{FEFF}tracker_id,"))
        #expect(csv.contains("\"'=Zucker, \"\"Kaffee\"\"\",\"CUSTOM\""))
        #expect(csv.contains("\"Erste Zeile\nZweite Zeile\""))
        #expect(csv.hasSuffix("\r\n"))
    }

    @Test func legacyBackupAndFullDateRangeImport() throws {
        let legacy = try androidBackup().replacingOccurrences(of: #",\s+"dailyLostTime": "PT45M0.5S""#, with: "", options: .regularExpression)
            .replacingOccurrences(of: "1.20", with: "1000000000000")
        let prefixed = Data([0xEF, 0xBB, 0xBF]) + Data(legacy.utf8)
        #expect(try BackupCodec.decode(prefixed).first?.tracker.dailyLostTime == nil)
        #expect(try BackupCodec.decode(prefixed).first?.tracker.dailyCost == 1_000_000_000_000)
        let dates = [
            ("0001-01-01T00:00:00Z", -62_135_596_800.0),
            ("1969-12-31T23:59:59.999Z", -0.001),
            ("9999-12-31T23:59:59.999Z", 253_402_300_799.999)
        ]
        for (text, seconds) in dates {
            let date = try BackupDate.parse(text)
            #expect(abs(date.timeIntervalSince1970 - seconds) < 0.0001)
            #expect(BackupDate.format(date) == text)
        }
    }

    @Test @MainActor func invalidBackupAndUnreadableStoragePreserveData() throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: directory) }
        let url = directory.appendingPathComponent("trackers.json")
        let store = TrackerStore(fileURL: url)
        let androidBackup = try androidBackup()
        try store.importJSON(Data(androidBackup.utf8))
        let before = try Data(contentsOf: url)
        let invalid = androidBackup.replacingOccurrences(of: "\"version\": 1", with: "\"version\": 2")
        #expect(throws: TrackerStoreError.invalidBackup) { try store.importJSON(Data(invalid.utf8)) }
        #expect(try Data(contentsOf: url) == before)
        #expect(store.archivedRecords.count == 1)

        try Data(invalid.utf8).write(to: url)
        var updates = 0
        let failedStore = TrackerStore(fileURL: url) { _ in updates += 1 }
        #expect(failedStore.loadError != nil)
        #expect(updates == 0)
        #expect(throws: TrackerStoreError.storageUnavailable) { try failedStore.deleteAll() }
        #expect(try Data(contentsOf: url) == Data(invalid.utf8))
        try before.write(to: url)
        try failedStore.reload()
        #expect(failedStore.loadError == nil)
        #expect(failedStore.archivedRecords.count == 1)
        #expect(updates == 1)
    }

    @Test @MainActor func unreadableStorageCanBeReplacedByABackupOrClearedAndOnlyARestoreKeepsACopy() throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: directory) }
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let url = directory.appendingPathComponent("trackers.json")
        let backup = try Data(androidBackup().utf8)
        let unreadable = Data("{ truncated".utf8)
        func keptFiles() throws -> [URL] {
            try FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil)
                .filter { $0.lastPathComponent.hasPrefix("trackers.unreadable-") }
        }

        let healthy = TrackerStore(fileURL: url)
        #expect(throws: TrackerStoreError.invalidInput) { try healthy.recover() }
        #expect(throws: TrackerStoreError.invalidInput) { try healthy.unreadableData() }
        #expect(try keptFiles().isEmpty)

        try unreadable.write(to: url)
        var updates = 0
        let restored = TrackerStore(fileURL: url) { _ in updates += 1 }
        #expect(restored.loadError != nil)
        #expect(try restored.unreadableData() == unreadable)
        #expect(throws: TrackerStoreError.invalidBackup) { try restored.recover(with: unreadable) }
        #expect(restored.loadError != nil)
        #expect(try Data(contentsOf: url) == unreadable)
        #expect(try keptFiles().isEmpty)

        try restored.recover(with: backup, now: Date(timeIntervalSince1970: 1_000))
        #expect(restored.loadError == nil)
        #expect(restored.records.count == 1)
        #expect(updates == 1)
        #expect(try keptFiles().map { try Data(contentsOf: $0) } == [unreadable])
        #expect(TrackerStore(fileURL: url).records == restored.records)

        // A second restore replaces the kept copy, so there is never more than one.
        let newer = Data("{ truncated again".utf8)
        try newer.write(to: url)
        let again = TrackerStore(fileURL: url)
        try again.recover(with: backup, now: Date(timeIntervalSince1970: 1_500))
        #expect(try keptFiles().map { try Data(contentsOf: $0) } == [newer])

        // Deleting the local data takes the kept copy with it.
        try again.deleteAll()
        #expect(again.records.isEmpty)
        #expect(try keptFiles().isEmpty)

        // Clearing an unreadable store is a deletion too: it keeps nothing, and removes a copy from an earlier restore.
        try unreadable.write(to: url)
        try TrackerStore(fileURL: url).recover(with: backup, now: Date(timeIntervalSince1970: 1_800))
        #expect(try keptFiles().count == 1)
        try unreadable.write(to: url)
        let cleared = TrackerStore(fileURL: url)
        try cleared.recover(now: Date(timeIntervalSince1970: 2_000))
        #expect(cleared.loadError == nil)
        #expect(cleared.records.isEmpty)
        #expect(try keptFiles().isEmpty)
        try cleared.create(TrackerDraft(name: "Coffee", category: .caffeine, icon: "coffee", color: "#775533", startedAt: .now))
        #expect(TrackerStore(fileURL: url).records.count == 1)
    }

    @Test @MainActor func trackerMutationsPersistAndKeepSessionHistory() throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: directory) }
        let url = directory.appendingPathComponent("trackers.json")
        let store = TrackerStore(fileURL: url)
        let startedAt = try BackupDate.parse("2026-10-24T05:30:00.123Z")
        let resetAt = startedAt.addingTimeInterval(86_400)
        let later = resetAt.addingTimeInterval(43_200)
        let draft = TrackerDraft(
            name: "Coffee", category: .caffeine, icon: "coffee", color: "#775533", startedAt: startedAt,
            targetAt: resetAt.addingTimeInterval(86_400), dailyConsumption: 4, consumptionUnit: "cups",
            dailyCost: 6, currency: "EUR", dailyLostTime: 3_600
        )
        let id = try store.create(draft, now: startedAt)
        let otherID = try store.create(draft, now: startedAt)
        try store.reorder([otherID, id])
        try store.reset(id, startedAt: resetAt, note: "Restart", now: resetAt)
        try store.addJournalEntry(trackerID: id, content: "Progress", now: later)
        try store.setArchived(otherID, archived: true, now: later)

        let reloaded = TrackerStore(fileURL: url)
        let record = try #require(reloaded.activeRecords.first)
        #expect(record.id == id)
        #expect(reloaded.archivedRecords.map(\.id) == [otherID])
        #expect(record.sessions.first?.note == "Restart")
        #expect(record.journalEntries.first?.content == "Progress")
        #expect(record.progress(now: later).elapsedSeconds == 43_200)
        #expect(record.progress(now: later).targetFraction == 0.5)
        #expect(record.progress(now: later).savedMoney == 3)
        #expect(record.progress(now: later).avoidedConsumption == 2)
        #expect(record.progress(now: later).savedTime == 1_800)
        #expect(record.statistics(now: later).totalSeconds == 129_600)
        #expect(record.statistics(now: later).resetCount == 1)
    }

    @Test @MainActor func scheduledStartPersistsAndDeletingTheTrackerRemovesItsRecords() throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: directory) }
        let url = directory.appendingPathComponent("trackers.json")
        let store = TrackerStore(fileURL: url)
        let now = try BackupDate.parse("2026-10-24T05:30:00Z")
        var draft = TrackerDraft(
            name: "Scheduled", category: .custom, icon: "spark", color: "#886EFA",
            startedAt: now.addingTimeInterval(86_400)
        )
        let id = try store.create(draft, now: now)
        let otherID = try store.create(draft, now: now)
        draft.startedAt = draft.startedAt.addingTimeInterval(3_600)
        try store.update(id, draft: draft, now: now)
        try store.addJournalEntry(trackerID: id, content: "Planning note", now: now)

        let reloaded = TrackerStore(fileURL: url)
        let record = try #require(reloaded.records.first { $0.id == id })
        #expect(record.activeSession?.startedAt == draft.startedAt)
        #expect(record.progress(now: now).elapsedSeconds == 0)
        #expect(record.progress(now: draft.startedAt.addingTimeInterval(60)).elapsedSeconds == 60)

        try reloaded.deleteTracker(id)
        #expect(TrackerStore(fileURL: url).records.map(\.id) == [otherID])
    }
}

private final class BackupFixtureBundle {}
