import Foundation

// Distances in screen points, speeds and limits in row pitches per second.
public struct Motion {
    public let pitch: Double
    public private(set) var offset = 0.0, target = 0.0, speed = 0.0
    private var frameTime = 0, lastHit = 0
    private var cadence = 0.0
    private var hits: [(Int, Double)] = []
    private var paused = false
    public var moving: Bool { !paused && offset < target }

    public init(pitch: Double, offset: Double = 0) {
        self.pitch = pitch
        self.offset = offset
        self.target = offset
    }

    public mutating func pause(_ value: Bool, at now: Int) {
        paused = value
        hits.removeAll()
        speed = 0
        cadence = 0
        frameTime = now
        lastHit = now
    }

    public mutating func aim(_ points: Double, at now: Int) {
        guard !paused && points > target else { return }
        if !moving { frameTime = now }
        if now - lastHit > 1600 { hits.removeAll() }
        hits.append((now, points))
        while hits.count > 6 || now - hits[0].0 > 2800 { hits.removeFirst() }
        let (start, origin) = hits[0]
        cadence = min(2.1, (points - origin) * 1000 / (pitch * Double(max(600, now - start))))
        target = points
        lastHit = now
    }

    public mutating func frame(_ now: Int) {
        guard moving && now > frameTime else { return }
        let dt = Double(min(40, now - frameTime)) / 1000
        frameTime = now
        let gap = (target - offset) / pitch, v = speed / pitch
        let silence = Double(now - lastHit) / 1000
        let desired: Double
        if silence > 0.8 && gap < 0.2 && v > 0 {
            desired = min(v, 2.6 * gap / max(0.04, 1.95 - silence))
        } else {
            let cruise = 0.80 + 0.32 * cadence + 0.42 * gap
            desired = min(3.4 * gap, 2.2 * gap + 0.4 * cadence, cruise + max(0, gap - 1.2))
        }
        let half = 5 * dt / 2
        let safe = sqrt(max(0, half * half + 10 * gap - 5 * dt * v)) - half
        let drive = min(4, 2.7 + 0.3 * cadence + max(0, gap - 1.2) * 3)
        let next = max(0, v - 5 * dt, min(2.1, desired, safe, v + drive * dt))
        offset = min(target, offset + (v + next) * 0.5 * dt * pitch)
        speed = next * pitch
        if target - offset < 0.01 && next <= 5 * dt {
            offset = target
            speed = 0
        }
    }
}
