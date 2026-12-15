package fi.kameraprompti

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import kotlin.math.*

/** Only part of the window. CameraX gets the unmodified camera and audio streams. */
class CameraOverlay(
    ctx: Context,
    camera: Boolean,
    script: String,
    motion: (String) -> Unit,
    pause: () -> Unit,
    step: (Int) -> Unit,
    record: () -> Unit,
    flip: () -> Unit,
    close: () -> Unit,
) : FrameLayout(ctx) {
    private val settings = TextSettings(ctx)
    val prompt = PromptView(ctx, script, settings, motion)
    private val wave = VoiceWave(ctx)
    val status = ctx.label("Valmistellaan…", 14, accent, true)
    private val timer = ctx.label("00:00", 16, Color.WHITE, true)
    val meter = ctx.label("Odotetaan ääntä…", 14, muted)
    val decoding = ctx.label("Odotetaan tunnistusta…", 14)
    val heard = ctx.label("Kuultu", 15)
    private val bar = View(ctx).apply {
        setBackgroundColor(accent)
        pivotX = 0f
        scaleX = 0f
    }
    private val navigation = ctx.row().apply {
        part(ctx.button("Edellinen") { step(-1) })
        part(ctx.button("Seuraava") { step(1) }, gap = 10)
        visibility = GONE
    }
    private val pauseButton = ctx.button("Tauko", surface, pause)
    val recordButton = Shutter(ctx).apply {
        isEnabled = false
        setOnClickListener { record() }
    }
    private val flipButton = ctx.button("Vaihda kamera", surface, flip)
    private val sizeButton = ctx.button("Aa", surface) { settings.show { prompt.resize() } }.apply {
        textSize = 21f
        contentDescription = "Tekstin koko"
    }

    init {
        padForSystemBars(ctx.dp(10))
        val top = ctx.column().apply {
            background = ctx.round(0xe510121c.toInt(), 22, 0x36ffffff)
            setPadding(0, ctx.dp(6), 0, ctx.dp(10))
            item(prompt)
            item(wave, ctx.dp(34))
            item(FrameLayout(ctx).apply {
                setBackgroundColor(control)
                addView(bar, MATCH_PARENT, MATCH_PARENT)
            }, ctx.dp(2))
            item(ctx.row().apply {
                setPadding(ctx.dp(16), ctx.dp(9), ctx.dp(16), 0)
                status.maxLines = 2
                part(status)
                if (camera) addView(timer)
            })
        }
        addView(top, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
        val bottom = ctx.column().apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.TRANSPARENT, 0xb0090b12.toInt(), 0xee090b12.toInt()))
            setPadding(ctx.dp(4), ctx.dp(16), ctx.dp(4), ctx.dp(4))
            item(navigation)
            item(ctx.row().apply {
                part(pauseButton, ctx.dp(54))
                if (camera) addView(recordButton, LinearLayout.LayoutParams(ctx.dp(82), ctx.dp(82)).apply {
                    marginStart = ctx.dp(15)
                    marginEnd = ctx.dp(15)
                })
                part(sizeButton, ctx.dp(54), if (camera) 0 else 10)
            }, top = 12)
            item(ctx.row().apply {
                part(ctx.button("Sulje", surface, close), ctx.dp(48))
                if (camera) {
                    flipButton.textSize = 13f
                    part(flipButton, ctx.dp(48), 6)
                }
                part(ctx.button("Mittarit", surface) {
                    ctx.sheet("Diagnostiikka") {
                        item(meter, top = 16)
                        item(decoding, top = 16)
                        item(heard, top = 16)
                    }.setOnDismissListener {
                        for (v in listOf(meter, decoding, heard)) (v.parent as? LinearLayout)?.removeView(v)
                    }
                }, ctx.dp(48), 6)
            }, top = 12)
        }
        addView(bottom, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
    }

    fun level(rms: Float) = wave.sample(rms)
    fun progress() { bar.scaleX = prompt.aligner?.progress ?: 0f }

    fun paused(value: Boolean) {
        navigation.visibility = if (value) VISIBLE else GONE
        pauseButton.text = if (value) "Jatka" else "Tauko"
        if (value) level(0f)
    }

    fun recording(value: Boolean, stopping: Boolean = false) {
        recordButton.recording = value
        recordButton.isEnabled = !stopping
        flipButton.visibility = if (value) INVISIBLE else VISIBLE
        timer.setTextColor(if (value) red else Color.WHITE)
        if (!value) timer.text = "00:00"
    }

    fun elapsed(ms: Long) {
        val seconds = ms / 1000
        val time = "%02d:%02d".format(seconds / 60, seconds % 60)
        if (timer.text.toString() != time) timer.text = time
    }
}

class Shutter(ctx: Context) : View(ctx) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    var recording = false
        set(value) {
            field = value
            contentDescription = if (value) "Lopeta tallennus" else "Tallenna video"
            invalidate()
        }

    init {
        recording = false
        isClickable = true
        isFocusable = true
    }

    override fun onDraw(canvas: Canvas) {
        val r = width / 2f
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = r * 0.07f
        brush.color = if (isEnabled) Color.WHITE else muted
        canvas.drawCircle(r, r, r * 0.94f, brush)
        brush.style = Paint.Style.FILL
        brush.color = if (isEnabled) red else control
        if (recording) canvas.drawRoundRect(r * .56f, r * .56f, r * 1.44f, r * 1.44f, r * .16f, r * .16f, brush)
        else canvas.drawCircle(r, r, r * .8f, brush)
    }
}

/** Smooth the actual pre-gain microphone RMS, including decay when packets stop. */
private class VoiceWave(ctx: Context) : View(ctx) {
    private var input = 0f
    private var amplitude = 0f
    private var received = 0L
    private var previous = 0L
    private val path = Path()
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = resources.displayMetrics.density * 1.45f
    }
    fun sample(rms: Float) {
        input = ((sqrt(rms) - .035f) * 3.8f).coerceIn(0f, 1f)
        received = SystemClock.uptimeMillis()
        if (input > 0f || amplitude > 0f) postInvalidateOnAnimation()
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        brush.shader = LinearGradient(0f, 0f, w.toFloat(), 0f, intArrayOf(
            0x0098f5de, accent, 0xff72ceff.toInt(), 0xffb594ff.toInt(), 0xffff91c7.toInt(), 0x00ff91c7
        ), null, Shader.TileMode.CLAMP)
    }
    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = (now - previous).coerceIn(1, 50)
        previous = now
        val target = if (now - received > 140) 0f else input
        amplitude += (target - amplitude) * (1f - exp(-dt / if (target > amplitude) 45f else 155f))
        if (amplitude < .003f && target == 0f) amplitude = 0f
        val phase = now % 6000 * PI / 600
        for (layer in 0..3) {
            path.rewind()
            for (i in 0..96) {
                val x = i / 96.0
                val wave = sin(PI * (4 + layer) * x + phase + layer) * .68 +
                    sin(PI * 9 * x - phase + layer) * .32
                val y = height * (.5 + .45 * amplitude * sin(PI * x) * wave)
                if (i == 0) path.moveTo(0f, y.toFloat()) else path.lineTo((x * width).toFloat(), y.toFloat())
            }
            brush.alpha = 230 - layer * 50
            canvas.drawPath(path, brush)
        }
        if (amplitude > 0f && isAttachedToWindow) postInvalidateOnAnimation()
    }
}
