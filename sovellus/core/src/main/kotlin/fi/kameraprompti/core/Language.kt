package fi.kameraprompti.core

/** Käsikirjoituksen kieli. [whisperCode] annetaan tunnistimelle aina erikseen. */
enum class Language(val whisperCode: String, val label: String) {
    FINNISH("fi", "Suomi"),
    ENGLISH("en", "English");

    companion object {
        fun fromCode(code: String?): Language = entries.firstOrNull { it.whisperCode == code } ?: FINNISH
    }
}
