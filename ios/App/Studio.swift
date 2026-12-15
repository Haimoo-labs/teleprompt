import AVFoundation
import Photos
import Speech
import SwiftUI
import PromptCore

final class Metrics {
    static let shared = Metrics()
    private let queue = DispatchQueue(label: "fi.haimoo.mittarit", qos: .utility)
    private let file = URL.applicationSupportDirectory.appending(path: "mittaus.csv")
    private let header = "uptime_ms,otto,kieli,moottori,kuvaus,tapahtuma,sana,viive_ms,arvo,lämpötila\n"

    func add(_ id: UUID, _ language: String, _ engine: Engine, _ filming: Bool, _ event: String,
             _ word: Int, _ delay: Double, _ value: Double) {
        let line = "\(Int(clockSeconds()*1000)),\(id),\(language),\(engine.rawValue),\(filming),\(event),\(word),\(Int(delay*1000)),\(value),\(ProcessInfo.processInfo.thermalState.rawValue)\n"
        queue.async { [self] in
            try? FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
            if !FileManager.default.fileExists(atPath: file.path) { try? Data(header.utf8).write(to: file) }
            guard let handle = try? FileHandle(forWritingTo: file) else { return }
            defer { try? handle.close() }
            do {
                if try handle.seekToEnd() < 5_000_000 { try handle.write(contentsOf: Data(line.utf8)) }
            } catch { return }
        }
    }
    func preview() -> String { queue.sync { (try? String(contentsOf: file, encoding: .utf8)) ?? header } }
    func delete() { queue.sync { try? FileManager.default.removeItem(at: file) } }
}

private final class Tracker {
    private let queue = DispatchQueue(label: "fi.haimoo.kohdistus", qos: .userInitiated)
    private var reader: Aligner
    init(_ reader: Aligner) { self.reader = reader }
    func reset(_ value: Aligner) { queue.async { self.reader = value } }
    func accept(_ p: Phrase, completion: @escaping (Aligner, Bool) -> Void) {
        queue.async {
            let advanced = self.reader.hear(p.text, partial: !p.final, silence: p.silence, age: clockSeconds() - p.audioTime)
            completion(self.reader, advanced)
        }
    }
}

@MainActor
final class Studio: ObservableObject {
    let draft: Draft
    let camera: Bool
    let capture = Capture()
    private let tracker: Tracker
    @Published var reader: Aligner
    @Published var session = Session()
    @Published var engine = Engine.manual
    @Published var front = true
    @Published var quality = ""
    @Published var ready = false
    @Published var warning = ""
    @Published var trackingWarning = ""
    @Published var take: Take?
    @Published var started = Date()
    @Published var revision = 0
    @Published var exported = ""
    @Published var accessDenied = false
    let meter = Meter()
    private var countdown: Task<Void, Never>?
    private var attempt = UUID()
    private var lastMatch = 0.0, lastMeter = 0.0
    private var layoutID = UUID()
    private var closing = false
    private var background = UIBackgroundTaskIdentifier.invalid
    private var watchdog: Task<Void, Never>?
    private var exit: (() -> Void)?
    private var resuming = false
    var manual: Bool { engine == .manual || session.reading == .manual }
    var canStep: Bool { session.reading == .paused || manual }

    init(draft: Draft, camera: Bool) {
        self.draft = draft
        self.camera = camera
        let reader = Aligner(draft.text, start: draft.start)
        self.reader = reader
        tracker = Tracker(reader)
        capture.configured = { [weak self] quality in
            DispatchQueue.main.async { self?.configured(quality) }
        }
        capture.problem = { [weak self] error in
            DispatchQueue.main.async { self?.interrupt(error) }
        }
        capture.started = { [weak self] id, issue in
            DispatchQueue.main.async { self?.confirmed(id, issue) }
        }
        capture.finished = { [weak self] id, result in
            DispatchQueue.main.async { self?.finish(id, result) }
        }
        capture.speech.ready = { [weak self] id in
            DispatchQueue.main.async {
                guard let self, self.session.listener == id else { return }
                self.session.reading = self.reader.complete ? .complete : .listening
            }
        }
        capture.speech.phrase = { [weak self] p in
            DispatchQueue.main.async { self?.match(p) }
        }
        capture.speech.level = { [weak self] rms, delay, lost in
            DispatchQueue.main.async { self?.sound(rms, delay, lost) }
        }
    }

