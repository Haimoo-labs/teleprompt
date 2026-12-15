import SwiftUI
import AVKit
import PromptCore

struct CameraScreen: View {
    @StateObject var studio: Studio
    @Binding var settings: PanelSettings
    var demonstration = false
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var phase
    @Environment(\.openURL) private var openURL
    @State private var page: Sheet?
    @State private var width: CGFloat = 320
    @State private var previousIdle = false
    private enum Sheet: String, Identifiable {
        case settings, metrics, film, history
        var id: String { rawValue }
    }
    private var video: Video { studio.session.video }
    private var idle: Bool { studio.session.idle }
    private var paused: Bool { studio.session.reading == .paused }
    private var counting: Bool { if case .countdown = video { return true }; return false }
    static func panelWidth(_ size: CGSize) -> CGFloat {
        size.width - (size.width > size.height && size.width >= 520 ? 282 : 20)
    }

    var body: some View {
        GeometryReader { geo in
            let side = geo.size.width > geo.size.height && geo.size.width >= 520
            let span = Self.panelWidth(geo.size)
            ZStack {
                if studio.camera && !demonstration {
                    Viewfinder(capture: studio.capture, front: studio.front, locked: !idle)
                        .ignoresSafeArea().allowsHitTesting(false)
                }
                if side {
                    HStack(alignment: .top, spacing: 10) {
                        top(span).frame(width: span)
                        ScrollView { controls }.frame(width: 252)
                    }.padding(.horizontal, 10).frame(maxHeight: .infinity, alignment: .top)
                } else {
                    VStack(spacing: 0) {
                        if idle && (studio.take != nil || !studio.warning.isEmpty || !studio.trackingWarning.isEmpty) {
                            ScrollView { top(span).frame(maxWidth: .infinity) }
                        } else {
                            top(span)
                            Spacer(minLength: 4)
                        }
                        controls
                    }.padding(.horizontal, 10)
                }
            }
            .onChange(of: geo.size, initial: true) { _, _ in width = span; layout(span) }
            .onChange(of: settings) { _, _ in layout(span) }
        }
        .background(Color.black.ignoresSafeArea())
        .interactiveDismissDisabled()
        .task {
            guard !demonstration else { return }
            previousIdle = UIApplication.shared.isIdleTimerDisabled
            UIApplication.shared.isIdleTimerDisabled = true
            await studio.open()
        }
        .onDisappear {
            if !demonstration { UIApplication.shared.isIdleTimerDisabled = previousIdle }
        }
        .onChange(of: phase) { _, state in
            guard !demonstration else { return }
            if state == .background { studio.interrupt("Kuvaus keskeytyi") }
            if state == .active && (!studio.quality.isEmpty || studio.accessDenied) { studio.resume() }
        }
        .onReceive(NotificationCenter.default.publisher(for: AVAudioSession.interruptionNotification)) { note in
            if (note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt) == AVAudioSession.InterruptionType.began.rawValue {
                studio.interrupt("Ääni keskeytyi")
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: AVAudioSession.routeChangeNotification)) { note in
            if (note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt) == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue {
                studio.interrupt("Äänilaite irrotettiin")
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: AVCaptureSession.runtimeErrorNotification, object: studio.capture.session)) { _ in
            studio.interrupt("Kamera keskeytyi")
        }
        .onReceive(NotificationCenter.default.publisher(for: AVCaptureSession.wasInterruptedNotification, object: studio.capture.session)) { _ in
            studio.interrupt("Kamera ei ole käytettävissä")
        }
        .sheet(item: $page) { item in
            switch item {
            case .settings: PanelControls(draft: studio.draft, width: width, word: studio.reader.position, settings: $settings)
            case .film: if let take = studio.take { Playback(url: take.url) }
            case .metrics: LogView(info: "\(studio.engine.rawValue) · \(studio.draft.language) · \(studio.quality)")
            case .history: History()
            }
        }
    }

    private func layout(_ span: CGFloat) { studio.layout(Panel.rows(studio.draft.text, settings, span)) }

