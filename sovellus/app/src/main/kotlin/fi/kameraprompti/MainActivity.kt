package fi.kameraprompti

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import fi.kameraprompti.core.Language

class MainActivity : ComponentActivity() {
    private lateinit var input: EditText
    private lateinit var languages: RadioGroup
    private lateinit var meters: CheckBox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        column.addView(TextView(this).apply {
            text = "Kameraprompti ${BuildConfig.VERSION_NAME}"
            textSize = 28f
        })
        input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            gravity = Gravity.TOP or Gravity.START
            minLines = 8
            hint = "Liitä käsikirjoitus"
            setText(preferences.getString(SCRIPT, DEMO))
        }
        column.addView(input)

        column.addView(TextView(this).apply { text = "Käsikirjoituksen kieli" })
        languages = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val selected = Language.fromCode(preferences.getString(LANGUAGE, null))
        for (language in Language.entries) {
            val choice = RadioButton(this).apply {
                id = View.generateViewId()
                text = language.label
                tag = language
            }
            languages.addView(choice)
            if (language == selected) languages.check(choice.id)
        }
        column.addView(languages)

        meters = CheckBox(this).apply {
            text = "Näytä mikrofonin ja tunnistuksen mittarit"
            isChecked = preferences.getBoolean(METERS, true)
        }
        column.addView(meters)
        column.addView(button("Kamera ja tallennus") { open(true) })
        column.addView(button("Pelkkä prompteri") { open(false) })
        column.addView(TextView(this).apply {
            text = "Mittausloki sisältää tunnistetun puheen tekstinä. Jaa se vain luotetulle vastaanottajalle."
        })
        column.addView(button("Jaa mittausloki ${BuildConfig.VERSION_NAME}") { MeasurementLog.share(this) })
        column.addView(button("Tyhjennä mittausloki") { MeasurementLog.clear(this) })

        val scroll = ScrollView(this)
        scroll.addView(column)
        scroll.padForSystemBars(dp(18))
        setContentView(scroll)
    }

    override fun onStop() {
        super.onStop()
        save()
    }

    private fun save() {
        val choice = languages.findViewById<RadioButton>(languages.checkedRadioButtonId)
        val language = choice?.tag as? Language ?: Language.FINNISH
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
            .putBoolean(METERS, meters.isChecked)
            .putString(SCRIPT, input.text.toString())
            .putString(LANGUAGE, language.whisperCode)
            .apply()
    }

    private fun open(camera: Boolean) {
        if (input.text.toString().isBlank()) {
            input.error = "Liitä oma teksti ensin."
            return
        }
        save()
        startActivity(Intent(this, PromptActivity::class.java).putExtra(PromptActivity.CAMERA, camera))
    }

    companion object {
        // Samat avaimet kuin aiemmassa versiossa, jotta käsikirjoitus säilyy päivityksessä.
        const val PREFERENCES = "editori"
        const val SCRIPT = "teksti"
        const val METERS = "mittarit"
        const val LANGUAGE = "kieli"
        const val DEMO = "Aloitetaan päivän kahvista.\nEnsin jauhetaan pavut.\nSitten punnitaan kahvi.\n" +
            "Lopuksi kaadetaan kuuma vesi."
    }
}
