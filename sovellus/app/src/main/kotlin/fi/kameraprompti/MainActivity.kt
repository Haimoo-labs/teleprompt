package fi.kameraprompti

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.core.widget.doOnTextChanged
import fi.kameraprompti.core.Language
import fi.kameraprompti.core.Words
import kotlin.math.roundToLong

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences(PREFERENCES, MODE_PRIVATE) }
    private val drafts by lazy { Drafts(prefs) }
    private val draft get() = drafts.current
    private val settings by lazy { TextSettings(this) }
    private val count by lazy { label("", 13, muted) }
    private val choices by lazy { row() }
    private val start by lazy { button("Aloita kappaleesta", surface) { mark() } }
    private val name by lazy { label("", 21, strong = true) }
    private val undo by lazy { button("Kumoa", surface) { drafts.restore(); display() } }
    private lateinit var input: EditText
    private val persist = Runnable { drafts.save() }
    private var rate = 135

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rate = prefs.getInt("tahti", 135)
        val panel = column().apply {
            setBackgroundColor(ink)
            padForSystemBars(dp(18))
        }
        panel.item(row().apply {
            part(label("Kameraprompti", 21, strong = true).apply {
                setCompoundDrawablesWithIntrinsicBounds(R.drawable.prompt, 0, 0, 0)
                compoundDrawablePadding = dp(6)
            })
            addView(button("Asetukset", surface) { configure() })
        })
        panel.item(row().apply {
            part(name.apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            addView(undo)
            addView(button("Luonnokset", control) { library() })
        }, top = 18)
        panel.item(count, top = 6)
        input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = round(surface, 20, control)
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(17), dp(14), dp(17), dp(16))
            minHeight = dp(176)
            maxLines = 12
            setTextColor(Color.WHITE)
            textSize = prefs.getInt("editorikoko", 18).toFloat()
            setLineSpacing(0f, 1.18f)
            isVerticalScrollBarEnabled = true
            setHintTextColor(muted)
            hint = "Kirjoita tai liitä käsikirjoitus"
            doOnTextChanged { text, first, before, _ ->
                drafts.replace(text.toString(), first == 0 && before >= draft.script.length)
                refresh()
                removeCallbacks(persist)
                postDelayed(persist, 400)
            }
            setOnTouchListener { v, e ->
                if (v.canScrollVertically(1) || v.canScrollVertically(-1))
                    v.parent.requestDisallowInterceptTouchEvent(e.actionMasked != android.view.MotionEvent.ACTION_UP)
                false
            }
        }
        panel.addView(input, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = dp(12) })
        panel.item(row().apply {
            part(start)
            addView(button("Aa", control) { preview() }.apply {
                contentDescription = "Lukupaneeli"
            }, LinearLayout.LayoutParams(dp(60), dp(48)).apply { marginStart = dp(8) })
        }, top = 8)
        panel.item(label("Puheentunnistuksen kieli", 14, muted), top = 16)
        Language.entries.forEach { option ->
            choices.part(button(option.label) {
                draft.language = option
                refresh()
                drafts.save()
            }, dp(48), if (choices.childCount == 0) 0 else 8)
        }
        panel.item(choices, top = 8)
        panel.item(button("Avaa kamera", accent) { open(true) }, dp(56), 20)
        panel.item(button("Harjoittele ilman kameraa", surface) { open(false) }, dp(50), 8)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(ink)
            isFillViewport = true
            addView(panel)
        })
        display()
    }

    private fun display() {
        name.text = draft.title
        input.setText(draft.script)
        input.setSelection(draft.paragraph.coerceIn(0, draft.script.length))
        refresh()
        drafts.save()
    }

    private fun refresh() {
        val words = Words.tokens(draft.script).size
        val seconds = (words * 60.0 / rate).roundToLong()
        val number = if (words == 1) "1 sana" else "$words sanaa"
        count.text = "$number   ·   arvio ${durationText(seconds * 1000)}   ·   $rate sanaa/min"
        undo.visibility = if (drafts.canUndo) View.VISIBLE else View.GONE
        start.text = if (draft.paragraph == 0) "Aloita kappaleesta"
            else "Alku · " + draft.script.substring(draft.paragraph).substringBefore('\n').take(24) + "   ↺"
        start.setTextColor(if (draft.paragraph == 0) muted else accent)
        Language.entries.forEachIndexed { index, option ->
            val choice = choices.getChildAt(index) as Button
            if (choice.isSelected != (draft.language == option)) choice.mark(draft.language == option)
        }
    }

    private fun mark() {
        lateinit var dialog: Dialog
        val cursor = input.selectionStart
        val from = draft.copy().apply { mark(cursor) }.paragraph
        dialog = sheet("Aloituskohta") {
            item(label("Sijoita kohdistin haluamaasi kappaleeseen ennen valintaa. Uusi otto alkaa aina alusta.", 14, muted), top = 10)
            item(label(draft.script.substring(from).trimStart().take(100), 17), top = 14)
            item(button("Aloita tästä kappaleesta", accent) {
                draft.mark(cursor)
                display()
                dialog.dismiss()
            }, top = 16)
            item(button("Palaa alkuun") {
                draft.mark(0)
                display()
                dialog.dismiss()
            }, top = 8)
        }
    }

    private fun library() {
        lateinit var dialog: Dialog
        dialog = sheet("Luonnokset") {
            val title = EditText(this@MainActivity).apply {
                hint = "Otsikko"
                setSingleLine()
                setText(draft.title)
                doOnTextChanged { value, _, _, _ ->
                    draft.title = value.toString().trim().ifBlank { "Nimetön" }
                    name.text = draft.title
                }
            }
            item(title, top = 10)
            item(row().apply {
                part(button("Uusi", accent) {
                    drafts.add(Draft("Käsikirjoitus ${drafts.items.size + 1}"))
                    display()
                    dialog.dismiss()
                })
                part(button("Kopioi") {
                    drafts.add(draft.copy(title = draft.title + " · kopio"))
                    display()
                    dialog.dismiss()
                }, gap = 6)
                part(button("Poista") {
                    drafts.remove()
                    display()
                    dialog.dismiss()
                }, gap = 6)
            }, top = 10)
            item(label("Tallennetaan automaattisesti tälle laitteelle", 14, muted), top = 18)
            drafts.items.forEachIndexed { i, entry ->
                item(button("${entry.title}   ·   ${entry.language.label}") {
                    drafts.index = i
                    display()
                    dialog.dismiss()
                }.apply { mark(i == drafts.index) }, top = 8)
            }
        }
        dialog.setOnDismissListener { drafts.save() }
    }

    private fun preview() { settings.show(draft.script, draft.start) }

    private fun configure() {
        sheet("Asetukset") {
            item(label("Kameraprompti  ${BuildConfig.VERSION_NAME}    •    Offline", 14, muted), top = 8)
            item(button("Aa   ·   Lukupaneeli ja lähtölaskenta") { preview() }, top = 20)
            fun adjust(key: String, title: String, initial: Int, limits: IntRange, step: Int, apply: (Int) -> Unit) {
                var value = initial
                val caption = label("$title  ·  $value", 15)
                fun change(amount: Int) {
                    value = (value + amount).coerceIn(limits)
                    prefs.edit().putInt(key, value).apply()
                    caption.text = "$title  ·  $value"
                    apply(value)
                }
                item(row().apply {
                    part(caption)
                    addView(button("−") { change(-step) }.apply { contentDescription = "Vähennä · $title" }, dp(52), dp(48))
                    addView(button("+") { change(step) }.apply { contentDescription = "Lisää · $title" }, dp(52), dp(48))
                }, top = 14)
            }
            adjust("editorikoko", "Editorin koko (sp)", prefs.getInt("editorikoko", 18), 14..32, 1) { input.textSize = it.toFloat() }
            adjust("tahti", "Sanaa minuutissa", rate, 60..240, 5) { rate = it; refresh() }
            item(label("Tahti vaikuttaa vain kestoarvioon. Vieritys seuraa puhettasi.", 14, muted), top = 8)
            item(label("Diagnostiikka", 17, strong = true), top = 24)
            item(label("CSV sisältää puheesta tunnistettua tekstiä. Jaa se vain luotetulle vastaanottajalle.", 14, muted), top = 8)
            item(button("Jaa mittausloki ${BuildConfig.VERSION_NAME}", accent) {
                MeasurementLog.share(this@MainActivity)
            }, top = 12)
            item(button("Tyhjennä mittausloki") {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setMessage("Poistetaanko tämän version mittausloki?")
                    .setNegativeButton("Peruuta", null)
                    .setPositiveButton("Poista") { _, _ -> MeasurementLog.clear(this@MainActivity) }.show()
            }, top = 8)
        }
    }

    override fun onStop() {
        input.removeCallbacks(persist)
        drafts.save()
        super.onStop()
    }

    private fun open(camera: Boolean) {
        if (Words.tokens(draft.script).isEmpty()) {
            input.error = "Liitä oma teksti ensin."
            return
        }
        drafts.save()
        startActivity(Intent(this, PromptActivity::class.java).putExtra(PromptActivity.CAMERA, camera))
    }

    companion object {
        const val PREFERENCES = "editori"
        const val SCRIPT = "teksti"
        const val LANGUAGE = "kieli"
        const val START = "aloitus"
        const val DEMO = "Aloitetaan päivän kahvista.\nEnsin jauhetaan pavut.\nSitten punnitaan kahvi.\n" +
            "Lopuksi kaadetaan kuuma vesi."
    }
}
