package fi.kameraprompti

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import androidx.core.widget.doAfterTextChanged
import fi.kameraprompti.core.Language

class MainActivity : ComponentActivity() {
    private lateinit var input: EditText
    private var language = Language.FINNISH

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        language = Language.fromCode(prefs.getString(LANGUAGE, null))
        val settings = TextSettings(this)
        val panel = column().apply {
            setBackgroundColor(ink)
            padForSystemBars(dp(18))
        }
        panel.item(row().apply {
            part(label("Kameraprompti", 23, strong = true).apply {
                setCompoundDrawablesWithIntrinsicBounds(R.drawable.prompt, 0, 0, 0)
                compoundDrawablePadding = dp(6)
            })
            addView(button("Asetukset", surface) {
                sheet("Asetukset") {
                    item(label("Kameraprompti  ${BuildConfig.VERSION_NAME}    •    Offline", 14, muted), top = 8)
                    item(button("Tekstin koko   ·   Aa") {
                        settings.show { input.textSize = it.toFloat() }
                    }, top = 20)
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
            })
        })
        val count = label("", 13, muted)
        panel.item(row().apply {
            part(label("Käsikirjoitus", 20, strong = true))
            addView(count)
        }, top = 24)
        input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = round(surface, 20, control)
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(17), dp(14), dp(17), dp(16))
            minHeight = dp(176)
            maxLines = 8
            setTextColor(Color.WHITE)
            textSize = settings.size.toFloat()
            setLineSpacing(0f, 1.18f)
            isVerticalScrollBarEnabled = true
            setHintTextColor(muted)
            hint = "Kirjoita tai liitä käsikirjoitus"
            doAfterTextChanged { text ->
                val words = Regex("\\S+").findAll(text ?: "").count()
                count.text = if (words == 1) "1 sana" else "$words sanaa"
            }
            setText(prefs.getString(SCRIPT, DEMO))
            setOnTouchListener { v, e ->
                if (v.canScrollVertically(1) || v.canScrollVertically(-1))
                    v.parent.requestDisallowInterceptTouchEvent(e.actionMasked != android.view.MotionEvent.ACTION_UP)
                false
            }
        }
        panel.addView(input, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = dp(12) })
        panel.item(label("Puheentunnistuksen kieli", 14, muted), top = 18)
        val choices = row()
        fun paintChoices() {
            Language.entries.forEachIndexed { index, option ->
                val b = choices.getChildAt(index) as android.widget.Button
                b.isSelected = option == language
                b.background = round(if (b.isSelected) 0xff203b38.toInt() else surface, 14,
                    if (b.isSelected) accent else control)
                b.setTextColor(if (b.isSelected) accent else muted)
            }
        }
        Language.entries.forEach { option ->
            choices.part(button(option.label) {
                language = option
                paintChoices()
            }, dp(48), if (choices.childCount == 0) 0 else 8)
        }
        paintChoices()
        panel.item(choices, top = 8)
        panel.item(button("Kamera ja tallennus", accent) { open(true) }.apply { textSize = 18f }, dp(58), 22)
        panel.item(button("Pelkkä prompteri", surface) { open(false) }, dp(50), 10)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(ink)
            isFillViewport = true
            addView(panel)
        })
    }

    override fun onStop() {
        save()
        super.onStop()
    }

    private fun save() {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
            .putString(SCRIPT, input.text.toString())
            .putString(LANGUAGE, language.whisperCode)
            .apply()
    }

    private fun open(camera: Boolean) {
        if (input.text.isBlank()) {
            input.error = "Liitä oma teksti ensin."
            return
        }
        save()
        startActivity(Intent(this, PromptActivity::class.java).putExtra(PromptActivity.CAMERA, camera))
    }

    companion object {
        const val PREFERENCES = "editori"
        const val SCRIPT = "teksti"
        const val LANGUAGE = "kieli"
        const val DEMO = "Aloitetaan päivän kahvista.\nEnsin jauhetaan pavut.\nSitten punnitaan kahvi.\n" +
            "Lopuksi kaadetaan kuuma vesi."
    }
}
