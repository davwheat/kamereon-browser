import XCTest

final class DemoSmokeTests: XCTestCase {
    override func setUp() {
        continueAfterFailure = false
    }

    func testDemoOpensEveryDestination() {
        let app = XCUIApplication()
        app.launch()

        let tabs = ["Car", "Charge", "Climate", "Inspect"]
        let carTab = app.buttons[tabs[0]].firstMatch
        if !carTab.waitForExistence(timeout: 5) {
            let makerTile = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Nissan'")).firstMatch
            XCTAssertTrue(makerTile.waitForExistence(timeout: 15), "Neither the sign-in screen nor the main screen appeared")
            let demo = app.buttons["Try the demo"]
            // The demo entry sits under the maker tiles, and has no label until it scrolls onto the screen.
            if !demo.exists {
                app.swipeUp()
            }
            XCTAssertTrue(demo.waitForExistence(timeout: 5), "No demo entry on the sign-in screen")
            demo.tap()
            XCTAssertTrue(carTab.waitForExistence(timeout: 20), "The demo didn't open the main screen")
        }

        for tab in tabs {
            XCTAssertTrue(app.buttons[tab].firstMatch.waitForExistence(timeout: 10), "No \(tab) destination")
            // The Car screen has its own Charge and Climate shortcuts. The navigation bar comes last in the tree.
            let matches = app.buttons.matching(identifier: tab)
            matches.element(boundBy: matches.count - 1).tap()
            // Lets the transition and the first data load settle before the screenshot.
            Thread.sleep(forTimeInterval: 2.5)
            let screenshot = XCTAttachment(screenshot: app.screenshot())
            screenshot.name = tab
            screenshot.lifetime = .keepAlways
            add(screenshot)
        }
    }
}
