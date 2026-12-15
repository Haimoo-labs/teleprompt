package fi.kameraprompti.core

import java.util.Locale
import java.text.Normalizer

object Words {
    private val token = Regex("[\\p{L}\\p{N}]+")
    private val apostrophes = Regex("['’`]")

    fun tokens(text: String): List<String> =
        token.findAll(text.lowercase(Locale.ROOT).replace(apostrophes, "")).map { it.value }.toList()

    private val marks = Regex("\\p{M}+")
    private fun folded(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "")

    /** Include an unknown path so unrelated speech need not become script words. */
    fun grammar(script: String): List<String> {
        val phrases = folded(script.lowercase(Locale.ROOT)).replace('’', '\'')
            .split(Regex("[.!?\\n]+")).flatMap { sentence ->
                Regex("[\\p{L}]+(?:'[\\p{L}]+)*").findAll(sentence).map { it.value }.toList()
                    .chunked(24).map { it.joinToString(" ") }
            }.distinct()
        require(phrases.isNotEmpty()) { "Englanninkielinen teksti puuttuu." }
        return phrases + "[unk]"
    }

    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val shorter = minOf(a.length, b.length)
        val longer = maxOf(a.length, b.length)
        if (shorter < 4 || longer - shorter > 4) return 0.0
        if (a.length == b.length && (a.any { it.code > 127 } || b.any { it.code > 127 }) &&
            folded(a) == folded(b)) return 1.0
        val distance = distance(a, b)
        if (distance <= 1) return 0.85
        var prefix = 0
        while (prefix < shorter && a[prefix] == b[prefix]) prefix++
        if (prefix >= 4 && prefix >= longer * 0.64) return 0.8
        if (shorter >= 6 && distance == 2) return 0.75
        return 0.0
    }

    private fun distance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val substitution = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(substitution, previous[j] + 1, current[j - 1] + 1)
            }
            previous = current.also { current = previous }
        }
        return previous[b.length]
    }

    data class Row(val display: String, val spoken: String = display)

    fun wrap(script: String, fits: (String) -> Boolean) = rows(script, fits).map { it.display }

    /** Visual continuations must not add words to the speech index. */
    fun rows(script: String, fits: (String) -> Boolean): List<Row> = buildList {
        val space = Regex("\\s+")
        for (sentence in script.trim().split(Regex("(?:\\r?\\n)+|(?<=[.!?…])\\s+"))) {
            val words = sentence.trim().split(space).filter(String::isNotEmpty)
            var i = 0
            while (i < words.size) {
                val word = words[i]
                if (!fits(word)) {
                    var start = 0
                    while (start < word.length) {
                        var end = word.offsetByCodePoints(start, 1)
                        while (end < word.length) {
                            val next = word.offsetByCodePoints(end, 1)
                            if (!fits(word.substring(start, next))) break
                            end = next
                        }
                        add(Row(word.substring(start, end), if (start == 0) word else ""))
                        start = end
                    }
                    i++
                    continue
                }
                var end = i + 1
                var phrase = -1
                var row = word
                while (end < words.size) {
                    if (row.last() in ",;:–—") phrase = end
                    val next = row + " " + words[end]
                    if (!fits(next)) break
                    row = next
                    end++
                }
                if (end < words.size && end > i + 1) {
                    val pair = words[end - 1] + " " + words[end]
                    val name = words[end - 1].first().isUpperCase() && words[end].first().isUpperCase()
                    if ((name || end == words.lastIndex && end > i + 2) && fits(pair)) end--
                    else if (phrase > i + 1 && end - phrase <= 1) end = phrase
                }
                add(Row(words.subList(i, end).joinToString(" ")))
                i = end
            }
        }
    }
}
