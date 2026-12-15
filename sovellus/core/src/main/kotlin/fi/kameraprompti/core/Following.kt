package fi.kameraprompti.core

/** Yksi tunnistustulos. Sama olio annetaan sekä Kuultu-kenttään että seurantaan. */
data class Recognition(val text: String, val partial: Boolean = false)

data class Update(val shown: String, val previousLine: Int, val line: Int, val progressed: Boolean) {
    val lineChanged: Boolean get() = previousLine != line
}

class Following(private val aligner: Aligner) {
    fun accept(recognition: Recognition): Update {
        val previous = aligner.line
        val progressed = aligner.hear(recognition.text, recognition.partial)
        return Update(recognition.text, previous, aligner.line, progressed)
    }
}

/** One continuous stream. A partial can be revised, so don't append it to the previous partial. */
class Transcript {
    private var previous = ""
    fun rejection(result: Recognition, speechAgeMs: Long, confirming: Boolean = false): String? {
        val text = result.text
        val duplicate = text == previous
        previous = if (result.partial) text else ""
        return when {
            text.isBlank() -> "tyhjä"
            duplicate && !confirming -> "sama tulos"
            speechAgeMs > 700 -> "hiljaisuus"
            else -> null
        }
    }
}

fun expired(language: Language, ageMs: Long): Boolean =
    ageMs > if (language == Language.ENGLISH) 600L else 3000L
