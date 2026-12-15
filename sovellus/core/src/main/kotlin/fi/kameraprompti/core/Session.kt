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
        active = false
        stopping = false
    }
}
