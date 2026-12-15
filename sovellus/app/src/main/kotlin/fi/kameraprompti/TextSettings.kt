package fi.kameraprompti

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch

class TextSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences(MainActivity.PREFERENCES, Context.MODE_PRIVATE)
    val size get() = prefs.getInt("koko", 21).coerceIn(16, 32)
    val width get() = prefs.getInt("leveys", 100)
    val center get() = prefs.getInt("keskikohta", 50)
    val rows get() = prefs.getInt("rivit", 4)
    val lift get() = prefs.getInt("yläreuna", 0)
    val delay get() = prefs.getInt("lähtö", 0)
    val wave get() = prefs.getBoolean("aalto", true)
    val panelColor get() = Color.argb(prefs.getInt("peitto", 86) * 255 / 100, 12, 16, 24)

    fun show(script: String, word: Int, live: PromptView? = null, apply: () -> Unit = {}) = with(context) {
        val sample = PromptView(context, script, this@TextSettings) {}.apply { initialWord = word }
        val host = (context as Activity).findViewById<View>(android.R.id.content)
        val available = live?.width ?: readingWidth(host.width - dp(20), host.height - dp(20))
        sheet("Lukupaneeli") {
            setPadding(0, dp(12), 0, dp(24))
            (getChildAt(0) as LinearLayout).setPadding(dp(18), 0, dp(18), 0)
            addView(sample, LinearLayout.LayoutParams(available, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
                gravity = Gravity.CENTER_HORIZONTAL
            })
            val controls = column().apply { setPadding(dp(18), dp(12), dp(18), 0) }
            item(controls)
            val value = label("", 16, accent, true).apply { gravity = Gravity.CENTER }
            fun update() {
                value.text = "$size sp"
                sample.setBackgroundColor(panelColor)
                sample.resize()
                apply()
            }
            fun set(key: String, number: Int) {
                prefs.edit().putInt(key, number).apply()
                update()
            }
            controls.item(row().apply {
                part(button("A−") { set("koko", maxOf(16, size - 1)) }.apply { contentDescription = "Pienennä tekstiä" })
                part(value)
                part(button("A+") { set("koko", minOf(32, size + 1)) }.apply { contentDescription = "Suurenna tekstiä" })
            })
            val reset = mutableListOf<() -> Unit>()
            fun slider(title: String, key: String, range: IntRange, current: () -> Int) {
                val caption = label("", 14, muted)
                controls.item(caption, top = 10)
                val bar = SeekBar(context).apply {
                    contentDescription = title
                    min = range.first
                    max = range.last
                    progressTintList = android.content.res.ColorStateList.valueOf(accent)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(view: SeekBar, progress: Int, user: Boolean) {
                            caption.text = "$title   ·   $progress" + if (key == "yläreuna") " dp" else " %"
                            if (user) set(key, progress)
                        }
                        override fun onStartTrackingTouch(view: SeekBar) {}
                        override fun onStopTrackingTouch(view: SeekBar) {}
                    })
                }
                controls.item(bar, dp(48))
                reset += {
                    bar.progress = current()
                    caption.text = "$title   ·   " + current() + if (key == "yläreuna") " dp" else " %"
                }
            }
            slider("Tekstin leveys", "leveys", 55..100) { this@TextSettings.width }
            slider("Sijainti vasemmalta", "keskikohta", 0..100) { center }
            slider("Etäisyys yläreunasta", "yläreuna", 0..36) { lift }
            slider("Taustan peittävyys", "peitto", 45..100) { prefs.getInt("peitto", 86) }
            fun options(key: String, choices: Map<Int, String>, current: () -> Int) {
                controls.item(row().apply {
                    for ((n, title) in choices) {
                        val b = button(title) {
                            set(key, n)
                            reset.forEach { it() }
                        }
                        part(b, dp(48), if (childCount == 0) 0 else 6)
                        reset += { b.mark(n == current()) }
                    }
                }, top = 8)
            }
            options("rivit", mapOf(3 to "3 riviä", 4 to "4 riviä")) { rows }
            controls.item(label("Lähtölaskenta", 14, muted), top = 16)
            options("lähtö", mapOf(0 to "Heti", 3 to "3 s", 5 to "5 s")) { delay }
            val toggle = Switch(context).apply {
                text = "Näytä ääniaalto"
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean("aalto", checked).apply()
                    update()
                }
            }
            reset += { toggle.isChecked = wave }
            controls.item(toggle, dp(52), 8)
            controls.item(button("Palauta oletukset") {
                val edit = prefs.edit()
                for (key in listOf("koko","leveys","keskikohta","yläreuna","peitto","rivit","lähtö","aalto")) edit.remove(key)
                edit.apply()
                reset.forEach { it() }
                update()
            }, top = 8)
            reset.forEach { it() }
            update()
        }
    }

    fun readingWidth(w: Int, h: Int) = if (w > h && w >= context.dp(540)) w - context.dp(282) else w
}

fun android.widget.Button.mark(selected: Boolean) {
    isSelected = selected
    background = context.round(if (selected) 0xff193733.toInt() else control, 14, if (selected) accent else 0)
    setTextColor(if (selected) accent else muted)
}
