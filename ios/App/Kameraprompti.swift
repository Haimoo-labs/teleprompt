import SwiftUI
import PromptCore

@main
struct Kameraprompti: App {
    var body: some Scene {
        WindowGroup { Editor().preferredColorScheme(.dark).tint(.mint) }
    }
}

struct Workspace: Codable, Equatable {
    var library = Library()
    var panel = PanelSettings()
    var editorSize = 18.0
    var rate = 135
    static let path = URL.applicationSupportDirectory.appending(path: "luonnokset.json")
    func save() throws {
        try FileManager.default.createDirectory(at: Self.path.deletingLastPathComponent(), withIntermediateDirectories: true)
        try JSONEncoder().encode(self).write(to: Self.path, options: [.atomic, .completeFileProtectionUnlessOpen])
    }
}

struct Editor: View {
    @State private var work = Workspace()
    @State private var saveWarning = ""
    @State private var loaded = false
    @State private var active: Page?
    @State private var destination: Destination?
    private struct Destination: Identifiable {
        let id = UUID()
        let camera: Bool
    }
    @State private var width: CGFloat = 340
    @FocusState private var editing: Bool
    private enum Page: String, Identifiable {
        case drafts, type, start, metrics, options, takes
        var id: String { rawValue }
    }
    private var draft: Draft { work.library.current }

    var body: some View {
        NavigationStack {
            GeometryReader { geo in
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        heading
                        if !saveWarning.isEmpty { Text(saveWarning).foregroundStyle(.orange) }
                        manuscript.frame(minHeight: max(215, geo.size.height - 395))
                        HStack {
                            Button { active = .start } label: {
                                Label(draft.paragraph == 0 ? "Aloituskohta" : "Kappale \(draft.paragraph + 1)",
                                      systemImage: "bookmark")
                            }
                            Spacer()
                            Button { active = .type } label: {
                                Label("Lukupaneeli", systemImage: "textformat.size")
                            }
                        }.font(.subheadline.weight(.medium)).frame(minHeight: 44)
                        if draft.paragraph > 0 {
                            Text(draft.paragraphs[draft.paragraph]).lineLimit(2).font(.footnote).foregroundStyle(.mint)
                        }
                        Picker("Puheen kieli", selection: $work.library.current.language) {
                            Text("Suomi").tag("fi-FI")
                            Text("English (US)").tag("en-US")
                        }.pickerStyle(.segmented).frame(minHeight: 44)
                        VStack(spacing: 8) {
                            Button { present(true) } label: {
                                Label("Avaa kamera", systemImage: "video.fill").frame(maxWidth: .infinity, minHeight: 42)
                            }.buttonStyle(.borderedProminent).foregroundStyle(.black)
                            Button { present(false) } label: {
                                Label("Harjoittele ilman kameraa", systemImage: "waveform")
                                    .frame(maxWidth: .infinity, minHeight: 38)
                            }.buttonStyle(.bordered)
                        }.font(.headline).disabled(draft.count == 0)
                    }.padding(18)
                }.scrollDismissesKeyboard(.interactively)
                .onChange(of: geo.size, initial: true) { _, size in width = CameraScreen.panelWidth(size) }
            }
            .background(Color(red: 0.045, green: 0.055, blue: 0.08))
            .navigationTitle("Kameraprompti").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button { active = .drafts } label: { Label("Luonnokset", systemImage: "doc.on.doc") }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Button("Editorin asetukset") { active = .options }
                        Button("Aiemmat otot") { active = .takes }
                        Button("Mittarit") { active = .metrics }
                    } label: { Label("Valikko", systemImage: "ellipsis.circle") }
                }
                ToolbarItemGroup(placement: .keyboard) { Spacer(); Button("Valmis") { editing = false } }
            }
        }
        .onAppear {
            guard !loaded else { return }
            if FileManager.default.fileExists(atPath: Workspace.path.path) {
                do { work = try JSONDecoder().decode(Workspace.self, from: Data(contentsOf: Workspace.path)) }
                catch { saveWarning = "Luonnoksia ei voitu avata. Alkuperäinen tiedosto säilytetään."; return }
            }
            loaded = true
        }
        .onChange(of: work) { _, value in
            guard loaded else { return }
            do { try value.save(); saveWarning = "" } catch { saveWarning = "Tallennus epäonnistui. Vapauta tilaa." }
        }
        .sheet(item: $active) { page in
            switch page {
            case .type: PanelControls(draft: draft, width: width, word: draft.start, settings: $work.panel)
            case .metrics: LogView()
            case .takes: History()
            default: menu(page)
            }
        }
        .fullScreenCover(item: $destination) { target in
            CameraScreen(studio: Studio(draft: draft, camera: target.camera), settings: $work.panel)
        }
    }

    private func present(_ value: Bool) { editing = false; destination = Destination(camera: value) }

    private var heading: some View {
        VStack(alignment: .leading, spacing: 6) {
            TextField("Otsikko", text: $work.library.current.title).font(.title2.bold()).focused($editing)
            Text("\(draft.count) sanaa  ·  arvio \(duration(draft.duration(at: work.rate)))  ·  \(work.rate) sanaa/min")
                .font(.footnote).monospacedDigit().foregroundStyle(.secondary)
        }
    }

    private var manuscript: some View {
        VStack(alignment: .leading, spacing: 4) {
            TextEditor(text: Binding(get: { draft.text }, set: { work.library.replace($0) }))
                .focused($editing).font(.system(size: work.editorSize)).lineSpacing(6)
                .scrollContentBackground(.hidden).accessibilityLabel("Käsikirjoitus")
                .frame(minHeight: 165)
            HStack {
                PasteButton(payloadType: String.self) { items in
                    if let first = items.first { work.library.replace(first, pasted: true) }
                }.buttonStyle(.bordered).tint(.mint).environment(\.locale, Locale(identifier: "fi-FI"))
                    .accessibilityLabel("Liitä käsikirjoitus")
                Spacer()
                if work.library.backup != nil { Button("Kumoa") { work.library.undo() }.frame(minHeight: 44) }
            }
        }.padding(14).background(.white.opacity(0.06), in: RoundedRectangle(cornerRadius: 20))
            .overlay(RoundedRectangle(cornerRadius: 20).stroke(.white.opacity(0.12)))
    }

    private func menu(_ page: Page) -> some View {
        NavigationStack {
            List {
                switch page {
                case .options:
                    Stepper("Editorin koko · \(Int(work.editorSize))", value: $work.editorSize, in: 14...34)
                    Stepper("\(work.rate) sanaa/min", value: $work.rate, in: 60...240, step: 5)
                    Text("Lukutahti vaikuttaa vain kestoarvioon. Vieritys seuraa puhettasi.").foregroundStyle(.secondary)
                case .start:
                    Button("Palaa alkuun") { work.library.current.paragraph = 0; active = nil }
                    ForEach(Array(draft.paragraphs.enumerated()), id: \.offset) { i, text in
                        if !Words.tokens(text).isEmpty {
                            Button(text) { work.library.current.paragraph = i; active = nil }.lineLimit(3)
                        }
                    }
                default:
                    Button("Uusi luonnos") { work.library.add(Draft()); active = nil }
                    Button("Kopioi nykyinen") {
                        work.library.add(draft)
                        work.library.current.title += " · kopio"
                        active = nil
                    }
                    ForEach(Array(work.library.drafts.enumerated()), id: \.element.id) { index, item in
                        Button {
                            work.library.index = index
                            active = nil
                        } label: {
                            HStack {
                                Text(item.title.isEmpty ? "Nimetön" : item.title)
                                Spacer()
                                Text(item.language).font(.caption)
                                if item.id == draft.id { Image(systemName: "checkmark") }
                            }
                        }
                    }
                    Button("Poista nykyinen", role: .destructive) { work.library.remove(); active = nil }
                    if work.library.backup != nil { Button("Kumoa") { work.library.undo(); active = nil } }
                }
            }.navigationTitle(page == .options ? "Asetukset" : page == .start ? "Aloituskohta" : "Luonnokset")
                .toolbar { Button("Valmis") { active = nil } }
        }
    }
}

