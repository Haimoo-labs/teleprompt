package fi.kameraprompti.core

import kotlin.math.roundToLong
import kotlin.test.*

class PromptMotionTest {
    private val layout = PromptLayout(432, 70f)
    private val pitch = layout.pitch

    @Test fun wordsAdvanceButRejectedAndRepeatedPartialsDoNot() {
        val a = Aligner(listOf("today we bake delicious chocolate cookies", "ready to start", "serve them warm"))
        val m = PromptMotion(pitch)
        fun hear(text: String) {
            if (a.hear(text, true)) m.aim(layout.target(a), 10)
        }
        hear("today we bake")
        assertEquals(0, a.line)
        val first = m.target
        assertTrue(first in 1.0..pitch)
        hear("today we bake")
        hear("bicycle xylophone")
        assertEquals(first, m.target)
        hear("today we bake delicious chocolate")
        assertTrue(m.target > first)
        hear("today we bake delicious chocolate cookies")
        assertEquals(0, a.line)
        val pending = m.target
        hear("today we bake delicious chocolate cookies")
        assertEquals(1, a.line)
        assertTrue(m.target > pending && m.target - pending < pitch / 4)
    }

    @Test fun twoChanges162msApartThenSkipTwoRows() {
        val m = PromptMotion(pitch)
        m.aim(pitch, 0)
        m.frame(80)
        m.frame(162)
        val speed = m.speed
        val visible = m.offset
        assertTrue(speed > 0 && visible < pitch)
        m.aim(2 * pitch, 162)
        assertEquals(speed, m.speed)
        assertEquals(visible, m.offset)
        m.frame(178)
        assertTrue(m.speed > speed)
        m.aim(4 * pitch, 190)
        m.aim(3 * pitch, 200)
        assertEquals(4 * pitch, m.target)
        for (now in 210L..3300L step 16) {
            val before = m.offset
            m.frame(now)
            assertTrue(m.offset in before..m.target)
        }
        assertEquals(4 * pitch, m.offset)
        assertFalse(m.moving)
    }

    @Test fun pauseResumeManualReturnAndSilence() {
        val m = PromptMotion(pitch)
        m.aim(4 * pitch, 0)
        m.frame(30)
        m.pause()
        val atPause = m.offset
        m.aim(6 * pitch, 200)
        m.frame(60_000)
        assertFalse(m.moving)
        assertEquals(atPause, m.offset)
        m.resume(60_000)
        m.frame(60_000)
        assertEquals(atPause, m.offset)
        m.frame(60_016)
        assertTrue(m.offset - atPause in 0.01..pitch * 0.08)
        m.jump(0.0)
        assertEquals(0.0, m.speed)
        assertFalse(m.moving)
        m.aim(pitch, 60_100)
        for (now in 60_116L..60_500L step 16) m.frame(now)
        val cruising = m.speed
        for (now in 60_516L..60_788L step 16) m.frame(now)
        assertTrue(m.speed > 0 && m.speed < cruising)
        for (now in 60_804L..62_000L step 16) m.frame(now)
        assertEquals(pitch, m.offset)
        assertFalse(m.moving)
        m.frame(200_000)
        assertEquals(pitch, m.offset)
    }

    @Test fun textSizeAndWidthPreserveExactWordAndLastLine() {
        val text = "read the first part of this script ".repeat(1200)
        val a = Aligner(Words.wrap(text) { it.length <= 35 })
        a.moveTo(500)
        assertTrue(a.hear("read the first part"))
        val b = Aligner(Words.wrap(text) { it.length <= 14 })
        b.restoreAfterWrap(a)
        assertEquals(a.position, b.position)
        assertTrue(b.line > a.line)
        val bigger = PromptLayout(540, 142f)
        assertEquals(142.0, bigger.pitch)
        assertTrue(bigger.target(b) > layout.target(b))
        val last = Aligner(listOf("read the first part", "finish here"))
        last.moveTo(1)
        last.hear("finish here")
        assertTrue(last.finished)
        assertEquals(pitch, layout.target(last))
        val rewrapped = Aligner(listOf("read the", "first part", "finish", "here"))
        rewrapped.restoreAfterWrap(last)
        assertTrue(rewrapped.finished)
        assertEquals(3 * pitch, layout.target(rewrapped))
    }

    @Test fun steadySlowAndFastAtDifferentRefreshRates() {
        for (interval in listOf(160, 320, 750)) {
            val traces = listOf(60, 90, 120).map { hz ->
                val m = PromptMotion(pitch)
                val trace = mutableListOf<Double>()
                var hits = 0
                for (frame in 0..(16 * hz)) {
                    val now = (frame * 1000.0 / hz).roundToLong()
                    while (hits < 18 && now >= hits * interval) {
                        m.aim(++hits * pitch / 4, (hits - 1L) * interval)
                    }
                    val before = m.offset
                    m.frame(now)
                    assertTrue(m.offset in before..m.target)
                    if (frame % (hz / 10) == 0) trace.add(m.offset)
                }
                assertEquals(4.5 * pitch, m.offset)
                assertFalse(m.moving)
                trace
            }
            for (i in traces.first().indices) {
                val offsets = traces.map { it[i] }
                assertTrue(offsets.max() - offsets.min() < 0.035 * pitch)
            }
        }
    }

    @Test fun delayedFramesStayBoundedAndCatchUp() {
        val m = PromptMotion(pitch)
        m.aim(2 * pitch, 0)
        for (t in 1L..65L) {
            val before = m.offset
            m.frame(100 * t)
            assertTrue(m.offset - before in 0.0..0.085 * pitch)
        }
        assertEquals(m.target, m.offset)
        assertFalse(m.moving)
    }

    @Test fun obeysRateAndAccelerationLimitsEvenOnLargeSkips() {
        for (hz in listOf(60, 90, 120)) {
            val m = PromptMotion(pitch)
            var last = 0L
            m.aim(pitch * 6, 0)
            for (i in 1..hz * 6) {
                val now = (i * 1000.0 / hz).roundToLong()
                val dt = (now - last) / 1000.0
                val speed = m.speed / pitch
                val before = m.offset
                m.frame(now)
                val accel = (m.speed / pitch - speed) / dt
                assertTrue(m.speed / pitch <= 2.100001)
                assertTrue(accel in -5.00001..4.00001, "accel=$accel hz=$hz t=$now")
                assertTrue(m.offset - before in 0.0..(2.10001 * pitch * dt))
                last = now
            }
            assertFalse(m.moving)
        }
    }
}
