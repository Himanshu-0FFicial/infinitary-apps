import XCTest

/// The task-files part (scripts/phone-test-plan.ts): its test and the steps only it takes.
extension PhoneJourney {
    /// INF-9315's plan, part files-place-phone, as the captain answered it: the phone's task record has the Mac's Files
    /// tab, in the Mac's place (Info, Cards, Files, Activity, Crewmate) with the number of items beside it, and the
    /// Mac's list: one group per card, newest card first, under a link that opens that card; a group's files are a
    /// card's rows with Open, its pictures thumbnails that open the picture viewer, which steps through every picture of
    /// the list, its recordings thumbnails that play, and its sound clips rows with Listen.
    /// Data: one task's two cards (`raiseTaskFiles`, tests/helpers/phoneTaskFiles.ts), each kept and verified as the
    /// host keeps a crewmate's card: the past card holds the letter, the gauge note and two pictures, the open card the
    /// same letter, the repair form, the gauge picture again, a picture of its own, a recording and a sound clip.
    /// Completion: the tab reads 8 in its place; the open card's group comes first with the letter and the form, then the
    /// past card's with only the gauge note, since the letter is listed once by the newest card holding it; the viewer
    /// opens at the pressed picture and steps through the three distinct pictures in the list's order; the recording
    /// plays to its end; Listen plays the clip in a strip that goes when another tab shows; Open shows the letter in the
    /// system viewer; the past card's link shows that card on Home. The same record's Timeline tab (#457) sits after
    /// Info and before Cards and draws the desktop's lanes, and a press on a lane lists its stretches. In Arabic with
    /// Egypt's digits (INF-14151), the viewer opened at the second picture counts it ٢ من ٣.
    func testTaskFiles() async throws {
        try await launchJoined()
        let fixture = try await home("task-files-fixture")
        let newer = try XCTUnwrap(fixture["newer"] as? [String: Any])
        let title = try XCTUnwrap(newer["title"] as? String)
        let longKey = try XCTUnwrap(fixture["longKey"] as? String)
        func any(_ id: String) -> XCUIElement { app.descendants(matching: .any).matching(identifier: id).firstMatch }
        func press(_ id: String) {
            let button = any(id)
            XCTAssertTrue(button.waitForPresence(timeout: 15), "\(id)\n\(app.debugDescription)")
            tapOnPhone(button)
        }
        showCard(title)

        press("card-menu")
        press("card-share")
        XCTAssertTrue(any("share-files").waitForPresence(timeout: 30), app.debugDescription)
        let sheet = app.scrollViews.containing(.any, identifier: "share-sheet").firstMatch
        for _ in 0..<8 where !any("share-files").isHittable { sheet.swipeUp(velocity: .slow) }
        picture("long-share")
        press("share-files")
        XCTAssertTrue(app.staticTexts["meter-readings.txt"].waitForPresence(timeout: 10), app.debugDescription)
        sheet.swipeUp(velocity: .slow)
        picture("long-share-open")
        press("share-close")

        press("card-task-key")
        press("task-record-key-\(longKey)")
        XCTAssertTrue(app.staticTexts["Write the building report"].firstMatch.waitForPresence(timeout: 15), app.debugDescription)
        XCTAssertTrue(any("task-record-attention-more").waitForPresence(timeout: 15), app.debugDescription)
        picture("long-waiting-on")
        press("task-record-attention-more")
        XCTAssertTrue(any("task-record-attention-more-rows").waitForPresence(timeout: 10), app.debugDescription)
        picture("long-waiting-on-open")
        press("task-record-attention-more")
        press("drop-task")
        XCTAssertTrue(any("drop-confirm").waitForPresence(timeout: 10), app.debugDescription)
        picture("long-drop-question")
        let more = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'drop-question-more-'")).firstMatch
        XCTAssertTrue(more.waitForPresence(timeout: 10), app.debugDescription)
        tapOnPhone(more)
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label ENDSWITH 'Send the report'")).firstMatch.waitForPresence(timeout: 10), app.debugDescription)
        XCTAssertTrue(any("drop-cancel").isHittable && any("drop-confirm").isHittable, app.debugDescription)
        picture("long-drop-question-open")
        press("drop-cancel")
        XCTAssertTrue(any("drop-task").waitForPresence(timeout: 10), app.debugDescription)
    }
}
