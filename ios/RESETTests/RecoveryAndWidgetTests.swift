import Foundation
import Testing
@testable import RESET

struct RecoveryAndWidgetTests {
    @Test func recoveryCatalogIncludesSourcedAndLocalizedStagesForEveryCategory() throws {
        let stages = Category.allCases.flatMap { category in
            let stages = RecoveryCatalog.stages(for: category.rawValue)
            #expect(!stages.isEmpty, "\(category.rawValue) needs recovery stages")
            #expect(stages.allSatisfy { $0.category == category.rawValue && $0.afterSeconds > 0 })
            #expect(stages.map(\.afterSeconds) == stages.map(\.afterSeconds).sorted())
            return stages
        }
        #expect(Set(stages.map(\.id)).count == stages.count)
        #expect(stages.allSatisfy { $0.citation.url.scheme == "https" && !$0.citation.label.isEmpty })

        let supportedLocales = [
            "ar", "bn", "de", "en", "es", "fr", "hi", "id", "it", "ja",
            "ko", "nl", "pl", "pt-BR", "ru", "th", "tr", "uk", "vi", "zh-Hans"
        ]
        for locale in supportedLocales {
            let path = try #require(Bundle.main.path(forResource: locale, ofType: "lproj"))
            let translations = try #require(Bundle(path: path))
            for stage in stages {
                for suffix in ["title", "text"] {
                    let key = "\(stage.textKey)_\(suffix)"
                    let value = translations.localizedString(forKey: key, value: nil, table: nil)
                    #expect(!value.isEmpty && value != key, "Missing \(locale) translation for \(key)")
                }
            }
        }
    }

    @Test func simultaneousRecoveryStagesBecomeReachedTogether() {
        let category = Category.nicotine.rawValue
        let threshold: Int64 = 3 * 86_400
        let before = RecoveryCatalog.progress(for: category, elapsedSeconds: threshold - 1)
        let atBoundary = RecoveryCatalog.progress(for: category, elapsedSeconds: threshold)
        let simultaneousStages = atBoundary.stages.filter { $0.afterSeconds == threshold }

        #expect(simultaneousStages.count > 1)
        #expect(before.next?.afterSeconds == threshold)
        #expect(atBoundary.reachedCount == before.reachedCount + simultaneousStages.count)
        #expect(atBoundary.latest?.afterSeconds == threshold)
        #expect(atBoundary.next?.id == atBoundary.stages.first { $0.afterSeconds > threshold }?.id)
        #expect(atBoundary.fraction == 0)

        let completed = RecoveryCatalog.progress(for: category, elapsedSeconds: Int64.max)
        #expect(completed.reachedCount == completed.stages.count)
        #expect(completed.next == nil)
        #expect(completed.fraction == 1)
    }

    @Test func widgetSnapshotUsesOnlyDisplayFieldsAndLinksToTheCorrectTracker() throws {
        let start = try BackupDate.parse("2026-03-27T12:00:00Z")
        let tracker = WidgetTracker(
            id: UUID(), name: "Coffee", category: Category.caffeine.rawValue, startedAt: start,
            milestones: [
                WidgetMilestone(duration: 3_600, title: "One hour"),
                WidgetMilestone(duration: 7_200, title: "Two hours")
            ]
        )

        let snapshot = try JSONEncoder().encode(tracker)
        let payload = try #require(try JSONSerialization.jsonObject(with: snapshot) as? [String: Any])
        #expect(Set(payload.keys) == ["id", "name", "category", "startedAt", "milestones"])

        let restored = try JSONDecoder().decode(WidgetTracker.self, from: snapshot)
        let url = try #require(restored.url)
        #expect(restored.name == tracker.name)
        #expect(restored.category == tracker.category)
        #expect(url.scheme == "inndevs-reset")
        #expect(url.host == "tracker")
        #expect(UUID(uuidString: url.lastPathComponent) == tracker.id)
        #expect(restored.nextMilestone(at: start.addingTimeInterval(3_599.999))?.title == "One hour")
        #expect(restored.nextMilestone(at: start.addingTimeInterval(3_600))?.title == "Two hours")
        #expect(restored.nextMilestone(at: start.addingTimeInterval(7_200)) == nil)
    }