    private func top(_ span: CGFloat) -> some View {
        VStack(spacing: 5) {
            VStack(spacing: 0) {
                Panel(reader: studio.reader, settings: settings, revision: studio.revision, paused: paused,
                      event: { studio.log($0,$1,$2) })
                    .frame(width: span, height: Panel.pitch(settings) * Double(settings.rows))
                    .clipped().allowsHitTesting(false)
                if settings.wave { VoiceWave(meter: studio.meter) }
                ProgressView(value: studio.reader.progress).tint(.mint).accessibilityLabel("Lukukohta")
                HStack {
                    Label(textState, systemImage: paused ? "pause.fill" : "waveform").foregroundStyle(.mint)
                    Spacer(minLength: 6)
                    if studio.camera {
                        Text(videoState).foregroundStyle(video == .recording ? Color.red : Color.white)
                        if video == .recording {
                            Text(studio.started, style: .timer).monospacedDigit().frame(width: 57, alignment: .trailing)
                        }
                    }
                }.lineLimit(1).minimumScaleFactor(0.7).font(.footnote.weight(.semibold))
                    .padding(.horizontal, 12).frame(minHeight: 34)
            }.padding(.top, 5).background(.black.opacity(settings.opacity), in: RoundedRectangle(cornerRadius: 18))
                .overlay(RoundedRectangle(cornerRadius: 18).stroke(.white.opacity(0.17)))
            if !studio.warning.isEmpty || !studio.trackingWarning.isEmpty {
                VStack(spacing: 4) {
                    Text([studio.warning, studio.trackingWarning].filter { !$0.isEmpty }.joined(separator: "\n"))
                        .font(.footnote.weight(.medium)).foregroundStyle(.orange).multilineTextAlignment(.center)
                    if idle {
                        HStack {
                            Button("Yritä uudelleen") { Task { await studio.open() } }.frame(minHeight: 44)
                            Button("Asetukset") { openURL(URL(string: UIApplication.openSettingsURLString)!) }.frame(minHeight: 44)
                        }.font(.subheadline)
                    }
                }.padding(6).frame(maxWidth: .infinity).background(.black.opacity(0.9), in: RoundedRectangle(cornerRadius: 12))
            }
        }.padding(.top, settings.inset + 4)
    }

    private var textState: String {
        if counting { return "Valmis" }
        switch studio.session.reading {
        case .preparing: return "Valmistellaan"
        case .paused: return "Teksti tauolla"
        case .manual: return "Käsiohjaus"
        case .complete: return "Teksti luettu"
        case .listening: return "Kuuntelee"
        case .searching: return "Etsii kohtaa"
        }
    }

    private var videoState: String {
        switch video {
        case .preview: return "Harjoittelu"
        case .countdown(let seconds): return "Alkaa · \(seconds) s"
        case .starting: return "Käynnistyy"
        case .recording: return "● Tallentaa"
        case .finishing: return "Viimeistellään"
        case .result: return "Otto päättyi"
        }
    }

    private var controls: some View {
        VStack(spacing: 8) {
            if let result = studio.take, idle { resultCard(result) }
            HStack(spacing: 8) {
                if studio.canStep && !counting {
                    action("Edellinen") { studio.move(studio.reader.line - 1) }.disabled(studio.reader.line == 0)
                    action("Seuraava") { studio.move(studio.reader.line + 1) }
                        .disabled(studio.reader.line >= studio.reader.rows.count - 1)
                } else if idle {
                    action("Palaa alkuun") { studio.move(0) }.disabled(studio.reader.position == 0)
                    if studio.camera {
                        action("Jatka tästä") { studio.begin(new: false, delay: settings.delay) }
                            .disabled(!studio.ready || studio.reader.position == 0 || studio.reader.complete)
                    }
                }
            }.frame(height: 46)
            HStack(spacing: 8) {
                if studio.manual && !paused && idle && studio.camera && studio.ready && studio.reader.position > 0 {
                    Menu("Aloitus") {
                        Button("Jatka tästä") { studio.begin(new: false, delay: settings.delay) }
                        Button("Palaa alkuun") { studio.move(0) }
                    }.frame(maxWidth: .infinity, minHeight: 46)
                } else if studio.manual && !paused && idle {
                    action("Palaa alkuun") { studio.move(0) }
                } else {
                    action(paused ? "Jatka tekstiä" : "Tekstitauko") { studio.pause() }
                        .disabled(counting || video == .finishing || video == .starting)
                }
                if studio.camera { shutter }
                if idle {
                    action("Aa") { page = .settings }.accessibilityLabel("Lukupaneeli")
                } else {
                    Menu {
                        Button("Aa · Lukupaneeli") { page = .settings }
                        Button("Mittarit") { page = .metrics }
                        Button("Sulje") { exit() }
                    } label: {
                        Image(systemName: "ellipsis").frame(maxWidth: .infinity, minHeight: 46)
                            .background(.white.opacity(0.13), in: RoundedRectangle(cornerRadius: 14))
                    }.accessibilityLabel("Lisävalikko")
                }
            }
            HStack(spacing: 4) {
                if studio.camera {
                    Button { studio.front.toggle(); Task { await studio.open() } } label: {
                        Image(systemName: "camera.rotate").frame(maxWidth: .infinity, minHeight: 44)
                    }.accessibilityLabel("Vaihda kamera").disabled(!studio.ready)
                }
                Button("Mittarit") { page = .metrics }.frame(maxWidth: .infinity, minHeight: 44)
                Button("Sulje") { exit() }.frame(maxWidth: .infinity, minHeight: 44)
            }.font(.subheadline).opacity(idle ? 1 : 0).allowsHitTesting(idle).accessibilityHidden(!idle)
        }.padding(.bottom, 4)
            .background(LinearGradient(colors: [.clear, .black.opacity(0.84), .black], startPoint: .top, endPoint: .bottom))
    }

    private func exit() { studio.close { dismiss() } }

