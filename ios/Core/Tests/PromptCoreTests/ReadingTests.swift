import XCTest
@testable import PromptCore

final class ReadingTests: XCTestCase {
    func testNamesAndRecovery() {
        let text = "Omid visits Haimoo Roastery in Rajamäki today."
        XCTAssertEqual(Words.rows(text) { $0.count <= 18 }.map(\.text), ["Omid visits", "Haimoo Roastery in", "Rajamäki today."])
        var a = Aligner(text)
        for word in ["[unk]", "ki", "Rajamaki", "Omid"] { XCTAssertFalse(a.hear(word, partial: true)) }
        XCTAssertTrue(a.hear("Omid visits", partial: true))
        XCTAssertTrue(a.hear("in Rajamaki today", partial: false))
        XCTAssertTrue(a.complete)
        XCTAssertFalse(a.hear("in Rajamaki today", partial: false))
        XCTAssertEqual(a.target(visible: 4, first: 0), 0)
    }

    func testCorrectionsAndStaleResults() {
        var a = Aligner("the coffee will be ready soon. The coffee will be cold later.")
        XCTAssertTrue(a.hear("the coffee will be", partial: true))
        XCTAssertFalse(a.hear("will be", partial: true))
        XCTAssertTrue(a.hear("the coffee will be will be ready", partial: true))
        XCTAssertEqual(a.position, 5)
        for noise in ["","[music]","the coffee will be","thank you"] { XCTAssertFalse(a.hear(noise, partial: true)) }
        XCTAssertFalse(a.hear("the coffee will be cold later", partial: false, silence: 1.1))
        XCTAssertFalse(a.hear("the coffee will be cold later", partial: false, age: 1))
        XCTAssertEqual(a.position, 5)
    }

    func testUncertainJump() {
        var a = Aligner("today we explore cherry coffee beans under bright lights")
        XCTAssertTrue(a.hear("today we explore", partial: true))
        XCTAssertFalse(a.hear("today we explore coffee beans", partial: true))
        XCTAssertTrue(a.hear("today we explore cherry", partial: true))
        XCTAssertEqual(a.position, 4)
        XCTAssertTrue(a.hear("coffee beans under", partial: true))
        XCTAssertEqual(a.position, 7)
    }

    func testFinnishAndSixRowsSkipped() {
        let text = "Tänään teemme hyvää ruokaa. " + String(repeating: "Väliin jää pitkä lause. ", count: 6) +
            "Sekoita kuuma vesi ja kahvi hitaasti. Nauti yhdessä."
        var a = Aligner(text)
        XCTAssertTrue(a.hear("tänään teemme hyvaa ruokaa", partial: false))
        XCTAssertEqual(a.line, 1)
        XCTAssertFalse(a.hear("keksin jonkin oman jutun", partial: false))
        XCTAssertTrue(a.hear("laita kuuma vesi ja kahvi hitaasti", partial: false))
        XCTAssertEqual(a.line, 8)
        XCTAssertFalse(a.hear("tänään teemme hyvää ruokaa", partial: false))
        a.move(0)
        XCTAssertEqual(a.position, 0)
    }

    func testWrapAndShortLines() {
        let text = "Hello. Hi there. This is an extraordinarilylongword and another sentence."
        var a = Aligner(text, start: 2)
        for width in [12, 16, 20] {
            let rows = Words.rows(text) { $0.count <= width }
            a.layout(rows)
            XCTAssertTrue(rows.allSatisfy { $0.text.count <= width })
            XCTAssertEqual(rows.flatMap { Array($0.words) }, Array(Words.tokens(text).indices))
            XCTAssertEqual(a.position, 2)
            XCTAssertEqual(a.target(visible: 3, first: 0), 1)
        }
    }

    func testPauseAndFastHits() {
        for delay in [300, 800, 2000] {
            var m = Motion(pitch: 90)
            m.aim(90, at: 0)
            for ms in stride(from: 10, through: delay, by: 10) { m.frame(ms) }
            XCTAssertEqual(m.moving, delay < 2000)
            XCTAssertLessThanOrEqual(m.offset, 90)
            let speed = m.speed
            m.aim(160, at: delay)
            m.frame(delay + 10)
            XCTAssertLessThanOrEqual(m.speed - speed, 3.61)
        }
        var m = Motion(pitch: 90)
        m.aim(90, at: 0)
        m.frame(80)
        m.frame(162)
        let before = m.offset
        m.aim(180, at: 162)
        m.aim(160, at: 163)
        XCTAssertEqual(m.offset, before)
        m.pause(true, at: 164)
        m.frame(6000)
        XCTAssertEqual(m.offset, before)
        m.pause(false, at: 6000)
        for ms in stride(from: 6016, through: 9500, by: 16) { m.frame(ms) }
        XCTAssertEqual(m.offset, 180)
    }

