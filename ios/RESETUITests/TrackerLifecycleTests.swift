import XCTest

final class TrackerLifecycleTests: XCTestCase {
    @MainActor
    func testCreatingTrackerAndRestartingKeepsTheTrackerAfterRelaunch() {
        let app = launchReset()
        let name = "Morning walk \(UUID().uuidString.prefix(6))"
        createTracker(named: name, in: app)

        let matchingTracker = app.staticTexts[name].firstMatch
        matchingTracker.tap()

        let newSession = app.buttons["trackerDetail.newSession"]
        XCTAssertTrue(newSession.waitForExistence(timeout: 5))
        newSession.tap()
        let confirm = app.buttons["newSession.save"]
        XCTAssertTrue(confirm.waitForExistence(timeout: 5))
        confirm.tap()
        XCTAssertTrue(newSession.waitForExistence(timeout: 5))

        app.terminate()
        app.launch()
        reveal(matchingTracker, in: app)
    }

    @MainActor
    func testArchivedTrackerStaysOffDashboardUntilRestoredFromSettings() {
        let app = launchReset()
        let name = "Afternoon walk \(UUID().uuidString.prefix(6))"
        createTracker(named: name, in: app)

        let tracker = app.staticTexts[name].firstMatch
        tracker.tap()
        let archive = app.buttons["trackerDetail.archive"]
        reveal(archive, in: app)
        archive.tap()
        let confirmArchive = app.alerts.buttons["Archive tracker"]
        XCTAssertTrue(confirmArchive.waitForExistence(timeout: 5))
        confirmArchive.tap()

        app.terminate()
        app.launch()
        XCTAssertTrue(app.buttons["dashboard.addTracker"].waitForExistence(timeout: 10))
        XCTAssertFalse(tracker.exists)

        app.tabBars.buttons["Settings"].tap()
        reveal(tracker, in: app)
        tracker.tap()
        XCTAssertTrue(app.staticTexts["Archived tracker"].waitForExistence(timeout: 5))

        let restore = app.buttons["trackerDetail.archive"]
        reveal(restore, in: app)
        restore.tap()
        let confirmRestore = app.alerts.buttons["Restore tracker"]
        XCTAssertTrue(confirmRestore.waitForExistence(timeout: 5))
        confirmRestore.tap()

        app.tabBars.buttons["Dashboard"].tap()
        reveal(tracker, in: app)
    }

    @MainActor
    func testDeletingTrackerReturnsToDashboard() {
        let app = launchReset()
        let name = "Tracker to delete \(UUID().uuidString.prefix(6))"
        createTracker(named: name, in: app)
        let tracker = app.staticTexts[name].firstMatch
        tracker.tap()

        let delete = app.buttons["trackerDetail.delete"]
        reveal(delete, in: app)
        delete.tap()
        let confirm = app.alerts.buttons["Delete"]
        XCTAssertTrue(confirm.waitForExistence(timeout: 5))
        confirm.tap()

        XCTAssertTrue(app.buttons["dashboard.addTracker"].waitForExistence(timeout: 5))
        XCTAssertFalse(tracker.exists)
    }

    @MainActor
    func testJournalNotePersistsAndDeletionRequiresConfirmation() {
        let app = launchReset()
        let suffix = UUID().uuidString.prefix(6)
        let name = "Evening walk \(suffix)"
        let note = "Walked after dinner \(suffix)"
        createTracker(named: name, in: app)

        app.tabBars.buttons["Timeline"].tap()
        filterTimeline(for: name, in: app)
        let addJournal = app.buttons["timeline.addJournal"]
        XCTAssertTrue(addJournal.waitForExistence(timeout: 5))
        addJournal.tap()

        let noteField = app.descendants(matching: .any)["journal.note"].firstMatch
        let save = app.buttons["journal.save"]
        XCTAssertTrue(noteField.waitForExistence(timeout: 5))
        XCTAssertFalse(save.isEnabled)
        noteField.tap()
        noteField.typeText(note)
        XCTAssertTrue(save.isEnabled)
        save.tap()

        let journalNote = app.staticTexts[note].firstMatch
        XCTAssertTrue(journalNote.waitForExistence(timeout: 5))
        app.terminate()
        app.launch()
        XCTAssertTrue(app.tabBars.buttons["Timeline"].waitForExistence(timeout: 10))
        app.tabBars.buttons["Timeline"].tap()
        filterTimeline(for: name, in: app)
        XCTAssertTrue(journalNote.waitForExistence(timeout: 5))

        let delete = app.buttons["Delete journal entry"]
        delete.tap()
        let cancel = app.alerts.buttons["Cancel"]
        XCTAssertTrue(cancel.waitForExistence(timeout: 5))
        cancel.tap()
        XCTAssertTrue(journalNote.exists)

        delete.tap()
        let confirmDelete = app.alerts.buttons["Delete"]
        XCTAssertTrue(confirmDelete.waitForExistence(timeout: 5))
        confirmDelete.tap()
        XCTAssertTrue(journalNote.waitForNonExistence(timeout: 5))
    }

    @MainActor
    private func launchReset() -> XCUIApplication {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()
        return app
    }

    @MainActor
    private func createTracker(named name: String, in app: XCUIApplication) {
        let addButton = app.buttons["dashboard.addTracker"]
        XCTAssertTrue(addButton.waitForExistence(timeout: 10))
        addButton.tap()

        let nameField = app.textFields["trackerEditor.name"]
        XCTAssertTrue(nameField.waitForExistence(timeout: 5))
        nameField.tap()
        if let defaultName = nameField.value as? String {
            nameField.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: defaultName.count))
        }
        nameField.typeText(name)
        app.buttons["trackerEditor.save"].tap()
        XCTAssertTrue(addButton.waitForExistence(timeout: 10))
        reveal(app.staticTexts[name].firstMatch, in: app)
    }

    @MainActor
    private func filterTimeline(for name: String, in app: XCUIApplication) {
        let filter = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Your trackers")).firstMatch
        XCTAssertTrue(filter.waitForExistence(timeout: 5))
        filter.tap()
        let option = app.buttons[name]
        XCTAssertTrue(option.waitForExistence(timeout: 5))
        option.tap()
    }

    @MainActor
    private func reveal(_ element: XCUIElement, in app: XCUIApplication) {
        for _ in 0..<8 {
            if element.isHittable { return }
            app.swipeUp()
        }
        XCTAssertTrue(element.isHittable)
    }
}
