package fi.kameraprompti.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MeasurementsTest {
    @Test
    fun languageMapsToWhisperCode() {
        assertEquals("en", Language.ENGLISH.whisperCode)
        assertEquals("fi", Language.FINNISH.whisperCode)
        assertEquals(Language.ENGLISH, Language.fromCode("en"))
        assertEquals(Language.FINNISH, Language.fromCode("fi"))
    }

    @Test
    fun csvRowMatchesHeaderAndEscapes() {
        val row = LogRow(
            LogRow.CHANGE, Mode.RECORDING, Language.ENGLISH, 2, 3,
            captureDelayMs = 5, audioEndMs = 1000, decodeStartMs = 1010, recognizedMs = 1500,
            selectedMs = 1502, drawnMs = 1515, windowMs = 3000, heard = "today, \"but\"",
        )
        val csv = row.csv(device)
        assertTrue(csv.contains("\"today, \"\"but\"\"\""))
        assertTrue(csv.contains("5,490,2,13,515,3000"))
        assertTrue(csv.contains("1.2.0,CPH2415,15,Vosk 0.3.75,small-en-us-0.15"))
    }

    private val device = Device("1.2.0", "CPH2415", "15")

    @Test
    fun fullSessionHasConsistentColumnsEvenWithoutChanges() {
        val fields = LogRow.HEADER.split(",")
        for (type in listOf("Tunnistus alkaa", "Tyhjä tulos", "hylätty", "Tunnistusvirhe", LogRow.STALL, LogRow.CHANGE)) {
            val row = LogRow(type, Mode.RECORDING, Language.ENGLISH, 1, 1, session = 123,
                heard = "=sana", partial = true, reason = "vanha ääni", rms = 0.05, windowMs = 80)
            val values = row.csv(device).split(",")
            assertEquals(fields.size, values.size)
            val data = fields.zip(values).toMap()
            assertEquals("123", data["istunto"])
            assertEquals("'=sana", data["osatulos"])
            assertEquals("", data["tunnistus_kesto_ms"])
            assertEquals("vanha ääni", data["syy"])
        }
    }

    @Test
    fun detectsStallOncePerSpeechRun() {
        val detector = StallDetector()
        var stalls = 0
        for (now in 0L..8_000L step 100) if (detector.update(now, true)) stalls++
        assertEquals(1, stalls)
    }

    @Test
    fun pauseAndProgressResetStall() {
        val detector = StallDetector()
        for (now in 0L..2_500L step 100) assertFalse(detector.update(now, true))
        for (now in 2_600L..5_000L step 100) assertFalse(detector.update(now, false))
        for (now in 5_100L..7_500L step 100) assertFalse(detector.update(now, true))
        detector.progress()
        for (now in 7_600L..10_000L step 100) assertFalse(detector.update(now, true))
        assertTrue((10_100L..11_000L step 100).any { detector.update(it, true) })
    }

    @Test
    fun wrapsScriptIntoRows() {
        val rows = Words.wrap("One two three four.\nFive six") { it.length <= 9 }
        assertEquals(listOf("One two", "three", "four.", "Five six"), rows)
    }

    @Test
    fun signalAndRecognitionAreSeparate() {
        assertTrue(meterReading(0, 0, 0, true).startsWith("Android mykisti"))
        assertTrue(meterReading(0, 0, 0, false).startsWith("Ei äänisignaalia"))
        assertTrue(meterReading(20, 0, 0, null).startsWith("Ääntä alle"))
        assertTrue(meterReading(900, 12, 3, false).startsWith("Puheraja ylittyi"))
        assertEquals("Tunnistusvirhe", outcome(null))
        assertEquals("Tyhjä tulos", outcome(Update("", 0, 0, false)))
        assertEquals("Tekstiä ilman etenemistä", outcome(Update("hello", 0, 0, false)))
        assertEquals("Sana löytyi", outcome(Update("hello", 0, 0, true)))
        assertEquals(LogRow.CHANGE, outcome(Update("hello", 0, 1, true)))
    }

    @Test
    fun stallAt8305CanPrecedeFirstResult() {
        val detector = StallDetector()
        val gate = VoiceGate()
        val tone = FloatArray(320) { (0.08 * kotlin.math.sin(it * kotlin.math.PI / 16)).toFloat() }
        val times = (5285L..10005L step 20).filter { detector.update(it, gate.isSpeech(tone)) }
        assertEquals(listOf(8305L), times)
    }
}