    func log(_ name: String, _ delay: Double = 0, _ value: Double = 0) {
        Metrics.shared.add(session.take, draft.language, engine, session.video == .recording,
                           name, reader.position, delay, value)
    }

    func open() async {
        guard session.idle && !closing else { return }
        let token = UUID()
        attempt = token
        ready = false
        accessDenied = false
        warning = ""
        trackingWarning = ""
        suspendReading()
        session.reading = .preparing
        let allowed = camera ? await AVCaptureDevice.requestAccess(for: .video) : true
        if !allowed {
            guard token == attempt else { return }
            accessDenied = true
            warning = "Kameralupa puuttuu"
            session.reading = .manual
            return
        }
        guard token == attempt else { return }
        guard await AVCaptureDevice.requestAccess(for: .audio) else {
            guard token == attempt else { return }
            accessDenied = true
            warning = "Mikrofonilupa puuttuu"
            session.reading = .manual
            return
        }
        guard token == attempt else { return }
        let possible = await Engine.local(draft.language)
        guard token == attempt else { return }
        if possible == .manual {
            engine = .manual
            trackingWarning = "Paikallinen malli puuttuu. Käytä rivipainikkeita."
        } else {
            let granted = await withCheckedContinuation { wait in
                SFSpeechRecognizer.requestAuthorization { wait.resume(returning: $0 == .authorized) }
            }
            guard token == attempt else { return }
            engine = granted ? possible : .manual
            if !granted {
                accessDenied = true
                trackingWarning = "Puheentunnistuslupa puuttuu. Käsiohjaus on käytössä."
            }
        }
        guard token == attempt && !closing else { return }
        capture.prepare(camera: camera, front: front)
    }

