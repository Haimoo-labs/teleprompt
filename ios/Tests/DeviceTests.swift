import XCTest
import SwiftUI
import PromptCore
@testable import Kameraprompti

final class DeviceTests: XCTestCase {
    func testStartup() { XCTAssertTrue(Session().idle) }

    @MainActor
    func testScreens() async throws {
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.first as? UIWindowScene)
        let directory = URL.documentsDirectory.appending(path: "Simulaattori")
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let script = Library().current
        for (width, height) in [(390,844), (375,667), (844,390)] {
            let frame = CGRect(x: 0, y: 0, width: CGFloat(width), height: CGFloat(height))
            let window = UIWindow(windowScene: scene)
            window.frame = frame
            func render<V: View>(_ screen: V, _ name: String) async throws {
                let controller = UIHostingController(rootView: screen.preferredColorScheme(.dark).tint(.mint)
                    .dynamicTypeSize(width == 375 ? .xxLarge : .large))
                window.rootViewController = controller
                window.isHidden = false
                window.frame = frame
                controller.view.frame = frame
                controller.view.layoutIfNeeded()
                try await Task.sleep(nanoseconds: 270_000_000)
                controller.view.layoutIfNeeded()
                let image = UIGraphicsImageRenderer(bounds: frame).image { _ in
                    controller.view.drawHierarchy(in: frame, afterScreenUpdates: true)
                }
                let bytes = try XCTUnwrap(image.pngData())
                XCTAssertGreaterThan(bytes.count, 10000)
                try bytes.write(to: directory.appending(path: "\(width)-\(name).png"))
            }
            try await render(Editor(), "editori")
            for name in ["harjoittelu", "kuvaus", "tauko", "tulos"] {
                let studio = Studio(draft: script, camera: name != "harjoittelu")
                studio.ready = true
                studio.engine = .classic
                studio.session.reading = .listening
                studio.meter.value = 0.62
                if name != "harjoittelu" {
                    let id = try XCTUnwrap(studio.session.begin(seconds: 0))
                    studio.session.started(id)
                    studio.started = Date().addingTimeInterval(-65)
                    if name == "tauko" { studio.session.reading = .paused }
                    if name == "tulos" {
                        _ = studio.session.stop()
                        studio.session.finished(id)
                        studio.take = Take(url: Take.folder.appending(path: "koe.mov"), seconds: 65, warning: nil)
                    }
                }
                try await render(CameraScreen(studio: studio, settings: .constant(PanelSettings()), demonstration: true), name)
            }
            window.isHidden = true
        }
    }

    @MainActor
    func testPauseAndStaleResults() async throws {
        let studio = Studio(draft: Library().current, camera: true)
        studio.ready = true
        let id = try XCTUnwrap(studio.session.begin(seconds: 0))
        studio.session.started(id)
        studio.session.reading = .listening
        let old = studio.session.listener
        studio.pause()
        XCTAssertEqual(studio.session.video, .recording)
        XCTAssertEqual(studio.session.reading, .paused)
        studio.move(1)
        let position = studio.reader.position
        XCTAssertGreaterThan(position, 0)
        studio.pause()
        XCTAssertNotEqual(studio.session.listener, old)
        studio.capture.speech.phrase(Phrase(listener: old, text: "Tänään paahdamme kahvia", final: true,
            audioTime: clockSeconds(), wordEnd: nil, delivered: clockSeconds(), silence: 0, error: nil))
        try await Task.sleep(for: .milliseconds(150))
        XCTAssertEqual(studio.reader.position, position)
        XCTAssertEqual(studio.session.video, .recording)
        studio.move(0)
        XCTAssertEqual(studio.reader.position, 0)
    }

    @MainActor
    func testPrivateLog() async {
        let met = Metrics.shared
        met.delete()
        let studio = Studio(draft: Library().current, camera: false)
        studio.log("koe", 0.123)
        let preview = met.preview()
        XCTAssertTrue(preview.contains("123"))
        XCTAssertFalse(preview.contains("kahvia"))
        met.delete()
        XCTAssertFalse(met.preview().contains("koe"))
    }
}
