package fi.kameraprompti.core

/** Whisperin tyypilliset tekstit, joita se tuottaa hiljaisuudesta tai kohinasta. */
object Hallucinations {
    private val annotations = Regex("\\[[^\\]]*]|\\([^)]*\\)|\\*[^*]*\\*|♪")

    private val phrases = listOf(
        "you",
        "thank you",
        "thank you very much",
        "thank you for watching",
        "thanks for watching",
        "please subscribe",
        "bye",
        "bye bye",
        "kiitos",
        "kiitos kun katsoit",
        "kiitos kun katsoitte",
    ).map { Words.tokens(it) }.toSet()

    fun strip(text: String): String = text.replace(annotations, " ").trim()

    fun isKnown(tokens: List<String>): Boolean = tokens in phrases
}
