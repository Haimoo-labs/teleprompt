import AVFoundation
import UIKit

final class Capture: NSObject, AVCaptureAudioDataOutputSampleBufferDelegate, AVCaptureVideoDataOutputSampleBufferDelegate {
    let session = AVCaptureSession()
    let speech = LocalSpeech()
    private let setup = DispatchQueue(label: "fi.haimoo.kamera", qos: .userInitiated)
    private let samples = DispatchQueue(label: "fi.haimoo.naytteet", qos: .userInteractive)
    private let writing = DispatchQueue(label: "fi.haimoo.tiedosto", qos: .userInitiated)
    private let videoSlots = DispatchSemaphore(value: 6)
    private let audioSlots = DispatchSemaphore(value: 40)
    private var movie: Movie?
    private var cameraOutput: AVCaptureVideoDataOutput?
    private var recording: UUID?
    private var angle = 90.0
    var started: (UUID, String) -> Void = { _,_ in }
    var finished: (UUID, Take) -> Void = { _,_ in }
    var problem: (String) -> Void = { _ in }
    var configured: (String) -> Void = { _ in }

    func prepare(camera: Bool, front: Bool) {
        setup.async { [self] in
            if session.isRunning { session.stopRunning() }
            do {
                let sound = AVAudioSession.sharedInstance()
                try sound.setCategory(.playAndRecord, mode: .videoRecording, options: [.defaultToSpeaker])
                try sound.setActive(true)
                session.automaticallyConfiguresApplicationAudioSession = false
                let quality = try configure(camera: camera, front: front)
                session.startRunning()
                if session.isRunning { configured(quality) }
                else { problem("Kaappaus ei käynnistynyt") }
            } catch { problem("Kamera tai mikrofoni ei ole käytettävissä") }
        }
    }

    private func configure(camera: Bool, front: Bool) throws -> String {
        session.beginConfiguration()
        defer { session.commitConfiguration() }
        session.inputs.forEach(session.removeInput)
        session.outputs.forEach(session.removeOutput)
        cameraOutput = nil
        func add(_ device: AVCaptureDevice?, _ output: AVCaptureOutput) throws -> AVCaptureDevice {
            guard let device else { throw CocoaError(.featureUnsupported) }
            let input = try AVCaptureDeviceInput(device: device)
            guard session.canAddInput(input) else { throw CocoaError(.featureUnsupported) }
            session.addInput(input)
            guard session.canAddOutput(output) else { throw CocoaError(.featureUnsupported) }
            session.addOutput(output)
            return device
        }
        let audio = AVCaptureAudioDataOutput()
        _ = try add(AVCaptureDevice.default(for: .audio), audio)
        audio.setSampleBufferDelegate(self, queue: samples)
        guard camera else { return "Harjoittelu" }
        let out = AVCaptureVideoDataOutput()
        out.alwaysDiscardsLateVideoFrames = true
        let device = try add(AVCaptureDevice.default(.builtInWideAngleCamera, for: .video,
                                                     position: front ? .front : .back), out)
        let full = session.canSetSessionPreset(.hd1920x1080)
        session.sessionPreset = full ? .hd1920x1080 : .high
        out.setSampleBufferDelegate(self, queue: samples)
        cameraOutput = out
        rotateOutput()
        let fps = device.activeFormat.videoSupportedFrameRateRanges.contains { $0.minFrameRate <= 30 && $0.maxFrameRate >= 30 }
        if fps {
            try device.lockForConfiguration()
            defer { device.unlockForConfiguration() }
            device.activeVideoMinFrameDuration = CMTime(value: 1, timescale: 30)
            device.activeVideoMaxFrameDuration = device.activeVideoMinFrameDuration
        }
        return (full ? "1080p" : "Auto") + (fps ? " · 30 fps" : " · Auto")
    }

    func rotate(_ degrees: Double) {
        setup.async { self.angle = degrees; self.rotateOutput() }
    }

    private func rotateOutput() {
        guard let c = cameraOutput?.connection(with: .video) else { return }
        if c.isVideoRotationAngleSupported(angle) { c.videoRotationAngle = angle }
        if c.isVideoMirroringSupported {
            c.automaticallyAdjustsVideoMirroring = false
            c.isVideoMirrored = false
        }
    }

    func shutdown() {
        speech.stop()
        setup.async {
            self.session.stopRunning()
            try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        }
    }

    func begin(_ id: UUID) {
        samples.async { [self] in
            guard recording == nil else { return }
            recording = id
            writing.async { [self] in
                do { movie = try Movie(id: id, notify: started) }
                catch {
                    samples.async { self.recording = nil }
                    finished(id, Take(url: Take.folder.appending(path: id.uuidString + ".mov"),
                                      seconds: 0, warning: "Kirjoitus ei onnistunut · tarkista tallennustila"))
                }
            }
        }
    }

    func end(_ id: UUID, interrupted: Bool) {
        samples.async { [self] in
            guard recording == id else { return }
            recording = nil
            writing.async { [self] in
                guard let current = movie, current.id == id else { return }
                movie = nil
                current.finish(interrupted: interrupted, completion: finished)
            }
        }
    }

    func captureOutput(_ output: AVCaptureOutput, didOutput sample: CMSampleBuffer, from connection: AVCaptureConnection) {
        let sound = output is AVCaptureAudioDataOutput
        if let id = recording {
            let slots = sound ? audioSlots : videoSlots
            if slots.wait(timeout: .now()) == .success {
                writing.async { [self] in
                    defer { slots.signal() }
                    if movie?.id == id { movie?.append(sample, sound: sound) }
                }
            } else {
                writing.async { [self] in
                    if movie?.id == id { movie?.mark(sound ? "Äänipuskuri täynnä" : "Kuvia jäi pois") }
                }
            }
        }
        if sound { speech.offer(sample) }
    }
}