    private func action(_ label: String, run: @escaping () -> Void) -> some View {
        Button(action: run) {
            Text(label).font(.subheadline.weight(.semibold)).lineLimit(2).minimumScaleFactor(0.72)
                .frame(maxWidth: .infinity, minHeight: 46)
                .background(Color(white: 0.13), in: RoundedRectangle(cornerRadius: 14))
        }.tint(.white)
    }

    private var shutter: some View {
        let label = counting ? "Peruuta" : idle ? "Uusi otto" : video == .finishing ? "Odota" : "Lopeta"
        return Button {
            if counting { studio.cancel() }
            else if idle { studio.begin(new: true, delay: settings.delay) }
            else { studio.stop() }
        } label: {
            VStack(spacing: 5) {
                ZStack {
                    Circle().strokeBorder(.white, lineWidth: 3).frame(width: 72, height: 72)
                    if idle { Circle().fill(Color(red: 1, green: 0.24, blue: 0.32)).frame(width: 60, height: 60) }
                    else if case let .countdown(n) = video { Text("\(n)").font(.title.bold()) }
                    else { RoundedRectangle(cornerRadius: 6).fill(.red).frame(width: 29, height: 29) }
                }
                Text(label).font(.caption.weight(.medium)).lineLimit(1).minimumScaleFactor(0.6)
            }.frame(width: 82)
        }.accessibilityLabel(label).disabled(!studio.ready || video == .finishing).tint(.white)
    }

    private func resultCard(_ result: Take) -> some View {
        VStack(spacing: 5) {
            Text((result.warning ?? "Tallennettu") + " · " + duration(Int(result.seconds)))
                .foregroundStyle(result.warning == nil ? Color.mint : Color.orange)
            if !studio.exported.isEmpty { Text(studio.exported) }
            HStack {
                action("Katso video") { page = .film }
                action("Tallenna Kuviin") { Task { await studio.export(result) } }
            }.disabled(result.seconds <= 0)
            HStack {
                Button("Aiemmat otot") { page = .history }.frame(minHeight: 44)
                Spacer()
                Button("Käsikirjoitus") { exit() }.frame(minHeight: 44)
            }
        }.font(.footnote.weight(.medium)).padding(10).background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 18))
    }
}

struct Playback: View {
    @State private var player: AVPlayer
    @Environment(\.dismiss) var dismiss
    init(url: URL) { _player = State(initialValue: AVPlayer(url: url)) }
    var body: some View {
        NavigationStack {
            VideoPlayer(player: player).onDisappear { player.pause() }
                .toolbar { Button("Valmis") { dismiss() } }
        }
    }
}

struct History: View {
    @State private var takes: [Take] = []
    @State private var selected: Take?
    @Environment(\.dismiss) var dismiss
    var body: some View {
        NavigationStack {
            List(takes) { take in
                VStack(alignment: .leading) {
                    Button {
                        selected = take
                    } label: {
                        Label((take.warning ?? "Katso video") + " · " + duration(Int(take.seconds)), systemImage: "play.circle")
                    }
                    Text(take.url.lastPathComponent.prefix(8)).font(.caption.monospaced())
                    ShareLink(item: take.url) { Label("Vie alkuperäinen", systemImage: "square.and.arrow.up") }
                        .buttonStyle(.borderless)
                }
            }.navigationTitle("Aiemmat otot")
                .overlay { if takes.isEmpty { Text("Ei ottoja").foregroundStyle(.secondary) } }
                .toolbar { Button("Valmis") { dismiss() } }
        }.task {
            let urls = (try? FileManager.default.contentsOfDirectory(at: Take.folder, includingPropertiesForKeys: [.creationDateKey])) ?? []
            for url in urls where url.pathExtension == "mov" { takes.append(await Take.inspect(url, interrupted: false)) }
        }.sheet(item: $selected) { Playback(url: $0.url) }
    }
}

struct LogView: View {
    var info = ""
    @State private var text = ""
    @State private var confirm = false
    @Environment(\.dismiss) var dismiss
    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                Text(info).font(.headline)
                Text("Paikallinen mittaus sisältää ajoituksia ja sanakohtia. Puhetta ja käsikirjoitusta ei tallenneta lokiin.")
                    .font(.subheadline).foregroundStyle(.secondary)
                ScrollView([.horizontal, .vertical]) {
                    Text(text).font(.caption.monospaced()).textSelection(.enabled)
                }
                HStack {
                    ShareLink(item: text) { Label("Vie loki", systemImage: "square.and.arrow.up") }
                    Spacer()
                    Button("Poista", role: .destructive) { confirm = true }
                }.frame(minHeight: 44)
            }.padding().navigationTitle("Mittarit")
                .toolbar { Button("Valmis") { dismiss() } }
                .confirmationDialog("Poistetaanko mittausloki?", isPresented: $confirm) {
                    Button("Poista", role: .destructive) { Metrics.shared.delete(); text = Metrics.shared.preview() }
                }
        }.onAppear { text = Metrics.shared.preview() }
    }
}
