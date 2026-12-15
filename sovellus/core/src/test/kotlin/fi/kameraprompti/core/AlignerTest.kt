package fi.kameraprompti.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlignerTest {
    private val script = listOf(
        "Hello everyone and welcome to my kitchen",
        "I wanted to film this outside today but",
        "the weather had completely different plans for us",
        "so we are going to cook something warm",
        "first you need two large ripe tomatoes",
        "chop them into small pieces with care",
        "then heat some olive oil in a pan",
        "add garlic and let it turn golden",
        "pour in the chopped fruit and stir gently",
        "season with salt pepper and fresh basil",
        "let everything simmer for about ten minutes",
        "meanwhile boil water for the pasta",
    )

    private fun onSecondLine() = Aligner(script).apply { moveTo(1) }

    private fun assertMovesToThirdLine(heard: String) {
        val aligner = onSecondLine()
        aligner.hear(heard)
        assertEquals(2, aligner.line, heard)
    }

    @Test
    fun continuousReadingMovesFromLineTwoToThree() {
        val aligner = onSecondLine()
        aligner.hear("I wanted to film")
        assertEquals(1, aligner.line)
        aligner.hear("to film this outside today, but")
        assertEquals(2, aligner.line)
    }

    @Test
    fun omittedWordStillMoves() {
        assertMovesToThirdLine("film this outside but")
        assertMovesToThirdLine("film this outside today")
        assertMovesToThirdLine("to film outside today but")
    }

    @Test
    fun misrecognizedWordStillMoves() {
        assertMovesToThirdLine("film this outside Tuesday but")
        assertMovesToThirdLine("film this outside today bat")
    }

    @Test
    fun findsLineThreeWhenEndOfLineTwoIsMissing() {
        val aligner = onSecondLine()
        aligner.hear("I wanted to film")
        aligner.hear("the weather had completely")
        assertEquals(2, aligner.line)
    }

    @Test
    fun silenceAndHallucinationsDoNotMove() {
        val aligner = onSecondLine()
        for (heard in listOf("", "   ", "Thank you.", "[BLANK_AUDIO]", "(music)", "Thanks for watching!", "you", "♪")) {
            assertFalse(aligner.hear(heard), heard)
            assertEquals(1, aligner.line, heard)
        }
    }

    @Test
    fun repeatedTextDoesNotMoveAgain() {
        val aligner = onSecondLine()
        aligner.hear("film this outside today but")
        repeat(5) { aligner.hear("film this outside today but") }
        assertEquals(2, aligner.line)
    }

    @Test
    fun neverMovesBackwards() {
        val aligner = Aligner(script).apply { moveTo(4) }
        aligner.hear("Hello everyone and welcome to my kitchen")
        aligner.hear("I wanted to film this outside today but")
        assertEquals(4, aligner.line)
    }

    @Test
    fun simulatedPartialResultsPassAllLines() {
        val spoken = script.flatMap { Words.tokens(it) }
        for (errorEvery in listOf(0, 7)) {
            val aligner = Aligner(script)
            var previous = 0
            var wordsOnSameLine = 0
            for (i in spoken.indices) {
                val window = (maxOf(0, i - 6)..i).map { k ->
                    if (errorEvery > 0 && k % errorEvery == 3) "zzz" else spoken[k]
                }
                aligner.hear(window.joinToString(" "))
                assertTrue(aligner.line >= previous)
                wordsOnSameLine = if (aligner.line == previous) wordsOnSameLine + 1 else 0
                assertTrue(wordsOnSameLine <= 11, "jumissa rivillä ${aligner.line}, sana $i")
                previous = aligner.line
            }
            assertEquals(script.size - 1, aligner.line)
        }
    }

    @Test
    fun shownTextIsTheTrackedText() {
        val recognition = Recognition("film this outside today but")
        val update = Following(onSecondLine()).accept(recognition)
        assertEquals(recognition.text, update.shown)
        assertEquals(1, update.previousLine)
        assertEquals(2, update.line)
        assertTrue(update.lineChanged)
    }

    @Test
    fun partialDoesNotGuessTheLastWord() {
        val a = onSecondLine()
        val f = Following(a)
        assertFalse(f.accept(Recognition("film this outside today", true)).lineChanged)
        assertFalse(f.accept(Recognition("film this outside today but", true)).lineChanged)
        assertTrue(a.needsConfirmation)
        assertTrue(f.accept(Recognition("film this outside today but", true)).lineChanged)
        assertFalse(f.accept(Recognition("film this outside today but", true)).lineChanged)
        assertEquals(2, a.line)
    }

    @Test
    fun omittedLineAndDistantRecoveryWithOldPrefix() {
        val a = Aligner(script)
        a.hear("hello everyone and welcome to my kitchen")
        a.hear("the weather had completely", true)
        assertEquals(2, a.line)
        repeat(2) { a.hear("the weather had completely season with salt pepper and fresh basil", true) }
        assertEquals(10, a.line)
        assertEquals("löytyi kauempaa", a.reason)
        assertFalse(a.hear("welcome to my kitchen"))
    }

    @Test
    fun finnishAndApproximateMatches() {
        val fi = Aligner(listOf("Tänään teemme hyvää ruokaa", "Aloita tästä"))
        assertTrue(fi.hear("tänään teemme hyvaa ruokaa"))
        assertEquals(1, fi.line)
        val a = onSecondLine()
        repeat(2) { a.hear("wanted to film film this outsid today but", true) }
        assertEquals(2, a.line)
    }

    @Test
    fun staleAndDuplicatePartialsCannotAdvance() {
        val t = Transcript()
        val r = Recognition("film this outside", true)
        assertEquals(null, t.rejection(r, 10))
        assertEquals("sama tulos", t.rejection(r, 100))
        assertEquals("hiljaisuus", t.rejection(Recognition("something fresh", true), 1200))
        assertTrue(expired(Language.ENGLISH, 601))
        assertFalse(expired(Language.ENGLISH, 100))
        assertEquals(listOf("don't stop", "keep going", "[unk]"), Words.grammar("Don’t stop.\nKeep going!"))
    }
}
