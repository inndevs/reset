import Foundation
import Testing
@testable import RESET

/// The numbered vectors are shared with the Android rule set and must stay identical on both platforms.
struct CompanionTests {
    private let now = Date(timeIntervalSince1970: 1_773_144_000) // 2026-03-10T12:00:00Z
    private let hour: Int64 = 3_600
    private let day: Int64 = 86_400
    private let halfDay: Int64 = 43_200
    private let twoWeeks: Int64 = 14 * 86_400
    private let utc = CompanionTests.calendar("UTC")

    @Test func vector01_dashboardWithoutRecordsGreets() {
        let cue = Companion.dashboardCue(records: [], now: now, calendar: utc)

        #expect(cue == CompanionCue(kind: .hello, mood: .calm, line: .hello))
    }

    @Test func vector02_scheduledStartIsSleepy() {
        expect(record(started: -2 * hour).companionCue(now: now, calendar: utc), .scheduled, .sleepy, .scheduled)
    }

    @Test func vector03_firstHoursAreCalm() {
        expect(record(started: 30 * 60).companionCue(now: now, calendar: utc), .first, .calm, .first)
    }

    @Test func vector04_closeToTheFirstMilestoneIsEager() {
        let cue = record(started: (11 * 60 + 20) * 60).companionCue(now: now, calendar: utc)

        expect(cue, .close, .eager, .close)
        #expect(cue.milestone?.durationSeconds == halfDay)
    }

    @Test func vector05_freshMilestoneCelebratesInFull() {
        let record = record(started: (12 * 60 + 10) * 60)
        let cue = record.companionCue(now: now, calendar: utc, celebratedSeconds: 0)

        expect(cue, .reached, .proud, .reached, .full)
        #expect(cue.milestone?.durationSeconds == halfDay)
        #expect(cue.trackerId == record.tracker.id)
        #expect(cue.sessionId == record.activeSession?.id)
    }

    @Test func vector06_celebratedMilestoneStaysProudWithoutCelebration() {
        let cue = record(started: (12 * 60 + 10) * 60).companionCue(now: now, calendar: utc, celebratedSeconds: halfDay)

        expect(cue, .reached, .proud, .reached, Celebration.none)
    }

    @Test func vector07_celebratedMilestoneFadesToSteadyAfterItsWindow() {
        let cue = record(started: 16 * hour).companionCue(now: now, calendar: utc, celebratedSeconds: halfDay)

        expect(cue, .steady, .calm, .steady3)
    }

    @Test func vector08_uncelebratedMilestoneStillCelebratesWithinADay() {
        let cue = record(started: 16 * hour).companionCue(now: now, calendar: utc, celebratedSeconds: 0)

        expect(cue, .reached, .proud, .reached, .full)
        #expect(cue.milestone?.durationSeconds == halfDay)
    }

    @Test func vector09_freshRestartShowsTheTotalThatStays() {
        let cue = record(started: 3 * hour, endedSeconds: [10 * day]).companionCue(now: now, calendar: utc)

        expect(cue, .restartFresh, .tender, .restartTotal)
        #expect(cue.seconds == 874_800)
    }

    @Test func vector10_freshRestartWithLittleHistoryHasNoTotal() {
        let cue = record(started: 3 * hour, endedSeconds: [5 * hour]).companionCue(now: now, calendar: utc)

        expect(cue, .restartFresh, .tender, .restart)
        #expect(cue.seconds == nil)
    }

    @Test func vector11_milestoneSoonAfterARestartCelebratesQuietly() {
        let cue = record(started: 25 * hour, endedSeconds: [10 * day])
            .companionCue(now: now, calendar: utc, celebratedSeconds: halfDay)

        expect(cue, .reached, .proud, .reached, .quiet)
        #expect(cue.milestone?.durationSeconds == day)
    }

    @Test func vector12_passingThePreviousLongestPeriodIsARecord() {
        let cue = record(started: 53 * hour, endedSeconds: [2 * day])
            .companionCue(now: now, calendar: utc, celebratedSeconds: day)

        expect(cue, .record, .proud, .record)
    }

    @Test func vector13_earlyAlcoholMilestoneIsSilentAndQuiet() {
        let cue = record(started: (12 * 60 + 10) * 60, category: .alcohol)
            .companionCue(now: now, calendar: utc, celebratedSeconds: 0)

        expect(cue, .reached, .proud, nil, .quiet)
        #expect(cue.milestone?.durationSeconds == halfDay)
    }

    @Test func vector14_earlyAlcoholPeriodIsSilent() {
        expect(record(started: 30 * 60, category: .alcohol).companionCue(now: now, calendar: utc), .first, .calm, nil)
    }

    @Test func vector15_reachedGoalIsProud() {
        let cue = record(started: 20 * day, targetAt: now.addingTimeInterval(-3_600))
            .companionCue(now: now, calendar: utc, celebratedSeconds: twoWeeks)

        expect(cue, .goal, .proud, .goal)
    }