    private func configured(_ format: String) {
        guard !closing, session.idle else { return }
        quality = format
        ready = true
        lastMeter = clockSeconds()
        log("valmis")
        listen()
        watchdog?.cancel()
        watchdog = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(1))
                guard let self, !Task.isCancelled && self.ready else { return }
                if clockSeconds() - self.lastMeter > 2 {
                    self.warning = "Mikrofonilta ei tule ääntä"
                    self.log("mikrofonikatko")
                }
                if self.session.video == .recording && !self.space(minimum: 30_000_000) {
                    self.warning = "Tila loppumassa. Vapauta tilaa asetuksissa."
                    self.stop(interrupted: true)
                }
            }
        }
    }

    private func sound(_ rms: Float, _ delay: Double, _ lost: Int) {
        lastMeter = clockSeconds()
        if warning == "Mikrofonilta ei tule ääntä" { warning = "" }
        let level = min(1, sqrt(Double(rms)) * 3)
        meter.value += (level - meter.value) * (level > meter.value ? 0.65 : 0.3)
        if lost > 0 || delay > 0.1 { log("tunnistusjono", delay, Double(lost)) }
        if rms > 0.006 && session.reading == .listening && lastMeter - lastMatch > 3 {
            session.reading = .searching
        }
    }

    func layout(_ rows: [Row]) {
        guard rows != reader.rows else { return }
        reader.layout(rows)
        syncReader()
    }

    private func syncReader() {
        layoutID = UUID()
        reader.clearPartial()
        tracker.reset(reader)
        revision += 1
    }

    private func match(_ p: Phrase) {
        guard p.listener == session.listener, session.reading != .paused, !reader.complete else { return }
        if let message = p.error {
            trackingWarning = message + " · jatka käsin"
            session.reading = .manual
            suspendReading()
            log("tunnistusvirhe")
            return
        }
        let layout = layoutID
        tracker.accept(p) { [weak self] next, advanced in
            DispatchQueue.main.async {
                guard let self, layout == self.layoutID, self.session.listener == p.listener else { return }
                self.log(p.final ? "lopullinen" : "osatulos", p.delivered - p.audioTime, p.silence)
                if advanced {
                    self.reader = next
                    self.lastMatch = clockSeconds()
                    if let end = p.wordEnd, end <= self.lastMatch {
                        self.log("sanan_loppuarvio", self.lastMatch - end)
                    }
                    self.session.reading = next.complete ? .complete : .listening
                }
                self.log(next.decision, clockSeconds() - p.delivered)
            }
        }
    }

    private func suspendReading() {
        session.invalidate()
        capture.speech.stop()
    }

    func listen() {
        guard ready, session.video != .finishing else { return }
        session.invalidate()
        reader.clearPartial()
        tracker.reset(reader)
        lastMatch = clockSeconds()
        session.reading = engine == .manual ? .manual : .preparing
        let hints = draft.text.split(whereSeparator: \.isWhitespace).filter { $0.first?.isUppercase == true }
        capture.speech.start(session.listener, engine, draft.language, hints.prefix(60).map { String($0.prefix(60)) })
    }

    func pause() {
        if session.reading == .paused { listen() }
        else { suspendReading(); session.reading = .paused }
        log("tekstitauko")
    }

    func move(_ row: Int) {
        reader.move(row)
        syncReader()
        if session.reading != .paused && session.reading != .manual { listen() }
        log("käsin")
    }

    private func space(minimum: Int64) -> Bool {
        let info = try? URL.documentsDirectory.resourceValues(forKeys: [.volumeAvailableCapacityForImportantUsageKey])
        return (info?.volumeAvailableCapacityForImportantUsage ?? Int64.max) > minimum
    }

    func begin(new: Bool, delay: Int) {
        guard camera, ready, session.idle else { return }
        guard space(minimum: 120_000_000) else { warning = "Vapauta tallennustilaa ja yritä uudelleen"; return }
        guard let id = session.begin(seconds: delay) else { return }
        warning = ""
        suspendReading()
        session.reading = .preparing
        countdown = Task {
            for _ in 0..<delay {
                try? await Task.sleep(for: .seconds(1))
                if Task.isCancelled { return }
                session.tick(id)
            }
            guard session.take == id, session.video == .starting else { return }
            if new { reader.move(0) }
            syncReader()
            log("aloitus")
            capture.begin(id)
            try? await Task.sleep(for: .seconds(5))
            if session.take == id && session.video == .starting {
                warning = "Kuva tai ääni puuttuu"
                stop(interrupted: true)
            }
        }
    }

    func cancel() {
        countdown?.cancel()
        session.cancel()
        listen()
    }

    private func confirmed(_ id: UUID, _ issue: String) {
        guard session.take == id, !session.idle else { return }
        if !issue.isEmpty {
            warning = issue
            log("kirjoitusvirhe")
            if issue == "Kirjoitus ei käynnistynyt" { stop(interrupted: true) }
            return
        }
        guard session.video == .starting else { return }
        session.started(id)
        started = Date()
        listen()
        log("tallentaa")
    }

    func stop(interrupted: Bool = false) {
        guard session.stop() else { return }
        capture.speech.stop()
        log(interrupted ? "keskeytys" : "lopetus")
        background = UIApplication.shared.beginBackgroundTask(withName: "Videon viimeistely") { [weak self] in
            DispatchQueue.main.async { self?.endBackground() }
        }
        capture.end(session.take, interrupted: interrupted)
    }

    private func endBackground() {
        if background != .invalid {
            UIApplication.shared.endBackgroundTask(background)
            background = .invalid
        }
    }

    private func finish(_ id: UUID, _ result: Take) {
        guard id == session.take else { return }
        session.finished(id)
        take = result
        exported = ""
        log(result.warning == nil ? "tallennettu" : "tarkista", result.seconds)
        endBackground()
        if closing { close() }
        else if resuming { resume() }
        else { listen() }
    }

    func interrupt(_ reason: String) {
        attempt = UUID()
        ready = false
        watchdog?.cancel()
        if case .countdown = session.video { cancel() }
        stop(interrupted: true)
        suspendReading()
        capture.shutdown()
        session.reading = .manual
        warning = reason
    }

    func resume() {
        if !session.idle { resuming = true; return }
        resuming = false
        if !ready || accessDenied { Task { await open() } }
    }

    func close(_ dismiss: (() -> Void)? = nil) {
        if let dismiss { exit = dismiss }
        closing = true
        attempt = UUID()
        if case .countdown = session.video { cancel() }
        if !session.idle { stop(); return }
        watchdog?.cancel()
        capture.shutdown()
        exit?()
    }

    func export(_ result: Take) async {
        guard await PHPhotoLibrary.requestAuthorization(for: .addOnly) == .authorized else {
            accessDenied = true
            exported = "Kuvat-lupa puuttuu. Alkuperäinen säilyy."
            return
        }
        do {
            try await PHPhotoLibrary.shared().performChanges {
                PHAssetChangeRequest.creationRequestForAssetFromVideo(atFileURL: result.url)
            }
            exported = "Kopioitu Kuviin"
        } catch { exported = "Vienti epäonnistui. Alkuperäinen säilyy." }
    }
}

final class Meter: ObservableObject {
    @Published var value = 0.0
}
