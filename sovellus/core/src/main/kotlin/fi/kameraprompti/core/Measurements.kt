package fi.kameraprompti.core

enum class Mode(val code: String) {
    PREVIEW("esikatselu"),
    RECORDING("tallennus"),
    PROMPTER("prompteri"),
}

/**
 * Yksi lokirivi. Ajat ovat millisekunteja istunnon alusta. Rivinumerot alkavat ykkösestä.
 * Jumiutumisrivillä tunnistuksen ajat ovat tyhjiä.
 */
data class LogRow(
    val type: String,
    val mode: Mode,
    val language: Language,
    val previousLine: Int,
    val newLine: Int,
    val captureDelayMs: Long? = null,
    val audioEndMs: Long? = null,
    val decodeStartMs: Long? = null,
    val recognizedMs: Long? = null,
    val selectedMs: Long? = null,
    val drawnMs: Long? = null,
    val windowMs: Long? = null,
    val heard: String = "",
    val session: Long = 0,
    val at: Long = System.currentTimeMillis(),
    val id: String = "",
    val partial: Boolean = false,
    val proposed: Int? = null,
    val score: Double? = null,
    val reason: String = "",
    val error: String = "",
    val rms: Double? = null,
    val rate: Int? = null,
    val channels: Int? = null,
    val drops: Int? = null,
    val bufferMs: Long? = null,
    val ageMs: Long? = null,
    val speechEndMs: Long? = null,
    val detail: String = "",
) {
    fun csv(device: Device): String = listOf(
        type, mode.code, language.whisperCode, previousLine, newLine,
        captureDelayMs, audioEndMs, decodeStartMs, recognizedMs, selectedMs, drawnMs,
        difference(decodeStartMs, audioEndMs)?.let { (it - (captureDelayMs ?: 0L)).coerceAtLeast(0) },
        difference(recognizedMs, decodeStartMs),
        difference(selectedMs, recognizedMs),
        difference(drawnMs, selectedMs),
        difference(drawnMs, audioEndMs),
        windowMs, safe(heard), session, at, id, device.version, device.model, device.android,
        if (language == Language.ENGLISH) "Vosk 0.3.75" else "whisper.cpp 1.8.3",
        if (language == Language.ENGLISH) "small-en-us-0.15" else "small-q5_1",
        if (partial) safe(heard) else "", partial, proposed, score, reason, safe(error), rms,
        rate, channels, drops, bufferMs, ageMs, speechEndMs, difference(drawnMs, speechEndMs), safe(detail),
    ).joinToString(",") { escape(it?.toString().orEmpty()) }

    private fun difference(later: Long?, earlier: Long?): Long? =
        if (later == null || earlier == null) null else later - earlier

    private fun safe(value: String) =
        if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'" + value else value

    private fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }

    companion object {
        const val CHANGE = "rivinvaihto"
        const val STALL = "jumiutuminen"
        const val HEADER = "tyyppi,tila,kieli,edellinen_rivi,uusi_rivi,kaappausviive_ms,aani_loppu_ms," +
            "tunnistus_alkoi_ms,tunnistus_valmis_ms,valinta_ms,nakyma_ms,odotus_ms,tunnistus_kesto_ms," +
            "valinta_kesto_ms,nakyma_kesto_ms,aanesta_nayttoon_ms,ikkuna_ms,kuultu," +
            "istunto,unix_ms,kierros,versio,laite,android,moottori,malli,osatulos,on_osatulos," +
            "ehdotettu_rivi,pisteet,syy,virhe,rms,hz,kanavat,kadonneet_paketit,puskuri_ms," +
            "aanen_ika_ms,viimeinen_puhekehys_ms,puhekehyksesta_piirtoon_ms,havainto"
    }
}

/**
 * Ilmoittaa kerran jumiutumisesta, kun puhe on jatkunut yli [limitMs] ilman etenemistä.
 * Vähintään [pauseMs] mittainen tauko nollaa laskurin.
 */
class StallDetector(private val limitMs: Long = 3_000, private val pauseMs: Long = 1_000) {
    private var speechStart: Long? = null
    private var lastSpeech = 0L
    private var reported = false

    fun update(nowMs: Long, speech: Boolean): Boolean {
        if (speechStart != null && nowMs - lastSpeech > pauseMs) reset()
        if (speech) {
            if (speechStart == null) speechStart = nowMs
            lastSpeech = nowMs
        }
        val start = speechStart ?: return false
        if (!speech || reported || nowMs - start <= limitMs) return false
        reported = true
        return true
    }

    fun progress() = reset()

    fun reset() {
        speechStart = null
        reported = false
    }
}

fun meterReading(peak: Int, speechFrames: Int, requests: Int, silenced: Boolean?): String {
    val state = when {
        silenced == true -> "Android mykisti mikrofonin"
        peak == 0 -> "Ei äänisignaalia"
        speechFrames == 0 -> "Ääntä alle puherajan"
        else -> "Puheraja ylittyi"
    }
    return "$state · huippu $peak · puhekehyksiä $speechFrames · pyyntöjä $requests"
}

fun outcome(update: Update?): String = when {
    update == null -> "Tunnistusvirhe"
    update.shown.isBlank() -> "Tyhjä tulos"
    update.lineChanged -> LogRow.CHANGE
    update.progressed -> "Sana löytyi"
    else -> "Tekstiä ilman etenemistä"
}

data class Device(val version: String, val model: String, val android: String)
