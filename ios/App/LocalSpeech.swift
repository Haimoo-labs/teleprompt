import AVFoundation
import Speech

enum Engine: String {
    case analyzer = "SpeechAnalyzer"
    case classic = "SFSpeechRecognizer"
    case manual = "Käsiohjaus"

    static func local(_ language: String) async -> Engine {
        let locale = Locale(identifier: language)
        #if compiler(>=6.2)
        if #available(iOS 26, *), SpeechTranscriber.isAvailable,
           let supported = await SpeechTranscriber.supportedLocale(equivalentTo: locale),
           await SpeechTranscriber.installedLocales.contains(supported) { return .analyzer }
        #endif
        let tag = locale.identifier(.bcp47)
        if SFSpeechRecognizer.supportedLocales().contains(where: { $0.identifier(.bcp47) == tag }),
           let recognizer = SFSpeechRecognizer(locale: locale), recognizer.supportsOnDeviceRecognition,
           recognizer.locale.identifier(.bcp47) == tag { return .classic }
        return .manual
    }
}

struct Phrase {
    let listener: UUID
    let text: String
    let final: Bool
    let audioTime: Double
    let wordEnd: Double?
    let delivered: Double
    let silence: Double
    let error: String?
}

func clockSeconds() -> Double { ProcessInfo.processInfo.systemUptime }

// AVCapture supplies interleaved or planar PCM. Convert only on this branch.
final class SoundCopy {
    private var converter: AVAudioConverter?
    func pcm(_ sample: CMSampleBuffer) -> AVAudioPCMBuffer? {
        guard let desc = sample.formatDescription else { return nil }
        let format = AVAudioFormat(cmAudioFormatDescription: desc)
        guard let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(sample.numSamples)) else { return nil }
        buffer.frameLength = buffer.frameCapacity
        guard CMSampleBufferCopyPCMDataIntoAudioBufferList(sample, at: 0, frameCount: Int32(sample.numSamples),
            into: buffer.mutableAudioBufferList) == noErr else { return nil }
        return buffer
    }

    func convert(_ pcm: AVAudioPCMBuffer, to format: AVAudioFormat) -> AVAudioPCMBuffer? {
        if pcm.format == format { return pcm }
        if converter?.inputFormat != pcm.format || converter?.outputFormat != format {
            converter = AVAudioConverter(from: pcm.format, to: format)
        }
        let length = Double(pcm.frameLength) * format.sampleRate / pcm.format.sampleRate
        guard let converter, let result = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(ceil(length)) + 32) else { return nil }
        var used = false
        let status = converter.convert(to: result, error: nil) { _, flag in
            if used { flag.pointee = .noDataNow; return nil }
            used = true
            flag.pointee = .haveData
            return pcm
        }
        return status == .error ? nil : result
    }

    static func level(_ buffer: AVAudioPCMBuffer) -> Float {
        let n = Int(buffer.frameLength)
        guard n > 0 else { return 0 }
        var sum = 0.0
        if let data = buffer.floatChannelData?[0] {
            for i in 0..<n { let x = Double(data[i * buffer.stride]); sum += x * x }
        } else if let data = buffer.int16ChannelData?[0] {
            for i in 0..<n { let x = Double(data[i * buffer.stride]) / 32768; sum += x * x }
        } else if let data = buffer.int32ChannelData?[0] {
            for i in 0..<n { let x = Double(data[i * buffer.stride]) / 2147483648; sum += x * x }
        }
        return Float(sqrt(sum / Double(n)))
    }
}

final class LocalSpeech {
    let queue = DispatchQueue(label: "fi.haimoo.puhe", qos: .userInitiated)
    private let slots = DispatchSemaphore(value: 5)
    private let copy = SoundCopy()
    private var task: SFSpeechRecognitionTask?
    private var recognizer: SFSpeechRecognizer?
    private var feed: ((AVAudioPCMBuffer) -> Bool)?
    private var origin: Double?
    private var cancel: (() -> Void)?
    private var epoch = UUID()
    private var listener = UUID()
    private var lastSound = 0.0, end = 0.0, meterTime = 0.0
    private var dropped = 0
    private var attempts = 0
    private var active = false
    var phrase: (Phrase) -> Void = { _ in }
    var ready: (UUID) -> Void = { _ in }
    var level: (Float, Double, Int) -> Void = { _,_,_ in }

