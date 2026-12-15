package fi.kameraprompti.core

import kotlin.math.sqrt
import kotlin.math.min

/** Drawing and tracking use the same measured row pitch, in pixels. */
class PromptLayout @JvmOverloads constructor(height: Int, fontSpacing: Float, rows: Int = 4) {
    val pitch = maxOf(height.toDouble() / rows, fontSpacing.toDouble())
    val marker = pitch * 0.60
    fun center(line: Int) = marker + line * pitch

    // The line starts slightly below the mark and crosses it as the words are read.
    // Use the same travel per word across a wrap, with a shorter lead-in at the top.
    fun target(reader: Aligner): Double {
        val fraction = reader.lineProgress
        // Keep the last unread word clear of the upper fade, even on a short row.
        val lead = when {
            reader.line == 0 -> fraction * (if (reader.lineWords <= 2) 0.4 else 0.6)
            reader.lineWords <= 2 -> fraction * 0.8 - 0.4
            else -> fraction - 0.4
        }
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
    private val hits = ArrayDeque<Pair<Long, Double>>()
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
        hits.clear()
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
        // Average over several confirmed hits. A burst of words is not a new reading speed.
        if (now - (lastHit ?: now) > 1600) hits.clear()
        hits.addLast(now to pixels)
        while (hits.size > 6 || now - hits.first().first > 2800) hits.removeFirst()
        val (start, origin) = hits.first()
        cadence = ((pixels - origin) * 1000 / (pitch * maxOf(600, now - start))).coerceAtMost(MAX_RATE)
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
        val silence = (now - (lastHit ?: lastFrame)) / 1000.0
        val desired = if (silence > 0.8 && gap < 0.2 && v > 0.0) {
            // Ease the final fifth of a row to rest within a two-second pause.
            min(v, 2.6 * gap / maxOf(0.04, 1.95 - silence))
        } else {
            val cruise = 0.80 + 0.32 * cadence + 0.42 * gap
            minOf(3.4 * gap, 2.2 * gap + 0.4 * cadence, cruise + maxOf(0.0, gap - 1.2))
        }
        // Reserve braking distance for the next frame, including this frame's trapezoidal step.
        val half = BRAKE * dt / 2
        val safe = sqrt((half * half + 2 * BRAKE * gap - BRAKE * dt * v).coerceAtLeast(0.0)) - half
        val drive = min(ACCEL, 2.7 + 0.3 * cadence + maxOf(0.0, gap - 1.2) * 3)
        val next = minOf(MAX_RATE, desired, safe).coerceIn(maxOf(0.0, v - BRAKE * dt), v + drive * dt)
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
