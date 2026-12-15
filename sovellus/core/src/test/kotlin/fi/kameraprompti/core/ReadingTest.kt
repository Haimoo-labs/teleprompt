package fi.kameraprompti.core

import kotlin.test.*

class ReadingTest {
    @Test fun breathRestAndRestart() {
        for (pause in listOf(300L, 800L, 2000L)) {
            val m = PromptMotion(90.0)
            m.aim(90.0, 0)
            for (now in 10L..pause step 10) {
                val before = m.offset
                m.frame(now)
                assertTrue(m.offset in before..90.0)
            }
            assertEquals(pause < 2000L, m.moving)
            val v = m.speed
            m.aim(150.0, pause)
            m.frame(pause + 10)
            assertTrue(m.speed > 0 && m.speed - v <= 3.601)
        }
    }

    @Test fun namesRemainWholeAndUnknownDoesNotCount() {
        val script = "Visit Rajamäki and Haimoo Roastery this afternoon"
        assertEquals("visit rajamaki and haimoo roastery this afternoon", Words.grammar(script).first())
        val a = Aligner(listOf(script))
        for (noise in listOf("[unk]", "ki", "ki [unk]")) assertFalse(a.hear(noise))
        assertTrue(a.hear("visit rajamaki"))
        assertTrue(a.hear("and [unk] this afternoon"))
        assertTrue(a.finished)
    }

    @Test fun aRevisedSuffixCannotBorrowTheWholeIntroduction() {
        val a = Aligner(listOf("today we explore cherry coffee beans under bright lights"))
        assertTrue(a.hear("today we explore", true))
        assertFalse(a.hear("today we explore coffee beans", true))
        assertTrue(a.needsConfirmation)
        assertTrue(a.hear("today we explore cherry", true))
        assertEquals(4, a.position)
        assertTrue(a.hear("coffee beans under", true))
        assertEquals(7, a.position)
    }

    @Test fun correctionAndParaphrase() {
        val a = Aligner(listOf("the coffee will be ready soon", "the coffee will be cold later",
            "take your favourite cup and enjoy"))
        a.hear("the coffee will be", true)
        assertEquals(4, a.position)
        assertFalse(a.hear("will be", true))
        assertTrue(a.hear("the coffee will be will be ready", true))
        assertEquals(5, a.position)
        assertTrue(a.hear("now grab your favourite cup and enjoy"))
        assertTrue(a.finished)
    }
    @Test fun shortRowsStayVisibleAndSpokenIndicesSurviveWrapping() {
        val script = "Welcome to Haimoo Roastery today.\nYes.\nHello there.\n" +
            "A long sentence ends with an extraordinarilylongword here."
        val layout = PromptLayout(360, 70f)
        for (limit in listOf(16, 20)) {
            val rows = Words.rows(script) { it.length <= limit }
            assertTrue(rows.any { it.display.contains("Haimoo Roastery") })
            assertTrue(rows.all { it.display.length <= limit })
            assertEquals(Words.tokens(script), rows.flatMap { Words.tokens(it.spoken) })
            val reader = Aligner(rows.map { it.spoken })
            for (word in 5..7) {
                reader.startAt(word)
                assertTrue(layout.target(reader) <= (reader.line + .1) * layout.pitch)
            }
        }
        assertEquals(listOf("we all", "enjoy coffee"), Words.wrap("we all enjoy coffee") { it.length <= 13 })
    }
}
