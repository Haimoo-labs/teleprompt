package fi.kameraprompti.core

import java.util.Locale

object Words {
    private val token = Regex("[\\p{L}\\p{N}]+")
    private val apostrophes = Regex("['’`]")

    fun tokens(text: String): List<String> =
        token.findAll(text.lowercase(Locale.ROOT).replace(apostrophes, "")).map { it.value }.toList()

    /** Include an unknown path so unrelated speech need not become script words. */
    fun grammar(script: String): List<String> {
        val phrases = script.lowercase(Locale.ROOT).replace('’', '\'')
            .split(Regex("[.!?\\n]+")).flatMap { sentence ->
                Regex("[a-z]+(?:'[a-z]+)*").findAll(sentence).map { it.value }.toList()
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

    /** Jakaa käsikirjoituksen näyttöriveiksi. [fits] kertoo, mahtuuko teksti yhdelle riville. */
    fun wrap(script: String, fits: (String) -> Boolean): List<String> {
        val result = mutableListOf<String>()
        for (sentence in script.trim().split(Regex("(?:\\r?\\n)+|(?<=[.!?…])\\s+"))) {
            var row = ""
            for (word in sentence.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }) {
                val candidate = if (row.isEmpty()) word else "$row $word"
                if (row.isNotEmpty() && !fits(candidate)) {
                    result += row
                    row = word
                } else {
                    row = candidate
                }
            }
            if (row.isNotEmpty()) result += row
        }
        return result
    }
}
