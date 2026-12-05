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
}
