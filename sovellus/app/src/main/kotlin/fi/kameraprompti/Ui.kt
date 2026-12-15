package fi.kameraprompti

import android.content.Context
import android.view.View
import android.widget.Button
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun Context.button(label: String, onClick: () -> Unit): Button = Button(this).apply {
    text = label
    isAllCaps = false
    setOnClickListener { onClick() }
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
