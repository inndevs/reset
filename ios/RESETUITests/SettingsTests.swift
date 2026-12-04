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
}
