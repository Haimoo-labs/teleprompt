import XCTest
@testable import PromptCore

final class SessionTests: XCTestCase {
    func testCancelAndRepeat() throws {
        var s = Session()
        let old = try XCTUnwrap(s.begin(seconds: 5))
        s.tick(old)
        XCTAssertEqual(s.video, .countdown(4))
        s.cancel()
        s.tick(old)
        XCTAssertEqual(s.video, .preview)
        for seconds in [0,3,5] {
            let previous = s.listener
            let id = try XCTUnwrap(s.begin(seconds: seconds))
            XCTAssertNotEqual(previous, s.listener)
            XCTAssertNil(s.begin(seconds: 0))
            for _ in 0..<seconds { s.tick(id) }
            s.started(old)
            XCTAssertEqual(s.video, .starting)
            s.started(id)
            s.reading = .paused
            XCTAssertEqual(s.video, .recording)
            XCTAssertTrue(s.stop())
            XCTAssertFalse(s.stop())
            s.finished(old)
            XCTAssertEqual(s.video, .finishing)
            s.finished(id)
            XCTAssertEqual(s.video, .result)
        }
    }
}

final class LibraryTests: XCTestCase {
    func testDrafts() throws {
        var library = Library()
        library.add(Draft(title: "Intro", text: String(repeating: "coffee ", count: 27), language: "en-US"))
        XCTAssertEqual(library.current.duration(at: 135), 12)
        let intro = library.current
        library.add(intro)
        XCTAssertNotEqual(intro.id, library.current.id)
        library.replace("Ensimmäinen kappale.\nJatka tästä.")
        library.current.language = "fi-FI"
        library.current.paragraph = 1
        XCTAssertEqual(library.current.start, 2)
        library.undo()
        XCTAssertEqual(library.current.text, intro.text)
        library.index = 2
        library.remove()
        library = try JSONDecoder().decode(Library.self, from: JSONEncoder().encode(library))
        library.undo()
        XCTAssertEqual(library.current.start, 2)
        XCTAssertEqual(library.current.language, "fi-FI")
        XCTAssertEqual(library.drafts[1], intro)
        library.replace("ABC", pasted: true)
        library.replace("XY", pasted: true)
        library.undo()
        XCTAssertEqual(library.current.text, "ABC")
    }
}
