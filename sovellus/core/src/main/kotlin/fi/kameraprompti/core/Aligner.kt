package fi.kameraprompti.core

/**
 * Kohdistaa tunnistetun tekstin loppuosan käsikirjoituksen sanoihin.
 * Seuranta etenee vain eteenpäin. Vertailuun otetaan edelliset rivit (toiston
 * havaitsemiseksi), nykyinen rivi ja [LOOKAHEAD] seuraavaa riviä.
 */
class Aligner(val lines: List<String>) {
    private class Word(val text: String, val line: Int)

    private class Match(val end: Int, val score: Double, val matched: Int, val fresh: Int)

    private val words: List<Word> = lines.flatMapIndexed { line, text -> Words.tokens(text).map { Word(it, line) } }
    private val firstWord = IntArray(lines.size + 1).also { starts ->
        var index = 0
        for (line in lines.indices) {
            starts[line] = index
            while (index < words.size && words[index].line == line) index++
        }
        starts[lines.size] = words.size
    }

    var line = 0
        private set

    /** Seuraavaksi odotetun sanan indeksi. */
    var position = 0
        private set

    var finished = false
        private set

    /** Käyttäjän tekemä siirto. Ainoa tapa liikkua taaksepäin. */
    fun moveTo(target: Int) {
        if (lines.isEmpty()) return
        line = target.coerceIn(0, lines.size - 1)
        position = firstWord[line]
        finished = false
        resetPartial()
    }

    fun startAt(word: Int) {
        if (word !in words.indices) return moveTo(0)
        position = word
        line = words[word].line
        finished = false
        resetPartial()
    }

    /** Preserve the next unread word when the same script wraps differently. */
    fun restoreAfterWrap(previous: Aligner) {
        if (lines.isEmpty()) return
        position = previous.position.coerceAtMost(words.size)
        finished = previous.finished
        line = if (finished) lines.lastIndex else words.getOrNull(position)?.line ?: lines.lastIndex
        resetPartial()
    }

    val progress get() = if (words.isEmpty()) 0f else position.toFloat() / words.size

    val lineWords get() = firstWord[line + 1] - firstWord[line]

    val lineProgress: Double
        get() {
            if (lines.isEmpty()) return 0.0
            return (position - firstWord[line]).toDouble() / lineWords.coerceAtLeast(1)
        }

    private var tentativeEnd = -1
    val needsConfirmation get() = tentativeEnd >= 0
    fun resetPartial() { tentativeEnd = -1 }

    var score = 0.0
        private set
    var proposed = 0
        private set
    var reason = ""
        private set

    private val anchors = words.indices.filter { words[it].text.length >= 4 }
        .groupBy { words[it].text }

    fun hear(transcript: String): Boolean = hear(transcript, false)

    fun hear(transcript: String, partial: Boolean): Boolean {
        val previousEnd = tentativeEnd
        resetPartial()
        proposed = line
        score = 0.0
        reason = "ei osumaa"
        if (finished || words.isEmpty()) return reject("loppu")
        val heard = Words.tokens(Hallucinations.strip(transcript)).takeLast(MAX_HEARD)
        if (heard.isEmpty()) return reject("ei sanoja")
        if (Hallucinations.isKnown(heard) && !expectedNearby(heard)) return reject("täytefraasi")

        val from = firstWord[maxOf(0, line - 2)]
        val until = firstWord[minOf(lines.size, line + LOOKAHEAD + 1)]
        val near = best(heard, from, until)
        // Recover even when an already read phrase won the local search. Only search around
        // rare words in the new tail, never run edit distance against a full long script.
        val far = if (until < words.size && heard.size >= 4) {
            val anchor = heard.takeLast(5).mapNotNull { anchors[it] }
                .filter { it.size <= 4 && it.any { index -> index >= until } }.minByOrNull { it.size }
            anchor?.filter { it >= until }?.mapNotNull {
                best(heard, maxOf(until, it - MAX_HEARD), minOf(words.size, it + 6))
            }?.maxByOrNull { it.score }
        } else null
        val match = if (far != null && far.matched >= 4 && far.score >= 3.0 &&
            far.score > (near?.score ?: 0.0) + 0.75) far else near ?: return false
        score = match.score
        proposed = words[match.end].line
        if (match.end < position) return reject("jo luettu")
        if (!accepts(match)) return reject("heikko osuma")
        // A revised suffix can borrow a strong score from words already read.
        if (partial && match.end >= position + 2 && match.fresh < 3 && match.end != previousEnd) {
            tentativeEnd = match.end
            return reject("hyppy alustava")
        }
        // A streaming decoder may predict the last word from just its first sounds.
        // Confirm this boundary with fresh PCM. An actual match on the next line also suffices.
        if (partial && match.end != previousEnd && match.end == firstWord[proposed + 1] - 1) {
            tentativeEnd = match.end
            proposed = minOf(proposed + 1, lines.lastIndex)
            return reject("rivin loppu alustava")
        }
        reason = if (match === far) "löytyi kauempaa" else "osuma"
        val advanced = advance(match, partial)
        proposed = line
        return advanced
    }

