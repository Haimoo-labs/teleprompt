package fi.kameraprompti

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import fi.kameraprompti.core.Aligner
import fi.kameraprompti.core.PromptLayout
import fi.kameraprompti.core.PromptMotion
import fi.kameraprompti.core.Words

/** Reading area near the lens. Playback controls live outside this non-interactive surface. */
class PromptView(
    context: Context,
    private val script: String,
    private val textSettings: TextSettings,
    private val onMotion: (String) -> Unit,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private var drawn: ((Long?) -> Unit)? = null

    private lateinit var rows: PromptLayout
    private lateinit var motion: PromptMotion
    private var listening = false
    private var scheduled = false
    private var lastSample = 0L
    private var previousDraw = 0L
    private var longestInterval = 0L
    private var display = emptyList<Words.Row>()
    private var left = 0f
    private var lastPage = 0.0
    var initialWord = 0
    var maxPanelHeight = Int.MAX_VALUE
    var reflowed: () -> Unit = {}
    private val rowCount get() = textSettings.rows
    private val nextFrame = Runnable {
        scheduled = false
        if (motion.moving) invalidate()
    }

    var aligner: Aligner? = null
        private set

    init {
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        contentDescription = "Käsikirjoitus"
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val prior = paint.textSize
        paint.textSize = promptSize()
        val h = (rowCount * maxOf(paint.fontSpacing * 1.18f, paint.textSize * 1.43f)).toInt()
        paint.textSize = prior
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(minOf(h, maxPanelHeight), heightMeasureSpec))
    }

    fun resize() {
        requestLayout()
        layoutScript()
    }

    fun refresh(onDrawn: ((Long?) -> Unit)? = null) {
        drawn?.invoke(null)
        drawn = onDrawn
        invalidate()
    }

    fun follow() {
        val reader = aligner ?: return
        motion.aim(minOf(rows.target(reader), lastPage), SystemClock.uptimeMillis())
    }

    fun manualMove() {
        val reader = aligner ?: return
        jumpTo(reader)
        refresh()
    }

    private fun jumpTo(reader: Aligner) {
        // Manual starts can place even the final paragraph at the lens.
        val start = rows.pitch * reader.line
        lastPage = maxOf(start, rows.pitch * (display.size - rowCount))
        motion.jump(start)
    }

    fun setListening(active: Boolean) {
        listening = active
        if (active) {
            if (aligner != null) {
                motion.resume(SystemClock.uptimeMillis())
                if (motion.moving) invalidate()
            }
        } else {
            cancelFrame()
            if (aligner != null) motion.pause()
            drawn?.invoke(null)
            drawn = null
        }
    }

    private fun cancelFrame() {
        if (scheduled) removeCallbacks(nextFrame)
        scheduled = false
        previousDraw = 0L
        longestInterval = 0L
    }

    override fun onDetachedFromWindow() {
        setListening(false)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) = layoutScript()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (paint.textSize != promptSize()) resize()
    }

    private fun promptSize() = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, textSettings.size.toFloat(), resources.displayMetrics)

    private fun layoutScript() {
        if (width <= 0 || height <= 0) return
        cancelFrame()
        paint.textSize = promptSize()
        val pitch = height.toFloat() / rowCount
        if (paint.fontSpacing > pitch * .88f) paint.textSize *= pitch * .88f / paint.fontSpacing
        val span = width * textSettings.width / 100f
        left = (width - span) * textSettings.center / 100f
        display = Words.rows(script) { paint.measureText(it) <= span - 32 * density }
        val next = Aligner(display.map { it.spoken })
        val previous = aligner
        if (previous != null) next.restoreAfterWrap(previous) else next.startAt(initialWord)
        aligner = next
        rows = PromptLayout(height, paint.fontSpacing, rowCount)
        motion = PromptMotion(rows.pitch)
        jumpTo(next)
        reflowed()
        if (!listening) motion.pause()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val current = aligner ?: return
        val moving = motion.moving
        val now = drawingTime
        motion.frame(now)
        val shift = motion.offset
        val first = maxOf(0, ((shift - rows.marker) / rows.pitch).toInt())
        val last = minOf(current.lines.lastIndex, first + (height / rows.pitch).toInt() + 2)
        val baseline = (paint.ascent() + paint.descent()) / 2
        canvas.save()
        canvas.translate(left, -shift.toFloat())
        for (index in first..last) {
            val text = display[index].display
            val center = rows.center(index)
            val distance = (center - shift - rows.marker) / rows.pitch
            // Fade out the previous line before it clips at the top of the panel.
            val alpha = when {
                distance < -0.35 -> (255 * (distance + 0.65) / 0.30).coerceIn(0.0, 255.0)
                distance <= 0.45 || (shift == lastPage && index == current.line) -> 255.0
                else -> (255 - (distance - 0.45) * 53).coerceAtLeast(106.0)
            }
            paint.color = Color.argb(alpha.toInt(), 255, 255, 255)
            canvas.drawText(text, 18 * density, center.toFloat() - baseline, paint)
        }
        canvas.restore()
        paint.color = Color.rgb(154, 228, 200)
        canvas.drawRect(left + 7 * density, (rows.marker - rows.pitch * 0.3).toFloat(),
            left + 10 * density, (rows.marker + rows.pitch * 0.3).toFloat(), paint)
        drawn?.let {
            drawn = null
            it(SystemClock.elapsedRealtime())
        }
        // Sample only while scrolling. Idle time between utterances is not a missed frame.
        if (moving && previousDraw != 0L) longestInterval = maxOf(longestInterval, now - previousDraw)
        previousDraw = if (motion.moving) now else 0L
        if (moving && (!motion.moving || now - lastSample >= 100)) {
            lastSample = now
            onMotion("sana=${current.position} sijainti_px=${shift.toFloat()} tavoite_px=${motion.target.toFloat()} " +
                "rivivali_px=${rows.pitch.toFloat()} nopeus_px_s=${motion.speed.toFloat()} pisin_piirtovali_ms=$longestInterval")
            longestInterval = 0L
        }
        if (motion.moving && !scheduled && isAttachedToWindow) {
            scheduled = true
            postOnAnimation(nextFrame)
        }
    }
}
