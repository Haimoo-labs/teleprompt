import Foundation

public enum Video: Equatable {
    case preview, countdown(Int), starting, recording, finishing, result
}
public enum Reading: Equatable {
    case preparing, listening, searching, paused, complete, manual
}
public struct Session {
    public private(set) var video = Video.preview
    public private(set) var take = UUID()
    public private(set) var listener = UUID()
    public var reading = Reading.preparing
    public var idle: Bool { video == .preview || video == .result }
    private var prior = Video.preview
    public init() {}
    public mutating func invalidate() { listener = UUID() }
    public mutating func begin(seconds: Int) -> UUID? {
        guard idle else { return nil }
        prior = video
        take = UUID()
        invalidate()
        video = seconds == 0 ? .starting : .countdown(seconds)
        return take
    }
    public mutating func tick(_ id: UUID) {
        guard take == id, case let .countdown(n) = video else { return }
        video = n > 1 ? .countdown(n - 1) : .starting
    }
    public mutating func cancel() {
        guard case .countdown = video else { return }
        take = UUID()
        video = prior
    }
    public mutating func started(_ id: UUID) {
        if id == take && video == .starting { video = .recording }
    }
    public mutating func stop() -> Bool {
        guard video == .starting || video == .recording else { return false }
        invalidate()
        video = .finishing
        return true
    }
    public mutating func finished(_ id: UUID) {
        guard take == id, !idle else { return }
        invalidate()
        video = .result
    }
}