    private fun reject(why: String): Boolean {
        reason = why
        return false
    }

    private fun accepts(match: Match): Boolean {
        val target = words[match.end].line
        if (target >= line + 2) return match.matched >= 3 && match.score >= 2.2
        if (match.matched >= 2) return match.score >= MIN_SCORE
        // Yhden sanan rivi tai rivin viimeinen sana, kun rivi on jo kesken.
        val lastOfLine = match.end == firstWord[target + 1] - 1
        val wholeLine = match.end == firstWord[target]
        return match.end == position && lastOfLine && words[match.end].text.length >= 4 &&
            match.score >= 1.0 && (wholeLine || position > firstWord[line])
    }

    private fun advance(match: Match, partial: Boolean): Boolean {
        val matchedLine = words[match.end].line
        val remaining = firstWord[matchedLine + 1] - 1 - match.end
        val length = firstWord[matchedLine + 1] - firstWord[matchedLine]
        // Rivin viimeinen sana saa jäädä pois, jos näyttö rivistä on muuten vahva.
        val complete = remaining == 0 || (!partial && remaining == 1 && match.matched >= 3 && length >= 4)
        var target = maxOf(line, if (complete) matchedLine + 1 else matchedLine)
        // Ohita rivit, joilla ei ole yhtään sanaa.
        while (target < lines.size && firstWord[target] == firstWord[target + 1]) target++
        val before = position
        val previousLine = line
        if (target >= lines.size) {
            line = lines.size - 1
            position = words.size
            finished = true
        } else {
            line = target
            position = maxOf(position, match.end + 1, firstWord[target])
        }
        return position > before || line != previousLine
    }

    /** Paikallinen kohdistus (Smith–Waterman), jossa tunnisteen loppu painottuu. */
    private fun best(heard: List<String>, from: Int, to: Int): Match? {
        val width = to - from
        if (width <= 0) return null
        var scores = DoubleArray(width + 1)
        var counts = IntArray(width + 1)
        var support = IntArray(width + 1)
        var result: Match? = null
        for (i in heard.indices) {
            val nextScores = DoubleArray(width + 1)
            val nextCounts = IntArray(width + 1)
            val nextSupport = IntArray(width + 1)
            val tail = TAIL_PENALTY * (heard.size - 1 - i)
            for (j in 1..width) {
                val script = words[from + j - 1].text
                val similarity = Words.similarity(heard[i], script)
                val matches = similarity > 0.0
                val step = if (matches) similarity * weight(script) else -MISMATCH
                var score = scores[j - 1] + step
                var count = counts[j - 1] + if (matches) 1 else 0
                var fresh = support[j - 1] + if (matches && from + j - 1 >= position) 1 else 0
                if (scores[j] - GAP > score) {
                    score = scores[j] - GAP
                    count = counts[j]
                    fresh = support[j]
                }
                if (nextScores[j - 1] - GAP > score) {
                    score = nextScores[j - 1] - GAP
                    count = nextCounts[j - 1]
                    fresh = nextSupport[j - 1]
                }
                if (score <= 0.0) continue
                nextScores[j] = score
                nextCounts[j] = count
                nextSupport[j] = fresh
                if (matches) {
                    val candidate = Match(from + j - 1, score - tail, count, fresh)
                    if (better(candidate, result)) result = candidate
                }
            }
            scores = nextScores
            counts = nextCounts
            support = nextSupport
        }
        return result
    }

    /** Tasapisteissä valitaan lähin vielä lukematon kohta. */
    private fun better(candidate: Match, current: Match?): Boolean {
        if (current == null || candidate.score > current.score + EPSILON) return true
        if (candidate.score < current.score - EPSILON) return false
        val ahead = candidate.end >= position
        val currentAhead = current.end >= position
        // On an exact tie with the last phrase, wait for a distinguishing word.
        if (ahead != currentAhead && minOf(candidate.end, current.end) == position - 1 &&
            maxOf(candidate.end, current.end) > position + 1) return !ahead
        if (ahead != currentAhead) return ahead
        return if (ahead) candidate.end < current.end else candidate.end > current.end
    }

    private fun expectedNearby(heard: List<String>): Boolean {
        val end = firstWord[minOf(lines.size, line + 2)]
        val expected = words.subList(minOf(position, end), end).map { it.text }
        return expected.windowed(heard.size).any { it == heard }
    }

    private fun weight(word: String): Double = if (word in COMMON) 0.5 else 1.0

    private companion object {
        const val LOOKAHEAD = 4
        const val MAX_HEARD = 14
        const val MIN_SCORE = 1.3
        const val MISMATCH = 0.5
        const val GAP = 0.5
        const val TAIL_PENALTY = 0.35
        const val EPSILON = 0.01
        val COMMON = setOf(
            "the", "a", "an", "and", "or", "but", "to", "of", "in", "on", "is", "it", "i", "you", "we", "so",
            "for", "with", "my", "me", "us", "are", "this", "that", "at", "as", "be",
            "ja", "se", "että", "ei", "nyt", "niin", "kun", "tai", "mä", "sä", "mun",
        )
    }
}
