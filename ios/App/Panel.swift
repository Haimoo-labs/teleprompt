import SwiftUI
import AVFoundation
import PromptCore

struct Viewfinder: UIViewRepresentable {
    let capture: Capture
    let front: Bool
    let locked: Bool

    final class Surface: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var preview: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
        var front = true, locked = false
        weak var capture: Capture?
        override func layoutSubviews() {
            super.layoutSubviews()
            guard let c = preview.connection, let orientation = window?.windowScene?.interfaceOrientation else { return }
            let angle: CGFloat
            switch orientation {
            case .landscapeLeft: angle = front ? 180 : 0
            case .landscapeRight: angle = front ? 0 : 180
            case .portraitUpsideDown: angle = 270
            default: angle = 90
            }
            if c.isVideoRotationAngleSupported(angle) { c.videoRotationAngle = angle }
            if c.isVideoMirroringSupported {
                c.automaticallyAdjustsVideoMirroring = false
                c.isVideoMirrored = front
            }
            if !locked { capture?.rotate(angle) }
        }
    }

    func makeUIView(context: Context) -> Surface {
        let v = Surface()
        v.preview.videoGravity = .resizeAspectFill
        v.capture = capture
        v.preview.session = capture.session
        return v
    }

    func updateUIView(_ v: Surface, context: Context) {
        v.front = front
        v.locked = locked
        v.setNeedsLayout()
    }
}

struct Panel: UIViewRepresentable {
    let reader: Aligner
    let settings: PanelSettings
    var revision = 0
    var paused = false
    var event: (String, Double, Double) -> Void = { _,_,_ in }
    @Environment(\.accessibilityReduceMotion) var reduce

    static func pitch(_ settings: PanelSettings) -> CGFloat { ceil(settings.size * 1.46) }
    static func rows(_ text: String, _ settings: PanelSettings, _ width: CGFloat) -> [Row] {
        let font = UIFont.systemFont(ofSize: settings.size, weight: .semibold)
        return Words.rows(text) {
            ($0 as NSString).size(withAttributes: [.font: font]).width <= width * settings.width - 32
        }
    }
    func makeUIView(context: Context) -> Paper { Paper() }
    func updateUIView(_ view: Paper, context: Context) { view.apply(self) }
    static func dismantleUIView(_ view: Paper, coordinator: ()) { view.stop() }

    final class Paper: UIView {
        private var value: Panel?
        private var link: CADisplayLink?
        private var motion = Motion(pitch: 1)
        private var first = 0
        private var hit: Double?
        private var moved = false

        func apply(_ next: Panel) {
            let previous = value
            value = next
            isOpaque = false
            isUserInteractionEnabled = false
            isAccessibilityElement = true
            accessibilityLabel = next.reader.rows.dropFirst(next.reader.line).prefix(next.settings.rows).map(\.text).joined(separator: " ")
            let pitch = Panel.pitch(next.settings)
            let now = Int(clockSeconds() * 1000)
            if previous?.revision != next.revision || pitch != motion.pitch {
                stop()
                first = next.reader.line
                motion = Motion(pitch: pitch, offset: Double(first) * pitch)
                hit = nil
            }
            if previous?.paused != next.paused { motion.pause(next.paused, at: now) }
            let target = next.reader.target(visible: next.settings.rows, first: first) * pitch
            if !next.paused && target > motion.target {
                hit = clockSeconds()
                moved = false
                motion.aim(target, at: now)
                if link == nil {
                    let display = CADisplayLink(target: self, selector: #selector(frame(_:)))
                    display.add(to: .main, forMode: .common)
                    link = display
                }
            }
            if next.paused { stop() }
            setNeedsDisplay()
        }

        func stop() { link?.invalidate(); link = nil }

        @objc private func frame(_ display: CADisplayLink) {
            let before = motion.offset
            motion.frame(Int(display.timestamp * 1000))
            if let hit, !moved && motion.offset > before {
                value?.event("liike", clockSeconds() - hit, motion.speed)
                moved = true
            }
            if !motion.moving {
                stop()
                if let hit { value?.event("pysähdys", clockSeconds() - hit, motion.offset) }
                hit = nil
            }
            setNeedsDisplay()
        }

        override func draw(_ rect: CGRect) {
            guard let value else { return }
            let config = value.settings, rows = value.reader.rows
            let pitch = motion.pitch
            let left = (bounds.width - bounds.width * config.width) * config.center
            let marker = pitch * 0.58
            UIColor(red: 0.52, green: 0.98, blue: 0.82, alpha: 1).setFill()
            UIBezierPath(roundedRect: CGRect(x: left + 6, y: marker - pitch * 0.3, width: 3, height: pitch * 0.6), cornerRadius: 2).fill()
            let font = UIFont.systemFont(ofSize: config.size, weight: .semibold)
            let start = max(0, Int(motion.offset / pitch))
            for i in start..<max(start, min(rows.count, start + config.rows + 1)) {
                let d = Double(i) - motion.offset / pitch
                let alpha = d < 0 ? max(0, min(1, (d + 0.65) / 0.3)) :
                    (i == value.reader.line ? 1 : max(0.52, min(1, 1 - (d - 0.45) * 0.19)))
                let y = marker + pitch * d - font.lineHeight / 2
                (rows[i].text as NSString).draw(at: CGPoint(x: left + 18, y: y),
                    withAttributes: [.font: font, .foregroundColor: UIColor.white.withAlphaComponent(alpha)])
            }
        }
    }
}

struct VoiceWave: View {
    @ObservedObject var meter: Meter
    @Environment(\.accessibilityReduceMotion) var reduce
    var body: some View {
        TimelineView(.animation(minimumInterval: 1/30, paused: reduce || meter.value < 0.04)) { time in
            Canvas { context, size in
                let phase = reduce ? 0 : time.date.timeIntervalSinceReferenceDate * 5
                for layer in 0..<3 {
                    var path = Path()
                    for i in 0...80 {
                        let x = Double(i) / 80
                        let wave = sin(x * 16 + phase + Double(layer)) * pow(sin(x * .pi), 3)
                        let y = size.height * (0.5 + 0.42 * meter.value * wave)
                        let point = CGPoint(x: x * size.width, y: y)
                        if i == 0 { path.move(to: point) } else { path.addLine(to: point) }
                    }
                    context.opacity = 0.9 - Double(layer) * 0.24
                    context.stroke(path, with: .linearGradient(Gradient(colors: [.clear, .mint, .cyan, .purple, .pink, .clear]),
                        startPoint: .zero, endPoint: CGPoint(x: size.width, y: 0)), lineWidth: 1.3)
                }
            }
        }.frame(height: 20).accessibilityHidden(true)
    }
}
