import Foundation
import Testing
@testable import RESET

struct BackupValidationTests {
    @Test @MainActor func invalidRecordRelationshipsNeverReplaceAStoredBackup() throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: directory) }
        let file = directory.appendingPathComponent("trackers.json")
        let store = TrackerStore(fileURL: file)
        let start = try BackupDate.parse("2026-03-27T12:00:00Z")
        let restart = start.addingTimeInterval(3_600)
        let draft = TrackerDraft(
            name: "Coffee", category: .caffeine, icon: "coffee", color: "#775533", startedAt: start
        )
        let id = try store.create(draft, now: start)
        try store.reset(id, startedAt: restart, note: nil, now: restart)
        try store.addJournalEntry(trackerID: id, content: "Progress", now: restart)
        let original = try #require(store.records.first)
        let before = try Data(contentsOf: file)

        var overlappingSessions = original
        overlappingSessions.sessions[1].startedAt.addTimeInterval(-1)
        var foreignJournal = original
        foreignJournal.journalEntries[0].trackerId = UUID()
        var duplicateMilestone = original
        duplicateMilestone.milestones.append(original.milestones[0])

        let invalidRecords = [
            ("Overlapping sessions", [overlappingSessions]),
            ("Journal entry belonging to another tracker", [foreignJournal]),
            ("Duplicate milestone", [duplicateMilestone]),
            ("Duplicate tracker", [original, original])
        ]
        for (description, records) in invalidRecords {
            let backup = try BackupCodec.encode(records)
            #expect(throws: TrackerStoreError.invalidBackup, "\(description)") { try store.importJSON(backup) }
            #expect(store.records == [original], "\(description) changed the loaded records")
            #expect(try Data(contentsOf: file) == before, "\(description) changed the stored backup")
        }
    }
}