    @Test func widgetEntriesLandExactlyOnAStartSoonAfterAReloadAndKeepLabelsApart() throws {
        let now = try BackupDate.parse("2026-03-27T12:00:00Z")
        func tracker(_ start: Date, _ milestones: [TimeInterval], category: String = "NONE") -> WidgetTracker {
            WidgetTracker(id: UUID(), name: "Tracker", category: category, startedAt: start,
                          milestones: milestones.map { WidgetMilestone(duration: $0, title: "") })
        }

        // A start two minutes ahead is shown on time, and so is the first milestone after it.
        let scheduled = tracker(now.addingTimeInterval(120), [60, 120, 7_200])
        #expect(WidgetTracker.timelineDates(for: [scheduled], at: now) == [0, 120, 180, 480, 7_320].map { now.addingTimeInterval($0) })

        // Thirty days and 23 hours in: the day rolls over in an hour, its first ten minutes end after that
        // and its first hour ends in two.
        let running = tracker(now.addingTimeInterval(-(30 * 86_400 + 23 * 3_600)), [])
        #expect(WidgetTracker.timelineDates(for: [running], at: now) == [0, 3_600, 4_200, 7_200].map { now.addingTimeInterval($0) })

        // Five minutes into a day: the end of its first ten minutes and of its first hour are still ahead.
        let fresh = tracker(now.addingTimeInterval(-(2 * 86_400 + 300)), [])
        #expect(WidgetTracker.timelineDates(for: [fresh], at: now) == [0, 300, 3_300].map { now.addingTimeInterval($0) })
        // Ten minutes into a day: only the end of its first hour is.
        let rolled = tracker(now.addingTimeInterval(-(2 * 86_400 + 600)), [])
        #expect(WidgetTracker.timelineDates(for: [rolled], at: now) == [0, 3_000].map { now.addingTimeInterval($0) })

        // A rollover late in the window keeps the entries that end its first ten minutes and its first hour,
        // although the last lies past the window: a reload that comes late must not leave "0:" in front of a
        // timer that has reached an hour.
        let late = tracker(now.addingTimeInterval(-(3 * 86_400 - 5.5 * 3_600)), [])
        #expect(WidgetTracker.timelineDates(for: [late], at: now)
            == [0, 19_800, 20_400, 23_400].map { now.addingTimeInterval($0) })
        // A rollover up to an hour past the window is drawn on time as well, and again with both ends.
        let after = tracker(now.addingTimeInterval(-(3 * 86_400 - 6.5 * 3_600)), [])
        #expect(WidgetTracker.timelineDates(for: [after], at: now)
            == [0, 23_400, 24_000, 27_000].map { now.addingTimeInterval($0) })
        // Beyond that none is included: a rollover never comes without its two ends, or the other way round.
        let far = tracker(now.addingTimeInterval(-(3 * 86_400 - 7.5 * 3_600)), [])
        #expect(WidgetTracker.timelineDates(for: [far], at: now) == [now])
        // Labels stay inside the window.
        let label = tracker(now.addingTimeInterval(-600), [6.5 * 3_600 + 600])
        #expect(WidgetTracker.timelineDates(for: [label], at: now) == [now])

        // A milestone reached 23 hours ago stops being highlighted in an hour.
        let reached = tracker(now.addingTimeInterval(-(23 * 3_600 + 60)), [60])
        #expect(reached.recentMilestone(at: now)?.duration == 60)
        #expect(reached.recentMilestone(at: now.addingTimeInterval(3_600)) == nil)
        #expect(tracker(now.addingTimeInterval(-30), [60]).recentMilestone(at: now) == nil)
        #expect(WidgetTracker.timelineDates(for: [reached], at: now).contains(now.addingTimeInterval(3_600)))

        // The first 72 hours of an alcohol period stay plain; any other tracker marks the day.
        let day: TimeInterval = 86_400
        #expect(tracker(now.addingTimeInterval(-25 * 3_600), [day, 3 * day], category: "ALCOHOL").recentMilestone(at: now) == nil)
        #expect(tracker(now.addingTimeInterval(-25 * 3_600), [day, 3 * day]).recentMilestone(at: now)?.duration == day)
        // A milestone reached inside them is marked for what is left of its day once they are over.
        let quiet = tracker(now.addingTimeInterval(-71 * 3_600), [2.5 * day], category: "ALCOHOL")
        #expect(quiet.recentMilestone(at: now) == nil)
        #expect(quiet.recentMilestone(at: now.addingTimeInterval(3_600))?.duration == 2.5 * day)
        // The widget is drawn again at that moment, once, although a recovery stage falls on it too.
        #expect(WidgetTracker.timelineDates(for: [quiet], at: now) == [0, 3_600, 4_200, 7_200].map { now.addingTimeInterval($0) })
        #expect(tracker(now.addingTimeInterval(-73 * 3_600), [day, 3 * day], category: "ALCOHOL").recentMilestone(at: now)?.duration == 3 * day)
    }
}