struct PanelControls: View {
    let draft: Draft
    let width: CGFloat
    let word: Int
    @Binding var settings: PanelSettings
    @Environment(\.dismiss) var dismiss
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 18) {
                    sample
                    VStack(spacing: 18) {
                        Stepper("Tekstin koko · \(Int(settings.size))", value: $settings.size, in: 16...32)
                        adjust("Palstan leveys", $settings.width, 0.55...1)
                        adjust("Sijainti vasemmalta", $settings.center, 0...1)
                        adjust("Etäisyys yläreunasta", $settings.inset, 0...32)
                        adjust("Taustan peittävyys", $settings.opacity, 0.45...1)
                        Picker("Rivejä", selection: $settings.rows) {
                            Text("3 riviä").tag(3); Text("4 riviä").tag(4)
                        }.pickerStyle(.segmented)
                        Toggle("Ääniaalto", isOn: $settings.wave)
                        Text("Lähtölaskenta").frame(maxWidth: .infinity, alignment: .leading)
                        Picker("Lähtölaskenta", selection: $settings.delay) {
                            Text("Heti").tag(0); Text("3 s").tag(3); Text("5 s").tag(5)
                        }.pickerStyle(.segmented)
                        Button("Palauta oletukset") { settings = PanelSettings() }.frame(minHeight: 44)
                    }.padding(.horizontal, 22)
                }
            }.navigationTitle("Lukupaneeli").navigationBarTitleDisplayMode(.inline)
                .toolbar { Button("Valmis") { dismiss() } }
        }.presentationBackground(Color(white: 0.12))
    }

    private var sample: some View {
        var reader = Aligner(draft.text, start: word)
        reader.layout(Panel.rows(draft.text, settings, width))
        return Panel(reader: reader, settings: settings)
            .id(settings.width).frame(width: width, height: Panel.pitch(settings) * Double(settings.rows))
            .background(.black.opacity(settings.opacity), in: RoundedRectangle(cornerRadius: 14))
            .padding(.top, settings.inset)
    }
    private func adjust(_ label: String, _ value: Binding<Double>, _ range: ClosedRange<Double>) -> some View {
        VStack(alignment: .leading) {
            Text(label).font(.subheadline)
            Slider(value: value, in: range).accessibilityLabel(label)
        }
    }
}

func duration(_ seconds: Int) -> String { String(format: "%02d:%02d", seconds/60, seconds%60) }
