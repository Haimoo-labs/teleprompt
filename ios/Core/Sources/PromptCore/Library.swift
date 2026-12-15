import Foundation

public struct Draft: Codable, Equatable, Identifiable {
    public var id = UUID()
    public var title: String, text: String, language: String
    public var paragraph = 0
    public init(title: String = "Uusi käsikirjoitus", text: String = "", language: String = "fi-FI") {
        self.title = title
        self.text = text
        self.language = language
    }
    public var count: Int { Words.tokens(text).count }
    public func duration(at rate: Int) -> Int { Int((60 * Double(count) / Double(max(1, rate))).rounded()) }
    public var paragraphs: [String] { text.components(separatedBy: .newlines) }
    public var start: Int { Words.tokens(paragraphs.prefix(paragraph).joined(separator: " ")).count }
}

public struct Library: Codable, Equatable {
    public var drafts: [Draft]
    public var index = 0
    public var backup: Draft?
    public var current: Draft {
        get { drafts[index] }
        set { drafts[index] = newValue }
    }
    public init() {
        drafts = [Draft(title: "Ensimmäinen otto", text: "Tervetuloa mukaan.\nTänään paahdamme kahvia.\nKuuntele ensimmäistä raksahdusta.\nTuoksu täyttää koko huoneen.\nNyt on aika maistaa.")]
    }
    public mutating func add(_ draft: Draft) {
        var copy = draft
        copy.id = UUID()
        drafts.append(copy)
        index = drafts.count - 1
    }
    public mutating func remove() {
        backup = drafts.remove(at: index)
        if drafts.isEmpty { drafts.append(Draft()) }
        index = min(index, drafts.count - 1)
    }
    public mutating func replace(_ text: String, pasted: Bool = false) {
        let old = current.text
        if old != text && !old.isEmpty && (pasted || text.isEmpty || (!text.contains(old) && abs(text.count - old.count) != 1)) {
            backup = current
        }
        current.text = text
        current.paragraph = 0
    }
    public mutating func undo() {
        guard let backup else { return }
        add(backup)
        self.backup = nil
    }
}

public struct PanelSettings: Codable, Equatable {
    public var size = 21.0, width = 1.0, center = 0.5, inset = 0.0, opacity = 0.86
    public var rows = 4, delay = 0
    public var wave = true
    public init() {}
}