    @Test func vector16_nightIsSleepy() {
        let night = Date(timeIntervalSince1970: 1_773_108_000) // 2026-03-10T02:00:00Z
        let cue = record(started: 20 * day, at: night).companionCue(now: night, calendar: utc, celebratedSeconds: twoWeeks)

        expect(cue, .night, .sleepy, .night)
    }

    @Test func vector17_recentRestartStaysTender() {
        let cue = record(started: 50 * hour, endedSeconds: [10 * day])
            .companionCue(now: now, calendar: utc, celebratedSeconds: day)

        expect(cue, .restartRecent, .tender, .restart)
    }

    @Test func vector18_dashboardPutsAFreshRestartBeforeAnotherTrackersMilestone() {
        let reached = record(started: (12 * 60 + 10) * 60)
        let restarted = record(started: 3 * hour, endedSeconds: [10 * day])

        let cue = Companion.dashboardCue(records: [reached, restarted], now: now, calendar: utc)

        expect(cue, .restartFresh, .tender, .restartTotal)
        #expect(cue.trackerId == restarted.tracker.id)
        #expect(cue.seconds == 874_800)
    }

    @Test func vector19_settlingStoresOldAndOutrankedMilestonesButNotAFreshOne() throws {
        let old = record(started: 20 * day)
        let restarted = record(started: 13 * hour, endedSeconds: [day])
        let fresh = record(started: (12 * 60 + 10) * 60)
        let oldSession = try #require(old.activeSession).id
        let restartedSession = try #require(restarted.activeSession).id

        let settled = Companion.settledCelebrations(records: [old, restarted, fresh], now: now, celebrated: [:])

        #expect(settled == [oldSession: twoWeeks, restartedSession: halfDay])
    }