    func testFastTargets() {
        for pitch in [72.0, 90.0, 120.0] {
            for hz in [60, 90, 120] {
                var motion = Motion(pitch: pitch)
                var previous = 0, catchup = -1, hits = 0, stops = 0
                var gap = 0.0, peak = 0.0, acceleration = 0.0
                for frame in 1...8*hz {
                    let ms = Int((Double(frame * 1000) / Double(hz)).rounded())
                    if hits < 6 && ms >= (hits + 1) * 162 {
                        hits += 1
                        motion.aim(pitch * Double(hits), at: hits * 162)
                        gap = max(gap, motion.target - motion.offset)
                    }
                    let speed = motion.speed, before = motion.offset
                    motion.frame(ms)
                    XCTAssertGreaterThanOrEqual(motion.offset, before)
                    XCTAssertLessThanOrEqual(motion.offset, motion.target)
                    peak = max(peak, motion.speed)
                    acceleration = max(acceleration, (motion.speed - speed) * 1000 / Double(ms - previous))
                    if hits < 6 && speed > 0 && !motion.moving { stops += 1 }
                    if catchup < 0 && motion.offset >= 5.8 * pitch { catchup = ms - 6 * 162 }
                    previous = ms
                }
                XCTAssertEqual(stops, 0)
                XCTAssertEqual(motion.offset, 6 * pitch)
                XCTAssertLessThanOrEqual(peak, 2.1 * pitch)
                XCTAssertLessThanOrEqual(acceleration, 4.001 * pitch)
                print(String(format: "FAST,%.0f,%d,%.2f,%.2f,%.2f,%d,%d", pitch, hz, peak, acceleration, gap, catchup, stops))
            }
        }
    }

    func testAndroidReplay() throws {
        let android = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
            .appendingPathComponent("../../../Results/android.csv")
        let reference = try String(contentsOf: android, encoding: .utf8).split(separator: "\n").dropFirst()
        var results = [String]()
        for pitch in [72,90,120] {
            for hz in [60,90,120] {
                for (take,times,targets,jump) in [
                    ("A",[1493,2022,3013,3517,5331,5589,7122],[21.6,32.4,54,159,174,189,234],3),
                    ("B",[2365,2628,3142,3474,3828,5277,5794],[21.6,32.4,43.2,54,159,174,189],4)
                ] {
                    let p = Double(pitch)
                    var m = Motion(pitch: p)
                    var hit = 0, stops = 0, catchup = -1, last = 0, over = 0
                    var peak = 0.0, accel = 0.0, gap = 0.0
                    for frame in 1...14*hz {
                        let now = Int((Double(frame * 1000) / Double(hz)).rounded())
                        if hit < times.count && now >= times[hit] {
                            m.aim(targets[hit] * p / 90, at: times[hit])
                            gap = max(gap, m.target - m.offset)
                            hit += 1
                        }
                        let before = m.offset, speed = m.speed
                        m.frame(now)
                        if m.offset > m.target || m.offset < before { over += 1 }
                        if hit < times.count && speed > 0 && !m.moving { stops += 1 }
                        if catchup < 0 && m.offset >= (159.0 / 90 - 0.2) * p { catchup = now - times[jump] }
                        peak = max(peak, m.speed)
                        accel = max(accel,(m.speed-speed) * 1000 / Double(now-last))
                        last = now
                    }
                    XCTAssertFalse(m.moving)
                    XCTAssertEqual(over, 0)
                    let data = String(format: "%.2f,%.2f,%.2f,%d,%d", peak, accel, gap, catchup, stops)
                    let line = "\(take),\(pitch),\(hz)," + data
                    XCTAssertTrue(reference.contains(Substring(line)), line)
                    results.append(line + ",\(over)")
                }
            }
        }
        XCTAssertEqual(results.count, 18)
        for line in results { print("REPLAY," + line) }
    }
}
