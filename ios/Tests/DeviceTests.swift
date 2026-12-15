import XCTest
import PromptCore
@testable import Kameraprompti

final class DeviceTests: XCTestCase {
    func testStartup() { XCTAssertTrue(Session().idle) }
}