    @Test func settlingKeepsTheHighestValueAndDropsSessionsThatNoLongerRun() throws {
        let running = record(started: 16 * hour)
        let scheduled = record(started: -2 * hour)
        let session = try #require(running.activeSession).id

        #expect(Companion.settledCelebrations(records: [running, scheduled], now: now,
                                              celebrated: [session: halfDay, UUID(): twoWeeks]) == [session: halfDay])
        // Never above what is reached now: sixteen hours in, that is the twelve-hour milestone.
        #expect(Companion.settledCelebrations(records: [running], now: now, celebrated: [session: twoWeeks]) == [session: halfDay])
        #expect(Companion.settledCelebrations(records: [running], now: now, celebrated: [:]) == [:])
        let waiting = try #require(scheduled.activeSession).id
        #expect(Companion.settledCelebrations(records: [scheduled], now: now, celebrated: [waiting: halfDay]) == [:])
    }

    @Test func settlingAfterTheStartMovedForwardLetsLaterMilestonesCelebrateAgain() throws {
        // Ten days in with one week celebrated, then the start is corrected to a day ago. The session keeps its id.
        let corrected = record(started: day)
        let session = try #require(corrected.activeSession).id

        let settled = Companion.settledCelebrations(records: [corrected], now: now, celebrated: [session: 7 * day])

        #expect(settled == [session: day])
        let later = now.addingTimeInterval(Double(2 * day + 600))
        let cue = corrected.companionCue(now: later, calendar: utc, celebratedSeconds: settled[session] ?? 0)
        expect(cue, .reached, .proud, .reached, .full)
        #expect(cue.milestone?.durationSeconds == 3 * day)
    }

    @Test func dashboardKeepsDashboardOrderOnTiesAndSkipsArchivedTrackers() throws {
        let first = record(started: 16 * hour, sortOrder: 0)
        let second = record(started: 17 * hour, sortOrder: 1)
        let firstSession = try #require(first.activeSession).id
        let secondSession = try #require(second.activeSession).id

        let tie = Companion.dashboardCue(records: [first, second], now: now, calendar: utc,
                                         celebrated: [firstSession: halfDay, secondSession: halfDay])
        #expect(tie.kind == .steady)
        #expect(tie.trackerId == first.tracker.id)

        let uncelebrated = Companion.dashboardCue(records: [first, second], now: now, calendar: utc,
                                                  celebrated: [firstSession: halfDay])
        #expect(uncelebrated.kind == .reached)
        #expect(uncelebrated.trackerId == second.tracker.id)

        var archived = first
        archived.tracker.archivedAt = now
        #expect(Companion.dashboardCue(records: [archived], now: now, calendar: utc).kind == .hello)
    }

    @Test func closeWindowIsATenthOfTheStepBetweenOneHourAndOneDay() {
        // 14 to 30 days: a tenth is 1.6 days, capped at one day.
        #expect(record(started: (29 * 24 - 1) * hour).companionCue(now: now, calendar: utc, celebratedSeconds: twoWeeks).kind == .steady)
        #expect(record(started: 29 * day).companionCue(now: now, calendar: utc, celebratedSeconds: twoWeeks).kind == .close)
        // 12 to 24 hours: a tenth is 72 minutes.
        #expect(record(started: (24 * 60 - 72) * 60).companionCue(now: now, calendar: utc, celebratedSeconds: halfDay).kind == .close)
        #expect(record(started: (24 * 60 - 73) * 60).companionCue(now: now, calendar: utc, celebratedSeconds: halfDay).kind != .close)
    }

    @Test func alcoholIsNeverEagerOrTalkativeBeforeSeventyTwoHours() {
        let early = record(started: (71 * 60 + 30) * 60, category: .alcohol)
            .companionCue(now: now, calendar: utc, celebratedSeconds: day)
        expect(early, .close, .calm, nil)

        let later = record(started: 73 * hour, category: .alcohol).companionCue(now: now, calendar: utc, celebratedSeconds: 0)
        expect(later, .reached, .proud, .reached, .full)

        // The override is literal: a scheduled alcohol tracker says nothing either.
        expect(record(started: -2 * hour, category: .alcohol).companionCue(now: now, calendar: utc), .scheduled, .sleepy, nil)
    }

    @Test func steadyLineRotatesWithTheLocalDate() {
        let evening = Date(timeIntervalSince1970: 1_773_172_800) // 2026-03-10T20:00:00Z
        let record = record(started: 16 * hour, at: evening)

        #expect(record.companionCue(now: evening, calendar: utc, celebratedSeconds: halfDay).line == .steady3)
        // 20:00 UTC on 10 March is 05:00 on 11 March in Tokyo: the next line, and no longer night.
        #expect(record.companionCue(now: evening, calendar: Self.calendar("Asia/Tokyo"), celebratedSeconds: halfDay).line == .steady1)
    }

    @Test func recentMilestoneCoversTheDayAfterItWasReached() {
        #expect(record(started: 11 * hour).recentMilestone(now: now) == nil)
        #expect(record(started: 12 * hour).recentMilestone(now: now)?.durationSeconds == halfDay)
        #expect(record(started: 47 * hour).recentMilestone(now: now)?.durationSeconds == day)
        #expect(record(started: 48 * hour).recentMilestone(now: now) == nil)
        #expect(record(started: 48 * hour).recentMilestone(now: now, windowSeconds: 2 * day)?.durationSeconds == day)
        #expect(record(started: -2 * hour).recentMilestone(now: now) == nil)
    }

    @Test @MainActor func celebratedStoreKeepsTheMaximumPerSessionAndSettlesToWhatIsReached() throws {
        let suite = "reset.tests.\(UUID().uuidString)"
        let defaults = try #require(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        let store = CelebratedStore(defaults: defaults)
        let running = record(started: 16 * hour)
        let session = try #require(running.activeSession).id

        store.mark(session, seconds: day)
        store.mark(session, seconds: halfDay)
        #expect(store.values == [session: day])
        #expect(CelebratedStore(defaults: defaults).values == [session: day])

        // Sixteen hours in, a stored day is more than is reached.
        store.settle(records: [running], now: now)
        #expect(store.values == [session: halfDay])
        #expect(CelebratedStore(defaults: defaults).values == [session: halfDay])
        store.settle(records: [], now: now)
        #expect(store.values == [:])
        store.mark(session, seconds: day)
        store.clear()
        #expect(CelebratedStore(defaults: defaults).values == [:])
    }

    private func expect(_ cue: CompanionCue, _ kind: CueKind, _ mood: RiloMood, _ line: CueLine?,
                        _ celebration: Celebration = .none, sourceLocation: SourceLocation = #_sourceLocation) {
        #expect(cue.kind == kind, sourceLocation: sourceLocation)
        #expect(cue.mood == mood, sourceLocation: sourceLocation)
        #expect(cue.line == line, sourceLocation: sourceLocation)
        #expect(cue.celebration == celebration, sourceLocation: sourceLocation)
    }

    private static func calendar(_ zone: String) -> Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: zone) ?? .gmt
        return calendar
    }

    /// A tracker whose running period began `started` seconds before `at`, after back-to-back ended periods of `endedSeconds`.
    private func record(started: Int64, endedSeconds: [Int64] = [], category: RESET.Category = .nicotine,
                        targetAt: Date? = nil, at: Date? = nil, sortOrder: Int = 0) -> TrackerRecord {
        let id = UUID()
        let start = (at ?? now).addingTimeInterval(-Double(started))
        let first = start.addingTimeInterval(-Double(endedSeconds.reduce(0, +)))
        var cursor = first
        var ended: [AbstinenceSession] = []
        for seconds in endedSeconds {
            let end = cursor.addingTimeInterval(Double(seconds))
            ended.append(AbstinenceSession(id: UUID(), trackerId: id, startedAt: cursor, endedAt: end))
            cursor = end
        }
        let draft = TrackerDraft(name: "Tracker", category: category, icon: "custom", color: "#087A68", startedAt: start, targetAt: targetAt)
        return TrackerRecord(
            tracker: Tracker(id: id, draft: draft, createdAt: first, sortOrder: sortOrder),
            sessions: ended + [AbstinenceSession(id: UUID(), trackerId: id, startedAt: start)],
            milestones: MilestoneDraft.defaults.map { Milestone(id: UUID(), trackerId: id, durationSeconds: $0.durationSeconds, title: "") }
        )
    }
}
