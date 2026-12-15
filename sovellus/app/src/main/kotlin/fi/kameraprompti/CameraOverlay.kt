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
    private val ctx: Context,
    private val camera: Boolean,
    private val script: String,
    motion: (String) -> Unit,
    pause: () -> Unit,
    private val step: (Int) -> Unit,
    private val record: (Boolean) -> Unit,
    flip: () -> Unit,
    private val close: () -> Unit,
    initialWord: Int = 0,
) : FrameLayout(ctx) {
    val settings = TextSettings(ctx)
    val prompt = PromptView(ctx, script, settings, motion).apply { this.initialWord = initialWord }
    private val wave = VoiceWave(ctx)
    val status = ctx.label("Valmistellaan…", 13, accent, true)
    private val video = ctx.label("Harjoittelu", 13, muted, true)
    private val timer = ctx.label("00:00", 14, Color.WHITE, true)
    val meter = ctx.label("Odotetaan ääntä…", 14, muted)
    val decoding = ctx.label("Odotetaan tunnistusta…", 14)
    val heard = ctx.label("Kuultu", 15)
    val details = ctx.label("", 14, muted)
    private val bar = View(ctx).apply {
        setBackgroundColor(accent)
        pivotX = 0f
        scaleX = 0f
    }
    private val previous = ctx.button("Edellinen") { step(-1) }
    private val next = ctx.button("Seuraava") { step(1) }
    private val navigation = ctx.row().apply {
        part(previous)
        part(next, gap = 8)
        visibility = INVISIBLE
    }
    private val pauseButton = ctx.button("Tekstitauko", surface, pause).apply {
        maxLines = 1
        setPadding(ctx.dp(3), 0, ctx.dp(3), 0)
        setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, android.util.TypedValue.COMPLEX_UNIT_DIP)
    }
    val recordButton = Shutter(ctx).apply {
        isEnabled = false
        setOnClickListener { record(true) }
    }
    private val resume = ctx.button("Jatka tästä", surface) { record(false) }
    private val reset = ctx.button("Palaa alkuun", surface) { step(RESET) }
    private val flipButton = ctx.button("Vaihda kamera", surface, flip)
    private val before = ctx.row().apply {
        part(reset, ctx.dp(48))
        if (camera) part(resume, ctx.dp(48), 6)
    }
    private val caption = ctx.label("Uusi otto", 13, Color.WHITE, true).apply { gravity = Gravity.CENTER }
    private val sizeButton = ctx.button("Aa", surface) { settings() }.apply {
        contentDescription = "Lukupaneeli"
        setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE)
        textSize = 20f
    }
    private val options = ctx.button("•••", surface) { menu() }.apply { contentDescription = "Lisävalikko" }
    private val footer = ctx.row().apply {
        if (camera) part(flipButton, ctx.dp(48))
        part(ctx.button("Mittarit", surface) { metrics() }, ctx.dp(48), if (camera) 6 else 0)
        part(ctx.button("Sulje", surface, close), ctx.dp(48), 6)
    }
    private val warning = ctx.label("", 14, 0xffffc476.toInt(), true).apply {
        gravity = Gravity.CENTER
        background = ctx.round(0xf0241b17.toInt(), 14)
        visibility = GONE
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val action = ctx.button("") {}.apply { visibility = GONE }
    private val result = ctx.label("", 14, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val watch = ctx.button("Katso video") {}
    private val outcome = ctx.column().apply {
        background = ctx.round(0xf5121721.toInt(), 18, 0x35ffffff)
        setPadding(ctx.dp(10), ctx.dp(6), ctx.dp(10), ctx.dp(6))
        item(result)
        item(ctx.row().apply {
            part(watch)
            part(ctx.button("Käsikirjoitus", surface, close), gap = 6)
        }, top = 6)
        visibility = GONE
    }
    private val top = ctx.column()
    private val head = ctx.column()
    private val bottom = ctx.column()
    private var ready = false
    private var paused = false
    private var pending = false
    private var saving = false
    private val busy get() = recordButton.recording || pending

    init {
        padForSystemBars(ctx.dp(10))
        for (v in listOf(status, video, timer, caption)) {
            v.maxLines = 1
            v.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_DIP)
        }
        top.apply {
            setPadding(0, ctx.dp(6), 0, ctx.dp(4))
            item(prompt)
            item(wave, ctx.dp(22))
            item(FrameLayout(ctx).apply {
                setBackgroundColor(control)
                addView(bar, MATCH_PARENT, MATCH_PARENT)
            }, ctx.dp(2))
            item(ctx.row().apply {
                setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
                part(status, ctx.dp(34))
                if (camera) {
                    video.gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    part(video, ctx.dp(34), 4)
                    timer.gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    addView(timer, ctx.dp(52), ctx.dp(34))
                }
            })
        }
        head.apply {
            item(this@CameraOverlay.top)
            item(ctx.row().apply {
                part(warning, ctx.dp(48))
                addView(action)
            }, top = 4)
        }
        addView(head, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
        bottom.apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.TRANSPARENT, 0xa0090b12.toInt(), 0xe5090b12.toInt()))
            item(outcome)
            item(FrameLayout(ctx).apply {
                addView(before, MATCH_PARENT, MATCH_PARENT)
                addView(navigation, MATCH_PARENT, MATCH_PARENT)
            }, ctx.dp(48), 8)
            item(ctx.row().apply {
                part(pauseButton, ctx.dp(52))
                if (camera) addView(recordButton, LinearLayout.LayoutParams(ctx.dp(72), ctx.dp(72)).apply {
                    marginStart = ctx.dp(10)
                    marginEnd = ctx.dp(10)
                })
                part(FrameLayout(ctx).apply {
                    addView(sizeButton, MATCH_PARENT, MATCH_PARENT)
                    addView(options, MATCH_PARENT, MATCH_PARENT)
                }, ctx.dp(52), if (camera) 0 else 8)
            }, top = 10)
            if (camera) item(caption, ctx.dp(24))
            item(footer, ctx.dp(48), 6)
        }
        addView(bottom, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.END))
        prompt.reflowed = ::progress
        appearance()
        controls()
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w) - paddingLeft - paddingRight
        val height = MeasureSpec.getSize(h) - paddingTop - paddingBottom
        val reading = settings.readingWidth(width, height)
        val side = reading < width
        val short = side && height < ctx.dp(340)
        if (short && outcome.parent === bottom) {
            bottom.removeView(outcome)
            head.item(outcome)
        } else if (!short && outcome.parent === head) {
            head.removeView(outcome)
            bottom.addView(outcome, 0)
        }
        head.layoutParams.width = reading
        bottom.layoutParams.width = if (side) width - reading - ctx.dp(10) else width
        val margin = min(settings.lift, if (height < ctx.dp(380)) 8 else 36)
        (head.layoutParams as LayoutParams).topMargin = ctx.dp(margin)
        val limit = height - ctx.dp(margin + 48 + (if (settings.wave) 22 else 0)) -
            (if (side) 0 else ctx.dp(220)) -
            (if ((!side || short) && outcome.visibility == VISIBLE) ctx.dp(108) else 0) -
            (if (warning.visibility == VISIBLE) ctx.dp(52) else 0)
        prompt.maxPanelHeight = maxOf(ctx.dp(76), limit)
        super.onMeasure(w, h)
    }

    private fun appearance() {
        top.background = ctx.round(settings.panelColor, 20, 0x32ffffff)
        wave.visibility = if (settings.wave) VISIBLE else GONE
        prompt.resize()
        requestLayout()
    }

    private fun settings() = settings.show(script, prompt.aligner?.position ?: 0, prompt, ::appearance)

    private fun metrics() {
        val views = listOf(meter, decoding, heard, details)
        ctx.sheet("Diagnostiikka") {
            for (v in views) item(v, top = 16)
        }.setOnDismissListener {
            for (v in views) (v.parent as? LinearLayout)?.removeView(v)
        }
    }

    private fun menu() {
        lateinit var dialog: android.app.Dialog
        dialog = ctx.sheet("Kuvaus") {
            item(ctx.button("Aa   ·   Lukupaneeli") { dialog.dismiss(); settings() }, top = 12)
            item(ctx.button("Mittarit") { dialog.dismiss(); metrics() }, top = 8)
            item(ctx.button("Sulje") { dialog.dismiss(); close() }, top = 8)
        }
    }

    fun level(rms: Float) { if (wave.visibility == VISIBLE) wave.sample(rms) }

    fun progress() {
        val a = prompt.aligner ?: return
        bar.scaleX = a.progress
        if (a.finished) status.text = "Teksti luettu"
        previous.isEnabled = a.line > 0
        next.isEnabled = a.line < a.lines.lastIndex
        reset.isEnabled = a.position > 0
        resume.isEnabled = ready && !a.finished && a.position > 0
        for (b in listOf(previous, next, reset, resume)) b.alpha = if (b.isEnabled) 1f else .52f
    }

    fun ready(value: Boolean) { ready = value; controls() }

    private fun controls() {
        recordButton.isEnabled = !saving && (busy || ready)
        recordButton.invalidate()
        pauseButton.isEnabled = !saving && !pending
        navigation.visibility = if (paused && !pending) VISIBLE else INVISIBLE
        before.visibility = if (paused || busy) INVISIBLE else VISIBLE
        footer.visibility = if (busy) INVISIBLE else VISIBLE
        options.visibility = if (busy) VISIBLE else GONE
        sizeButton.visibility = if (busy) GONE else VISIBLE
        outcome.visibility = if (!busy && result.text.isNotEmpty()) VISIBLE else GONE
        progress()
    }

    fun paused(value: Boolean) {
        paused = value
        pauseButton.text = if (value) "Jatka tekstiä" else "Tekstitauko"
        if (value) level(0f)
        controls()
    }

    fun prepareTake(newTake: Boolean) {
        paused(false)
        prompt.aligner?.let {
            if (newTake) it.startAt(0) else it.resetPartial()
        }
        prompt.manualMove()
        progress()
    }

    fun countdown(seconds: Int) {
        pending = seconds > 0
        video.text = if (pending) "Alkaa · $seconds s" else "Harjoittelu"
        caption.text = if (pending) "Peruuta · $seconds" else "Uusi otto"
        recordButton.contentDescription = if (pending) "Peruuta" else "Uusi otto"
        controls()
    }

    fun recording(value: Boolean, stopping: Boolean = false) {
        pending = false
        saving = stopping
        recordButton.recording = value
        video.text = when {
            stopping -> "Viimeistellään"
            value -> "Käynnistyy"
            else -> "Harjoittelu"
        }
        caption.text = when {
            stopping -> "Tallennetaan…"
            value -> "Lopeta"
            else -> "Uusi otto"
        }
        video.setTextColor(muted)
        if (!value) timer.text = "00:00"
        controls()
    }

    fun confirmed() {
        if (!saving) {
            video.text = "●  Tallentaa"
            video.setTextColor(red)
        }
    }

    fun elapsed(ms: Long) {
        val time = durationText(ms)
        if (timer.text.toString() != time) timer.text = time
    }

    fun signal(message: String) {
        if (action.visibility != VISIBLE) notice(message)
    }

    fun notice(message: String = "", title: String = "", click: () -> Unit = {}) {
        if (warning.text == message && action.text == title) return
        warning.text = message
        warning.visibility = if (message.isBlank()) GONE else VISIBLE
        action.text = title
        action.visibility = if (title.isBlank()) GONE else VISIBLE
        action.setOnClickListener { click() }
    }

    fun saved(message: String, play: (() -> Unit)?) {
        result.text = if (play == null) message else "$message\nMovies/Kameraprompti"
        watch.visibility = if (play == null) GONE else VISIBLE
        watch.setOnClickListener { play?.invoke() }
        controls()
    }

    companion object { const val RESET = Int.MIN_VALUE }
}

fun durationText(ms: Long) = "%02d:%02d".format(ms / 60000, ms / 1000 % 60)

class Shutter(ctx: Context) : View(ctx) {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    var recording = false
        set(value) {
            field = value
            contentDescription = if (value) "Lopeta tallennus" else "Uusi otto"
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
                val y = height * (.5 + .38 * amplitude * sin(PI * x).pow(3) * wave)
                if (i == 0) path.moveTo(0f, y.toFloat()) else path.lineTo((x * width).toFloat(), y.toFloat())
            }
            brush.alpha = 230 - layer * 50
            canvas.drawPath(path, brush)
        }
        if (amplitude > 0f && isAttachedToWindow) postInvalidateOnAnimation()
    }
}
