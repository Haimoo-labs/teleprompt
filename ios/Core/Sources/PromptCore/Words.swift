import Foundation

public struct Row: Equatable {
    public let text: String
    public let words: Range<Int>
}

public enum Words {
    public static func tokens(_ script: String) -> [String] {
        script.lowercased().filter { !"'’`".contains($0) }
            .split { !$0.isLetter && !$0.isNumber }.map(String.init)
    }

    public static func rows(_ script: String, fits: (String) -> Bool) -> [Row] {
        var result: [Row] = []
        var index = 0
        func add(_ text: String, spoken: String? = nil) {
            let end = index + tokens(spoken ?? text).count
            result.append(Row(text: text, words: index..<end))
            index = end
        }
        let separated = script.replacingOccurrences(of: #"(?<=[.!?…])\s+"#, with: "\n", options: .regularExpression)
        for sentence in separated.split(whereSeparator: \.isNewline) {
            let parts = sentence.split(whereSeparator: \.isWhitespace).map(String.init)
            var i = 0
            while i < parts.count {
                let word = parts[i]
                if !fits(word) {
                    var fragment = "", spoken = word
                    for letter in word {
                        if !fragment.isEmpty && !fits(fragment + String(letter)) {
                            add(fragment, spoken: spoken)
                            spoken = ""
                            fragment = ""
                        }
                        fragment.append(letter)
                    }
                    add(fragment, spoken: spoken)
                    i += 1
                    continue
                }
                var end = i + 1, phrase = -1
                var row = word
                while end < parts.count {
                    if let last = row.last, ",;:–—".contains(last) { phrase = end }
                    let next = row + " " + parts[end]
                    if !fits(next) { break }
                    row = next
                    end += 1
                }
                if end < parts.count && end > i + 1 {
                    let name = parts[end-1].first?.isUppercase == true && parts[end].first?.isUppercase == true
                    if (name || (end == parts.count - 1 && end > i + 2)) && fits(parts[end-1] + " " + parts[end]) {
                        end -= 1
                    } else if phrase > i + 1 && end - phrase <= 1 { end = phrase }
                }
                add(parts[i..<end].joined(separator: " "))
                i = end
            }
        }
        return result
    }

    static func similarity(_ lhs: String, _ rhs: String) -> Double {
        if lhs == rhs { return 1 }
        let a = Array(lhs), b = Array(rhs)
        let short = min(a.count,b.count), long = max(a.count,b.count)
        guard short >= 4, long - short <= 4 else { return 0 }
        if lhs.compare(rhs, options: .diacriticInsensitive) == .orderedSame { return 1 }
        let prefix = zip(a,b).prefix(while: ==).count
        if long > 64 { return Double(prefix) >= Double(long) * 0.8 ? 0.8 : 0 }
        var previous = Array(0...b.count)
        for i in a.indices {
            var current = [i+1]
            for j in b.indices {
                current.append(min(previous[j] + (a[i] == b[j] ? 0 : 1), previous[j+1] + 1, current[j] + 1))
            }
            previous = current
        }
        let distance = previous[b.count]
        if distance <= 1 { return 0.85 }
        if prefix >= 4 && Double(prefix) >= Double(long) * 0.64 { return 0.8 }
        return short >= 6 && distance == 2 ? 0.75 : 0
    }
}
