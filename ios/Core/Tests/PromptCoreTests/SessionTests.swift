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
