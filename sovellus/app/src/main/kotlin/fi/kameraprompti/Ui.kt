package fi.kameraprompti

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

val ink = Color.rgb(10, 12, 18)
val surface = Color.rgb(24, 27, 38)
val control = Color.rgb(40, 44, 58)
val accent = Color.rgb(151, 244, 216)
val muted = Color.rgb(174, 181, 201)
val red = Color.rgb(255, 75, 96)

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
fun Context.round(fill: Int, radius: Int = 18, border: Int = 0) = GradientDrawable().apply {
    setColor(fill)
    cornerRadius = dp(radius).toFloat()
    if (border != 0) setStroke(dp(1), border)
}

fun Context.label(value: String, size: Int = 15, color: Int = Color.WHITE, strong: Boolean = false) =
    TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (strong) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER_VERTICAL
    }

fun Context.button(label: String, fill: Int = control, click: () -> Unit) = Button(this).apply {
    text = label
    isAllCaps = false
    textSize = 15f
    minWidth = 0
    minimumWidth = 0
    minHeight = dp(48)
    minimumHeight = dp(48)
    setPadding(dp(8), 0, dp(8), 0)
    stateListAnimator = null
    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    background = RippleDrawable(ColorStateList.valueOf(0x30ffffff), round(fill, 16), null)
    setTextColor(if (fill == accent) ink else Color.WHITE)
    setOnClickListener { click() }
}

fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
fun Context.row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }

fun LinearLayout.item(view: View, height: Int = WRAP_CONTENT, top: Int = 0) {
    addView(view, LinearLayout.LayoutParams(MATCH_PARENT, height).apply { topMargin = context.dp(top) })
}

fun LinearLayout.part(view: View, height: Int = WRAP_CONTENT, gap: Int = 0) {
    addView(view, LinearLayout.LayoutParams(0, height, 1f).apply { marginStart = context.dp(gap) })
}

fun Context.sheet(title: String, content: LinearLayout.() -> Unit): Dialog {
    val dialog = Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar)
    val panel = column().apply {
        background = round(surface, 24)
        setPadding(dp(20), dp(12), dp(20), dp(24))
        item(row().apply {
            part(label(title, 21, strong = true))
            addView(button("×") { dialog.dismiss() }.apply {
                contentDescription = "Sulje"
                textSize = 24f
            }, dp(48), dp(48))
        })
        content()
    }
    dialog.setContentView(ScrollView(this).apply { addView(panel) })
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setGravity(Gravity.BOTTOM)
        setDimAmount(0.35f)
    }
    dialog.show()
    dialog.window?.setLayout(MATCH_PARENT, WRAP_CONTENT)
    return dialog
}

class TextSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences(MainActivity.PREFERENCES, Context.MODE_PRIVATE)
    val size get() = prefs.getInt("koko", 21).coerceIn(16, 32)

    fun show(apply: (Int) -> Unit) = with(context) {
        sheet("Tekstin koko") {
            val value = label("", 17, accent, true).apply { gravity = Gravity.CENTER }
            val sample = label("Katso kameraan ja lue omaan tahtiisi.", size, strong = true)
            fun change(newSize: Int) {
                val sp = newSize.coerceIn(16, 32)
                prefs.edit().putInt("koko", sp).apply()
                value.text = "$sp sp"
                sample.textSize = sp.toFloat()
                apply(sp)
            }
            item(sample, top = 16)
            item(row().apply {
                part(button("A−") { change(size - 1) }.apply { contentDescription = "Pienennä tekstiä" })
                part(value)
                part(button("A+") { change(size + 1) }.apply { contentDescription = "Suurenna tekstiä" })
            }, top = 18)
            value.text = "$size sp"
        }
    }
}

/** Pitää sisällön irti järjestelmäpalkeista ja näppäimistöstä. */
fun View.padForSystemBars(padding: Int) {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout() or
                WindowInsetsCompat.Type.ime(),
        )
        view.setPadding(bars.left + padding, bars.top + padding, bars.right + padding, bars.bottom + padding)
        insets
    }
}
