package fi.kameraprompti.core

import kotlin.test.*

class SessionTest {
    @Test fun delayedCallbackCannotReportFinishedRecognition() {
        val clock = SessionClock(1200000, 9000)
        val t = DecodeTimer(9020, 600)
        assertFalse(t.overdue(9619, true))
        assertTrue(t.overdue(9620, true))
        assertFalse(t.overdue(9621, false))
        t.finish()
        assertFalse(t.overdue(12000, true))
        assertEquals(1200020L, clock.unix(t.start))
    }

    @Test fun backgroundAndCloseRequestStopOnceAndWaitForFinalize() {
        val c = CaptureSession()
        c.begin()
        val m = PromptMotion(100.0)
        m.pause()
        assertTrue(c.active && !c.stopping)
        m.resume(900)
        assertTrue(c.stop())
        assertFalse(c.stop(close = true))
        assertTrue(c.active && c.closing)
        assertFailsWith<IllegalStateException> { c.begin() }
        c.finalized()
        assertFalse(c.active)
        c.begin()
        assertFalse(c.closing)
    }
}

class TakeTest {
    @Test fun startAcknowledgedOnlyBeforeStop() {
        val session = CaptureSession()
        repeat(3) {
            session.begin()
            assertFalse(session.confirmed)
            session.started()
            assertTrue(session.confirmed)
            session.stop()
            session.finalized()
            assertFalse(session.confirmed)
        }
        session.begin()
        session.stop()
        session.started()
        assertFalse(session.confirmed)
    }

    @Test fun silenceIsNotAMicrophoneFaultAndTracksAreCheckedSeparately() {
        assertEquals("", audioWarning(false, false))
        assertEquals("Mikrofoni on mykistetty", audioWarning(true, true))
        assertEquals("Ääniraita ei toimi", audioWarning(false, true))
        assertEquals("Tallennettu", videoOutcome(3000, true, true, false, false))
        assertEquals("Ääniraita puuttuu", videoOutcome(3000, true, false, false, false))
        assertEquals("Kuvaraita puuttuu", videoOutcome(3000, false, true, false, false))
        assertTrue(videoOutcome(3000, true, true, true, false).contains("Osittainen"))
        assertTrue(videoOutcome(null, true, true, false, false).contains("tarkistaa"))
        assertTrue(videoOutcome(3000, true, true, false, true).contains("ääni"))
    }
}
