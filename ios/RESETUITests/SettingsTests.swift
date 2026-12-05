import XCTest

final class SettingsTests: XCTestCase {
    @MainActor
    func testContactSupportIsVisibleInSettings() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()

        let settings = app.tabBars.buttons["Settings"]
        XCTAssertTrue(settings.waitForExistence(timeout: 10))
        settings.tap()

        let support = app.descendants(matching: .any)["Contact support"].firstMatch
        XCTAssertTrue(support.waitForExistence(timeout: 5))
        XCTAssertTrue(support.isHittable)
    }

    @MainActor
    func testAboutShowsRecoverySources() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()

        let settings = app.tabBars.buttons["Settings"]
        XCTAssertTrue(settings.waitForExistence(timeout: 10))
        settings.tap()

        let about = app.buttons["About"].firstMatch
        for _ in 0..<8 where !about.isHittable { app.swipeUp() }
        XCTAssertTrue(about.isHittable)
        about.tap()

        XCTAssertTrue(app.navigationBars["About"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Recovery sources"].exists)
        let source = app.descendants(matching: .any)["WHO — Tobacco cessation"].firstMatch
        XCTAssertTrue(source.isHittable)
    }
}
