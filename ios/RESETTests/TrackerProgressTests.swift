import Foundation
import Testing
@testable import RESET

struct TrackerProgressTests {
    @Test func milestonesAdvanceAtTheExactBoundaryAndResetIntervalProgress() throws {
        let start = try BackupDate.parse("2026-10-25T00:30:00.123Z")
        let tracker = makeTracker(startedAt: start, targetAt: start.addingTimeInterval(3_600))
        let first = Milestone(id: UUID(), trackerId: tracker.id, durationSeconds: 3_600, title: "First hour")
        let second = Milestone(id: UUID(), trackerId: tracker.id, durationSeconds: 7_200, title: "Second hour")
        let record = TrackerRecord(
            tracker: tracker,
            sessions: [session(for: tracker, startedAt: start)],
            milestones: [second, first]
        )

        let immediatelyBefore = record.progress(now: start.addingTimeInterval(3_599.999))
        #expect(immediatelyBefore.elapsedSeconds == 3_599)
        #expect(immediatelyBefore.nextMilestone == first)

        let atBoundary = record.progress(now: start.addingTimeInterval(3_600))
        #expect(atBoundary.elapsedSeconds == 3_600)
        #expect(atBoundary.nextMilestone == second)
        #expect(atBoundary.milestoneFraction == 0)
        #expect(atBoundary.targetFraction == 1)

        let midway = record.progress(now: start.addingTimeInterval(5_400))
        #expect(midway.milestoneFraction == 0.5)
        #expect(midway.targetFraction == 1)

        let completed = record.progress(now: start.addingTimeInterval(7_200))
        #expect(completed.nextMilestone == nil)
        #expect(completed.milestoneFraction == 1)
    }

    @Test func weeklyStatisticsClipSessionsAtTheLocalCalendarBoundaryAcrossDaylightSaving() throws {
        let start = try BackupDate.parse("2026-03-22T11:00:00Z")
        let restart = try BackupDate.parse("2026-03-28T11:00:00Z")
        let now = try BackupDate.parse("2026-03-31T10:00:00Z")
        let tracker = makeTracker(startedAt: start)
        let record = TrackerRecord(
            tracker: tracker,
            sessions: [
                session(for: tracker, startedAt: start, endedAt: try BackupDate.parse("2026-03-27T11:00:00Z")),
                session(for: tracker, startedAt: restart)
            ],
            milestones: []
        )
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = try #require(TimeZone(identifier: "Europe/Vienna"))

        let stats = record.statistics(now: now, period: .week, calendar: calendar)
        // The 167-hour local week includes 72 hours before the gap and 71 after it.
        #expect(stats.currentSeconds == 71 * 3_600)
        #expect(stats.longestSeconds == 72 * 3_600)
        #expect(stats.totalSeconds == 143 * 3_600)
        #expect(stats.abstinenceFraction == 143.0 / 167.0)
        #expect(stats.resetCount == 1)
        #expect(stats.savedMoney == Decimal(143))
        #expect(stats.avoidedConsumption == 143)
        let savedTime = try #require(stats.savedTime)
        let expectedSavedTime: TimeInterval = 143 * 60
        #expect(abs(savedTime - expectedSavedTime) < 1e-9)
    }

    @Test func futureSessionAndExpiredGoalHaveNoNegativeProgress() throws {
        let start = try BackupDate.parse("2026-03-27T12:00:00Z")
        let now = start.addingTimeInterval(-60)
        let tracker = makeTracker(startedAt: start, targetAt: now)
        let record = TrackerRecord(tracker: tracker, sessions: [session(for: tracker, startedAt: start)], milestones: [])

        let progress = record.progress(now: now)
        #expect(progress.elapsedSeconds == 0)
        #expect(progress.milestoneFraction == 0)
        #expect(progress.targetFraction == nil)
        #expect(progress.savedMoney == 0)
        #expect(progress.avoidedConsumption == 0)
        #expect(progress.savedTime == 0)
        #expect(record.statistics(now: now).abstinenceFraction == nil)
    }

    private func makeTracker(startedAt: Date, targetAt: Date? = nil) -> Tracker {
        Tracker(
            id: UUID(),
            draft: TrackerDraft(
                name: "Coffee", category: .caffeine, icon: "coffee", color: "#775533", startedAt: startedAt,
                targetAt: targetAt, dailyConsumption: 24, consumptionUnit: "cups", dailyCost: 24, currency: "EUR",
                dailyLostTime: 1_440
            ),
            createdAt: startedAt,
            sortOrder: 0
        )
    }

    private func session(for tracker: Tracker, startedAt: Date, endedAt: Date? = nil) -> AbstinenceSession {
        AbstinenceSession(id: UUID(), trackerId: tracker.id, startedAt: startedAt, endedAt: endedAt)
    }
}
