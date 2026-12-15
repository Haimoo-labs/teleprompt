import AVFoundation
import Foundation

struct Take: Identifiable {
    let url: URL
    let seconds: Double
    let warning: String?
    var id: String { url.lastPathComponent }
    static var folder: URL {
        URL.documentsDirectory.appending(path: "Otot", directoryHint: .isDirectory)
    }
    static func inspect(_ url: URL, interrupted: Bool) async -> Take {
        let asset = AVURLAsset(url: url)
        var reason: String?
        var seconds = 0.0
        do {
            let time = try await asset.load(.duration).seconds
            let video = try await asset.loadTracks(withMediaType: .video)
            let audio = try await asset.loadTracks(withMediaType: .audio)
            let playable = try await asset.load(.isPlayable)
            if time.isFinite { seconds = time }
            if video.isEmpty { reason = "Kuvaraita puuttuu" }
            else if audio.isEmpty { reason = "Ääniraita puuttuu" }
            else if !playable || seconds <= 0 { reason = "Ottoa ei voi toistaa" }
            else if interrupted || url.lastPathComponent.hasSuffix("-kesken.mov") { reason = "Osittainen otto · tarkista loppu" }
        } catch { reason = "Tiedostoa ei voitu tarkistaa" }
        return Take(url: url, seconds: seconds, warning: reason)
    }
}

// Access only on the writer queue. Both tracks keep their original capture timestamps.
final class Movie {
    let id: UUID
    let url: URL
    private let writer: AVAssetWriter
    private var video: AVAssetWriterInput?
    private var audio: AVAssetWriterInput?
    private var pending: [(CMSampleBuffer, Bool)] = []
    private var last: [Bool: CMTime] = [:]
    private var partial = false
    private(set) var confirmed = false
    private let notify: (UUID, String) -> Void

    init(id: UUID, notify: @escaping (UUID, String) -> Void) throws {
        self.id = id
        self.notify = notify
        try FileManager.default.createDirectory(at: Take.folder, withIntermediateDirectories: true)
        url = Take.folder.appending(path: id.uuidString + "-kesken.mov")
        writer = try AVAssetWriter(outputURL: url, fileType: .mov)
        writer.movieFragmentInterval = CMTime(seconds: 2, preferredTimescale: 600)
    }

    private func input(for sample: CMSampleBuffer, sound: Bool) -> AVAssetWriterInput? {
        guard let format = sample.formatDescription else { return nil }
        let settings: [String: Any]
        if sound {
            guard let asbd = CMAudioFormatDescriptionGetStreamBasicDescription(format)?.pointee else { return nil }
            settings = [AVFormatIDKey: kAudioFormatMPEG4AAC, AVSampleRateKey: asbd.mSampleRate,
                        AVNumberOfChannelsKey: Int(asbd.mChannelsPerFrame), AVEncoderBitRateKey: 128000]
        } else {
            let size = CMVideoFormatDescriptionGetDimensions(format)
            settings = [AVVideoCodecKey: AVVideoCodecType.h264, AVVideoWidthKey: Int(size.width),
                        AVVideoHeightKey: Int(size.height)]
        }
        let type: AVMediaType = sound ? .audio : .video
        guard writer.canApply(outputSettings: settings, forMediaType: type) else { return nil }
        let input = AVAssetWriterInput(mediaType: type, outputSettings: settings, sourceFormatHint: format)
        input.expectsMediaDataInRealTime = true
        guard writer.canAdd(input) else { return nil }
        writer.add(input)
        return input
    }

    func append(_ sample: CMSampleBuffer, sound: Bool) {
        if writer.status == .unknown {
            if sound && audio == nil { audio = input(for: sample, sound: true) }
            if !sound && video == nil { video = input(for: sample, sound: false) }
            if pending.count < 24 { pending.append((sample, sound)) }
            else { mark("Kuva tai ääni viivästyy") }
            guard audio != nil, video != nil else { return }
            guard writer.startWriting(), let first = pending.map({ $0.0.presentationTimeStamp }).min() else {
                mark("Kirjoitus ei käynnistynyt")
                return
            }
            writer.startSession(atSourceTime: first)
            for (buffer, kind) in pending { write(buffer, sound: kind) }
            pending.removeAll()
        } else { write(sample, sound: sound) }
    }

    func mark(_ reason: String) {
        if !partial { notify(id, reason) }
        partial = true
    }

    private func write(_ sample: CMSampleBuffer, sound: Bool) {
        let pts = sample.presentationTimeStamp
        guard writer.status == .writing, pts.isNumeric,
              last[sound].map({ pts > $0 }) ?? true,
              let input = sound ? audio : video, input.isReadyForMoreMediaData,
              input.append(sample) else {
            mark(sound ? "Ääniraidassa on katkos" : "Kuvan kirjoitus keskeytyi")
            return
        }
        if let prior = last[sound], (pts - prior).seconds > 0.25 { mark(sound ? "Äänessä on katkos" : "Kuvassa on katkos") }
        last[sound] = pts
        if !confirmed && last.count == 2 {
            confirmed = true
            notify(id, "")
        }
    }

    func finish(interrupted: Bool, completion: @escaping (UUID, Take) -> Void) {
        let inspect = { [self] in
            let damaged = interrupted || partial || !confirmed || writer.status != .completed
            var file = url
            if !damaged {
                let finished = Take.folder.appending(path: id.uuidString + ".mov")
                do {
                    try FileManager.default.moveItem(at: url, to: finished)
                    file = finished
                } catch { /* The original stays in history with a warning. */ }
            }
            Task { completion(self.id, await Take.inspect(file, interrupted: damaged)) }
        }
        if writer.status == .writing {
            video?.markAsFinished()
            audio?.markAsFinished()
            writer.finishWriting(completionHandler: inspect)
        } else { inspect() }
    }
}