    func offer(_ sample: CMSampleBuffer) {
        // Called serially by the capture queue. Never wait for recognition.
        guard slots.wait(timeout: .now()) == .success else { dropped += 1; return }
        let arrival = clockSeconds(), loss = dropped
        dropped = 0
        queue.async { [self] in
            defer { slots.signal() }
            guard let pcm = copy.pcm(sample) else { return }
            let rms = SoundCopy.level(pcm)
            if rms > 0.003 { lastSound = arrival }
            end = arrival
            let age = clockSeconds() - arrival
            if arrival - meterTime > 0.055 || loss > 0 {
                level(rms, age, loss)
                meterTime = arrival
            }
            guard age < 0.45, let feed else { return }
            guard feed(pcm) else {
                deliver("", true, error: "Äänen muunnos epäonnistui")
                reset()
                return
            }
            if origin == nil { origin = arrival - Double(pcm.frameLength) / pcm.format.sampleRate }
            if !active { ready(listener); active = true }
        }
    }

    func start(_ id: UUID, _ engine: Engine, _ language: String, _ hints: [String]) {
        queue.async { [self] in
            reset()
            listener = id
            attempts = 0
            guard engine != .manual else { return }
            let locale = Locale(identifier: language)
            #if compiler(>=6.2)
            if #available(iOS 26, *), engine == .analyzer {
                analyze(locale, token: epoch)
                return
            }
            #endif
            classic(locale, hints)
        }
    }

    func stop() { queue.async { self.reset() } }
    private func reset() {
        epoch = UUID()
        feed = nil
        origin = nil
        cancel?()
        cancel = nil
        recognizer = nil
        task?.cancel()
        task = nil
        active = false
        lastSound = 0
        end = 0
    }

    private func deliver(_ text: String, _ final: Bool, time: Double? = nil, error: String? = nil) {
        let stamp = time.flatMap { value in value > 0 && value.isFinite ? origin.map { $0 + value } : nil }
        phrase(Phrase(listener: listener, text: text, final: final, audioTime: end,
                      wordEnd: stamp, delivered: clockSeconds(), silence: end - lastSound, error: error))
    }

    private func classic(_ locale: Locale, _ hints: [String]) {
        guard let service = SFSpeechRecognizer(locale: locale), service.supportsOnDeviceRecognition,
              service.isAvailable else { deliver("", true, error: "Paikallinen tunnistus ei ole käytössä"); return }
        recognizer = service
        let request = SFSpeechAudioBufferRecognitionRequest()
        request.requiresOnDeviceRecognition = true
        request.shouldReportPartialResults = true
        request.contextualStrings = hints
        let token = epoch
        feed = { [weak self] pcm in
            guard let audio = self?.copy.convert(pcm, to: request.nativeAudioFormat) else { return false }
            if audio.frameLength > 0 { request.append(audio) }
            return true
        }
        task = service.recognitionTask(with: request) { [weak self] result, error in
            guard let self else { return }
            self.queue.async {
                guard self.epoch == token else { return }
                if let result {
                    self.attempts = 0
                    let text = result.bestTranscription
                    let end = text.segments.last.map { $0.timestamp + $0.duration }
                    self.deliver(text.formattedString, result.isFinal, time: end)
                }
                if result?.isFinal == true || error != nil {
                    self.reset()
                    if error != nil { self.attempts += 1 }
                    if self.attempts <= 2 { self.classic(locale, hints) }
                    else { self.deliver("", true, error: "Puheenseuranta katkesi") }
                }
            }
        }
    }

    #if compiler(>=6.2)
    private func enqueue(_ token: UUID, _ action: @escaping (LocalSpeech) -> Void) {
        queue.async { if self.epoch == token { action(self) } }
    }

    @available(iOS 26, *)
    private func analyze(_ locale: Locale, token: UUID) {
        let worker = Task { [weak self] in
            guard let self else { return }
            let module = SpeechTranscriber(locale: locale, preset: .timeIndexedProgressiveTranscription)
            let analyzer = SpeechAnalyzer(modules: [module])
            let (stream, input) = AsyncStream.makeStream(of: AnalyzerInput.self, bufferingPolicy: .bufferingNewest(5))
            do {
                guard let format = await SpeechAnalyzer.bestAvailableAudioFormat(compatibleWith: [module]) else {
                    throw CocoaError(.featureUnsupported)
                }
                try await analyzer.start(inputSequence: stream)
                enqueue(token) { service in
                    service.feed = { [weak service] pcm in
                        guard let audio = service?.copy.convert(pcm, to: format) else { return false }
                        if audio.frameLength == 0 { return true }
                        if case .dropped = input.yield(AnalyzerInput(buffer: audio)) { service?.level(0, 0, 1) }
                        return true
                    }
                }
                for try await result in module.results {
                    let text = String(result.text.characters)
                    enqueue(token) { $0.deliver(text, result.isFinal, time: result.range.end.seconds) }
                }
            } catch {
                enqueue(token) { $0.deliver("", true, error: "Paikallinen puhemalli ei vastaa") }
            }
            input.finish()
            await analyzer.cancelAndFinishNow()
        }
        cancel = { worker.cancel() }
    }
    #endif
}
