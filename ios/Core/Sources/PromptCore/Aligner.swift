import Foundation

// Keep the next unread word in the original script. Layout changes never retokenize a fragment.
public struct Aligner {
    private let words: [String]
    private let anchors: [String: [Int]]
    public private(set) var rows: [Row] = []
    public private(set) var position = 0, line = 0
    public private(set) var decision = "alku"
    public var complete: Bool { !words.isEmpty && position == words.count }
    public var progress: Double { Double(position) / Double(max(1, words.count)) }
    private var tentative: Int?
    private var last = ""
    private static let common = Set(Words.tokens("the a an and or but to of in on is it i you we so for with my me us are this that at as be ja se että ei nyt niin kun tai mä sä mun"))
    private static let filler = Set(["you","thank you","thank you very much","thank you for watching","thanks for watching","please subscribe","bye","bye bye","kiitos","kiitos kun katsoit","kiitos kun katsoitte"])

    public init(_ script: String, start: Int = 0) {
        let tokens = Words.tokens(script)
        words = tokens
        anchors = Dictionary(grouping: tokens.indices.filter { tokens[$0].count >= 4 }, by: { tokens[$0] })
        position = min(max(0, start), max(0, words.count - 1))
        layout(Words.rows(script) { _ in true })
    }

    public mutating func clearPartial() { last = ""; tentative = nil }
    public mutating func layout(_ newRows: [Row]) {
        rows = newRows
        line = row(at: position)
        clearPartial()
    }

    private func row(at index: Int) -> Int {
        var lo = 0, hi = rows.count
        while lo < hi {
            let mid = (lo + hi) / 2
            if rows[mid].words.upperBound <= index { lo = mid + 1 } else { hi = mid }
        }
        return max(0, min(lo, rows.count - 1))
    }

    public mutating func move(_ row: Int) {
        guard !rows.isEmpty else { return }
        line = max(0, min(row, rows.count - 1))
        position = rows[line].words.lowerBound
        clearPartial()
    }

    public func target(visible: Int, first: Int) -> Double {
        guard rows.indices.contains(line) else { return 0 }
        let range = rows[line].words
        let fraction = Double(position - range.lowerBound) / Double(max(1, range.count))
        let lead = line == 0 ? fraction * (range.count <= 2 ? 0.4 : 0.6)
            : fraction * (range.count <= 2 ? 0.8 : 1) - 0.4
        return min(Double(max(first, rows.count - visible)), max(Double(first), Double(line) + lead))
    }

    private struct Hit {
        var score = 0.0
        var count = 0, fresh = 0, end = -1
    }

    private func better(_ h: Hit, than other: Hit) -> Bool {
        if abs(h.score - other.score) > 0.01 { return h.score > other.score }
        let ahead = h.end >= position
        if ahead != (other.end >= position) {
            if min(h.end,other.end) >= max(0, position - 14) && max(h.end,other.end) > position + 1 { return !ahead }
            return ahead
        }
        return ahead ? h.end < other.end : h.end > other.end
    }

    private func best(_ heard: [String], _ range: Range<Int>) -> Hit {
        var prior = Array(repeating: Hit(), count: range.count + 1)
        var winner = Hit()
        for (i, token) in heard.enumerated() {
            var next = Array(repeating: Hit(), count: prior.count)
            for (j, index) in range.enumerated() {
                let script = words[index]
                let similarity = Words.similarity(token, script)
                var cell = prior[j]
                if similarity > 0 {
                    cell.score += similarity * (Self.common.contains(script) ? 0.5 : 1)
                    cell.count += 1
                    if index >= position { cell.fresh += 1 }
                } else { cell.score -= 0.5 }
                for gap in [prior[j+1], next[j]] where gap.score - 0.5 > cell.score {
                    cell = gap
                    cell.score -= 0.5
                }
                guard cell.score > 0 else { continue }
                next[j+1] = cell
                if similarity > 0 {
                    cell.end = index
                    cell.score -= 0.35 * Double(heard.count - 1 - i)
                    if better(cell, than: winner) { winner = cell }
                }
            }
            prior = next
        }
        return winner
    }

    @discardableResult
    public mutating func hear(_ text: String, partial: Bool, silence: Double = 0, age: Double = 0) -> Bool {
        decision = "ei osumaa"
        guard !complete, rows.indices.contains(line), silence <= 0.7, age <= 0.6 else {
            clearPartial()
            decision = complete ? "loppu" : (age > 0.6 ? "vanha" : "hiljaisuus")
            return false
        }
        let previous = tentative
        tentative = nil
        if partial && last == text && previous == nil { decision = "sama"; return false }
        last = partial ? text : ""
        let tail = String(text.suffix(600)).replacingOccurrences(of: #"\[[^\]]*\]|\([^)]*\)|\*[^*]*\*|♪"#, with: " ", options: .regularExpression)
        let heard = Array(Words.tokens(tail).suffix(14))
        guard !heard.isEmpty else { return false }
        if Self.filler.contains(heard.joined(separator: " ")),
           !words[position...].starts(with: heard) { return false }
        let start = rows[max(0, line - 2)].words.lowerBound
        let end = rows[min(rows.count - 1, line + 4)].words.upperBound
        var hit = best(heard, start..<end)
        if heard.count >= 4, end < words.count,
           let candidates = heard.suffix(5).compactMap({ anchors[$0] })
            .filter({ $0.count <= 4 && $0.contains(where: { $0 >= end }) }).min(by: { $0.count < $1.count }) {
            for i in candidates where i >= end {
                let far = best(heard, max(end, i - 14)..<min(words.count, i + 6))
                if far.count >= 4 && far.score >= 3 && far.score > hit.score + 0.75 { hit = far }
            }
        }
        guard hit.end >= position else { return false }
        let target = row(at: hit.end), span = rows[target].words
        let remaining = span.upperBound - hit.end - 1
        if target >= line + 2 {
            guard hit.count >= 3 && hit.score >= 2.2 else { return false }
        } else if hit.count >= 2 {
            guard hit.score >= 1.3 else { return false }
        } else {
            guard hit.end == position, remaining == 0, hit.score >= 1, words[hit.end].count >= 4,
                  span.count == 1 || position > span.lowerBound else { return false }
        }
        if partial && previous != hit.end && (remaining == 0 || (hit.end >= position + 2 && hit.fresh < 3)) {
            tentative = hit.end
            decision = "alustava"
            return false
        }
        let omit = !partial && remaining == 1 && hit.count >= 3 && span.count >= 4
        position = hit.end + (omit ? 2 : 1)
        line = row(at: position)
        decision = hit.end >= end ? "kiinniotto" : "osuma"
        return true
    }
}
