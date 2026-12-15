package fi.kameraprompti

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import fi.kameraprompti.core.Aligner
import fi.kameraprompti.core.PromptLayout
import fi.kameraprompti.core.PromptMotion
import fi.kameraprompti.core.Words
import kotlin.math.abs

/** Näyttää edellisen, nykyisen ja kolme seuraavaa riviä. */
class PromptView(
    context: Context,
    private val script: String,
    private val onTap: () -> Unit,
    private val onSwipe: (Int) -> Unit,
    private val onMotion: (String) -> Unit,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private var downX = 0f
    private var downY = 0f
    private var drawn: ((Long?) -> Unit)? = null

    private lateinit var rows: PromptLayout
    private lateinit var motion: PromptMotion
    private var listening = false
    private var scheduled = false
    private var lastSample = 0L
    private var previousDraw = 0L
    private var longestInterval = 0L
    private var scales = FloatArray(0)
    private val nextFrame = Runnable {
        scheduled = false
        if (motion.moving) invalidate()
    }

    var aligner: Aligner? = null
        private set

    init {
        setBackgroundColor(Color.argb(205, 14, 20, 32))
        contentDescription = "Prompteri. Napauta taukoa tai jatka, pyyhkäise vaihtaaksesi riviä."
        isClickable = true
    }

    fun refresh(onDrawn: ((Long?) -> Unit)? = null) {
        drawn?.invoke(null)
        drawn = onDrawn
        invalidate()
    }

    fun follow() {
        val reader = aligner ?: return
        motion.aim(rows.target(reader), SystemClock.uptimeMillis())
    }

    fun manualMove() {
        val reader = aligner ?: return
        motion.jump(rows.target(reader))
        refresh()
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
        if (paint.textSize != promptSize()) layoutScript()
    }

    private fun promptSize() = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 20f, resources.displayMetrics)

    private fun layoutScript() {
        if (width <= 0 || height <= 0) return
        cancelFrame()
        paint.textSize = promptSize()
        val available = width - 32 * density
        val next = Aligner(Words.wrap(script) { paint.measureText(it) <= available })
        scales = FloatArray(next.lines.size) { i ->
            val measured = paint.measureText(next.lines[i])
            if (measured > available) available / measured else 1f
        }
        aligner?.let(next::restoreAfterWrap)
        aligner = next
        rows = PromptLayout(height, paint.fontSpacing)
        motion = PromptMotion(rows.pitch)
        motion.jump(rows.target(next))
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
        canvas.translate(0f, -shift.toFloat())
        for (index in first..last) {
            val text = current.lines[index]
            val center = rows.center(index)
            val distance = (center - shift - rows.marker) / rows.pitch
            val emphasis = (1.0 - abs(distance)).coerceAtLeast(0.0)
            val alpha = if (distance < 0) 110 else 230
            paint.color = Color.argb(alpha, 200, 210, 230)
            paint.textScaleX = scales[index]
            val y = center.toFloat() - baseline
            canvas.drawText(text, 18 * density, y, paint)
            if (emphasis > 0) {
                paint.color = Color.argb((255 * emphasis).toInt(), 255, 255, 255)
                paint.isFakeBoldText = true
                canvas.drawText(text, 18 * density, y, paint)
                paint.isFakeBoldText = false
            }
            paint.textScaleX = 1f
        }
        canvas.restore()
        paint.color = Color.rgb(154, 228, 200)
        canvas.drawRect(7 * density, (rows.marker - rows.pitch * 0.3).toFloat(),
            10 * density, (rows.marker + rows.pitch * 0.3).toFloat(), paint)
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

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = event.x
            downY = event.y
        } else if (event.actionMasked == MotionEvent.ACTION_UP) {
            val x = event.x - downX
            val y = event.y - downY
            if (abs(x) > 38 * density && abs(x) > abs(y)) {
                onSwipe(if (x < 0) 1 else -1)
            } else if (abs(x) < 20 * density && abs(y) < 20 * density) {
                performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        onTap()
        return true
    }
}
