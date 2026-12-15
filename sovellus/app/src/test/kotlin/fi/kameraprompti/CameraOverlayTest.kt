package fi.kameraprompti

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fi-w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraOverlayTest {
    private fun all(view: View): List<View> = listOf(view) + if (view is ViewGroup)
        (0 until view.childCount).flatMap { all(view.getChildAt(it)) } else emptyList()

    private fun draw(view: View, name: String) {
        val width = view.context.dp(393)
        val height = view.context.dp(852)
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        System.getProperty("kp.output")?.let {
            File(it, "$name.png").outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        }
        bitmap.recycle()
    }

    @Test fun editorLoadsAndKeepsScript() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val content = controller.get().findViewById<View>(android.R.id.content)
        draw(content, "editor")
        val edit = all(content).filterIsInstance<EditText>().single()
        assertTrue(edit.height >= edit.context.dp(176))
        edit.setText("My original script")
        controller.pause().stop().destroy()
        val reopened = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals("My original script", all(reopened.get().findViewById(android.R.id.content))
            .filterIsInstance<EditText>().single().text.toString())
        reopened.pause().stop().destroy()
    }

    @Test fun pauseTextDoesNotStopVideoAndTapIsInert() {
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val ctx = host.get()
        var paused = false
        var recordCalls = 0
        var step = 0
        val panel = CameraOverlay(ctx, true,
            "Tervetuloa mukaan.\nTänään teemme ruokaa.\nAloitetaan valmistelu.\nTarvitset vain muutaman aineksen.",
            {}, { paused = !paused }, { step += it }, { recordCalls++ }, {}, {})
        ctx.setContentView(panel)
        fun text(s: String) = all(panel).filterIsInstance<TextView>().first { it.text == s }
        panel.recording(false)
        draw(panel, "preview")
        panel.recording(true)
        panel.elapsed(65000)
        panel.status.text = "●  Kuuntelee"
        panel.level(.2f)
        draw(panel, "camera")
        assertTrue(text("01:05").isShown)
        assertFalse(panel.prompt.performClick())
        assertFalse(paused)
        text("Tauko").performClick()
        assertTrue(paused)
        panel.paused(true)
        panel.status.text = "Teksti tauolla"
        draw(panel, "paused")
        assertTrue(text("Edellinen").isShown)
        text("Seuraava").performClick()
        assertEquals(1, step)
        text("Edellinen").performClick()
        assertEquals(0, step)
        text("Jatka").performClick()
        panel.paused(false)
        assertFalse(paused)
        assertEquals(0, recordCalls)
        assertTrue(panel.recordButton.recording)
        val reader = checkNotNull(panel.prompt.aligner)
        reader.moveTo(2)
        val position = reader.position
        text("Aa").performClick()
        val sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val sheetView = sheet.findViewById<View>(android.R.id.content)
        val plus = all(sheetView).filterIsInstance<TextView>().first { it.text == "A+" }
        repeat(12) { plus.performClick() }
        assertEquals(32, TextSettings(ctx).size)
        sheet.dismiss()
        draw(panel, "large")
        assertEquals(position, panel.prompt.aligner?.position)
        assertTrue(panel.recordButton.recording)
        panel.recordButton.performClick()
        assertEquals(1, recordCalls)
        host.pause().stop().destroy()
    }
}
