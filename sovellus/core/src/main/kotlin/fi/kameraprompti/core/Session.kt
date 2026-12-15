package fi.kameraprompti.core

/** Relate every event to one wall-clock origin, independent of UI scheduling or clock changes. */
class SessionClock(private val wall: Long, private val origin: Long) {
    fun unix(elapsed: Long) = wall + (elapsed - origin)
}

/** A scheduled check can run after a worker completed or the listener was replaced. */
class DecodeTimer(val start: Long, private val limit: Long) {
    @Volatile private var done = false
    fun finish() { done = true }
    fun overdue(now: Long, sameSession: Boolean) = sameSession && !done && now - start >= limit
}

/** CameraX keeps the recording until Finalize. Text pause never changes this state. */
class CaptureSession {
    var confirmed = false
        private set

    fun started() { confirmed = active && !stopping }

    var active = false
        private set
    var stopping = false
        private set
    var closing = false
        private set

    fun begin() {
        check(!active)
        active = true
        closing = false
    }

    fun stop(close: Boolean = false): Boolean {
        closing = closing || close
        if (!active || stopping) return false
        stopping = true
        return true
    }

    fun finalized() {
        confirmed = false
        active = false
        stopping = false
    }
}

fun videoOutcome(duration: Long?, video: Boolean, audio: Boolean, partial: Boolean, audioFault: Boolean): String =
    when {
        duration == null -> "Videota ei voitu tarkistaa"
        duration <= 0 -> "Tallenne on tyhjä"
        !video -> "Kuvaraita puuttuu"
        !audio -> "Ääniraita puuttuu"
        audioFault -> "Tarkista ääni"
        partial -> "Tarkista loppu"
        else -> "Tallennettu"
    }.let { if (partial) "Osittainen video · $it" else it }

fun audioWarning(silenced: Boolean, failed: Boolean) = when {
    silenced -> "Mikrofoni on mykistetty"
    failed -> "Ääniraita ei toimi"
    else -> ""
}
