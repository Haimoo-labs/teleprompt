package fi.kameraprompti.core

import kotlin.math.exp
import kotlin.math.min

/** Drawing and tracking use the same measured row pitch, in pixels. */
class PromptLayout(height: Int, fontSpacing: Float) {
    val pitch = maxOf(height / 5.0, fontSpacing.toDouble())
    val marker = height * 0.3
    fun center(line: Int) = marker + line * pitch

    // The line starts slightly below the mark and crosses it as the words are read.
    // Use the same travel per word across a wrap, with a shorter lead-in at the top.
    fun target(reader: Aligner): Double {
        val fraction = reader.lineProgress
        val lead = if (reader.line == 0) 0.6 * fraction else fraction - 0.4
        return min(center(reader.lines.lastIndex.coerceAtLeast(0)), center(reader.line) + pitch * lead) - marker
    }
}

/** One critically damped movement towards the latest confirmed position. Times are monotonic ms. */
class PromptMotion(private val pitch: Double) {
    var offset = 0.0
        private set
    var target = 0.0
        private set
    var speed = 0.0
        private set
    private var lastFrame = 0L
    private var lastHit: Long? = null
    private var response = 9.0
    private var paused = false
    val moving get() = !paused && offset < target

    fun jump(pixels: Double) {
        offset = pixels
        target = pixels
        speed = 0.0
        lastHit = null
        response = 9.0
    }

    fun pause() {
        paused = true
        speed = 0.0
        lastHit = null
        response = 9.0
    }

    fun resume(now: Long) {
        paused = false
        lastFrame = now
    }

    fun aim(pixels: Double, now: Long) {
        if (paused || pixels <= target) return
        if (!moving) lastFrame = now
        val elapsed = now - (lastHit ?: now)
        if (elapsed > 0) {
            val rowsPerSecond = (pixels - target) * 1000 / (pitch * elapsed)
            response = 0.6 * response + 0.4 * (7.0 + 2.5 * rowsPerSecond).coerceAtMost(14.0)
        }
        target = pixels
        lastHit = now
    }

    fun frame(now: Long) {
        if (!moving || now <= lastFrame) return
        // A stalled display must not consume the entire remaining distance in a single frame.
        val dt = (now - lastFrame).coerceAtMost(40L) / 1000.0
        lastFrame = now
        val gap = target - offset
        val decay = exp(-response * dt)
        val slope = response * gap - speed
        val step = gap - (gap + slope * dt) * decay
        val limit = 5.0 * pitch
        offset += step.coerceIn(0.0, min(gap, limit * dt))
        speed = ((speed + response * slope * dt) * decay).coerceIn(0.0, limit)
        if (target - offset < 0.25) {
            offset = target
            speed = 0.0
        }
    }
}
