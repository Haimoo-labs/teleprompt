package fi.kameraprompti.core

import kotlin.math.sqrt
import kotlin.math.min

/** Drawing and tracking use the same measured row pitch, in pixels. */
class PromptLayout(height: Int, fontSpacing: Float) {
    val pitch = maxOf(height / 4.0, fontSpacing.toDouble())
    val marker = pitch * 0.60
    fun center(line: Int) = marker + line * pitch

    // The line starts slightly below the mark and crosses it as the words are read.
    // Use the same travel per word across a wrap, with a shorter lead-in at the top.
    fun target(reader: Aligner): Double {
        val fraction = reader.lineProgress
        val lead = if (reader.line == 0) 0.6 * fraction else fraction - 0.4
        return pitch * min(reader.lines.lastIndex.coerceAtLeast(0).toDouble(), reader.line + lead)
    }
}

/** Display velocity is separate from ASR. Public distances are pixels, limits are in rows. */
class PromptMotion(private val pitch: Double) {
    var offset = 0.0
        private set
    var target = 0.0
        private set
    var speed = 0.0
        private set
    private var lastFrame = 0L
    private var lastHit: Long? = null
    private var cadence = 0.0
    private var paused = false
    val moving get() = !paused && offset < target

    fun jump(pixels: Double) {
        offset = pixels
        target = pixels
        resetVelocity()
    }

    private fun resetVelocity() {
        speed = 0.0
        lastHit = null
        cadence = 0.0
    }

    fun pause() {
        paused = true
        resetVelocity()
    }

    fun resume(now: Long) {
        paused = false
        if (offset < target) lastHit = now
        lastFrame = now
    }

    fun aim(pixels: Double, now: Long) {
        if (paused || pixels <= target) return
        if (!moving) lastFrame = now
        val elapsed = now - (lastHit ?: now)
        if (elapsed in 1..1400) {
            val rate = ((pixels - target) * 1000 / (pitch * elapsed)).coerceAtMost(MAX_RATE)
            cadence += (rate - cadence) * if (cadence == 0.0) 1.0 else 0.25
        } else if (elapsed > 1400) cadence = 0.0
        target = pixels
        lastHit = now
    }

    fun frame(now: Long) {
        if (!moving || now <= lastFrame) return
        val dt = (now - lastFrame).coerceAtMost(40L) / 1000.0
        lastFrame = now
        val gap = (target - offset) / pitch
        val v = speed / pitch
        // Leave some confirmed distance between hits. Close it smoothly when speech stops.
        val quiet = now - (lastHit ?: lastFrame) > 680
        val desired = if (quiet && gap < 0.5 && v > 0.0) {
            min(v, gap * 4 + 0.02)
        } else min(3.0 * gap, 1.9 * gap + 0.40 * cadence)
        // Reserve braking distance for the next frame, including this frame's trapezoidal step.
        val half = BRAKE * dt / 2
        val safe = sqrt((half * half + 2 * BRAKE * gap - BRAKE * dt * v).coerceAtLeast(0.0)) - half
        val next = minOf(MAX_RATE, desired, safe).coerceIn(maxOf(0.0, v - BRAKE * dt), v + ACCEL * dt)
        offset = min(target, offset + (v + next) * 0.5 * dt * pitch)
        speed = next * pitch
        if (target - offset < 0.01 && next <= BRAKE * dt) {
            offset = target
            speed = 0.0
        }
    }

    companion object {
        const val MAX_RATE = 2.1
        const val ACCEL = 4.0
        const val BRAKE = 5.0
    }
}
