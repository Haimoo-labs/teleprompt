package fi.kameraprompti

import fi.kameraprompti.core.Language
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

    private fun draw(view: View, name: String, w: Int = 393, h: Int = 852) {
        val width = view.context.dp(w)
        val height = view.context.dp(h)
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
        panel.ready(true)
        panel.recording(false)
        draw(panel, "preview")
        panel.recording(true)
        assertTrue(text("Käynnistyy").isShown)
        panel.confirmed()
        assertTrue(text("●  Tallentaa").isShown)
        assertFalse(text("Vaihda kamera").isShown)
        panel.elapsed(65000)
        panel.status.text = "●  Kuuntelee"
        panel.level(.2f)
        draw(panel, "camera")
        assertTrue(text("01:05").isShown)
        assertFalse(panel.prompt.performClick())
        assertFalse(paused)
        text("Tekstitauko").performClick()
        assertTrue(paused)
        val at = IntArray(2)
        panel.recordButton.getLocationInWindow(at)
        panel.paused(true)
        panel.elapsed(68000)
        panel.status.text = "Teksti tauolla"
        draw(panel, "paused")
        assertTrue(text("Edellinen").isShown)
        assertTrue(text("01:08").isShown)
        val after = IntArray(2)
        panel.recordButton.getLocationInWindow(after)
        assertArrayEquals(at, after)
        assertFalse(text("Edellinen").isEnabled)
        text("Seuraava").performClick()
        assertEquals(1, step)
        panel.prompt.aligner!!.moveTo(1)
        panel.progress()
        text("Edellinen").performClick()
        assertEquals(0, step)
        text("Jatka tekstiä").performClick()
        panel.paused(false)
        assertFalse(paused)
        assertEquals(0, recordCalls)
        assertTrue(panel.recordButton.recording)
        val reader = checkNotNull(panel.prompt.aligner)
        reader.moveTo(2)
        val position = reader.position
        text("•••").performClick()
        val menu = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        all(menu.findViewById(android.R.id.content)).filterIsInstance<TextView>().first { it.text.startsWith("Aa") }.performClick()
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
    @Test fun migrateEditCopyUndoAndMarkParagraph() {
        val host = Robolectric.buildActivity(MainActivity::class.java).create()
        val ctx = host.get()
        val prefs = ctx.getSharedPreferences(MainActivity.PREFERENCES, 0)
        val old = "First part.\nAnother paragraph starts here."
        prefs.edit().clear().putString("teksti", old).putInt("koko", 27).putString("kieli", "en").apply()
        val library = Drafts(prefs)
        assertEquals(old, library.current.script)
        assertEquals(27, TextSettings(ctx).size)
        library.current.mark(old.indexOf("paragraph"))
        library.add(library.current.copy(title = "Toinen", language = Language.FINNISH))
        library.replace("Suomenkielinen teksti", true)
        library.save()
        val saved = Drafts(prefs)
        assertEquals(Language.FINNISH, saved.current.language)
        saved.index = 0
        assertEquals(Language.ENGLISH, saved.current.language)
        assertEquals(2, saved.current.start)
        saved.remove()
        saved.restore()
        assertEquals(old, saved.current.script)
        saved.replace("Replacement", true)
        saved.restore()
        assertEquals(old, saved.current.script)
        assertEquals("Replacement", saved.items[saved.items.lastIndex - 1].script)
        saved.save()
        val panel = CameraOverlay(ctx, true, old, {}, {}, {}, {}, {}, {}, saved.current.start)
        draw(panel, "start")
        assertEquals(2, panel.prompt.aligner?.position)
        assertEquals(1, panel.prompt.aligner?.line)
        host.destroy()
    }

    @Test fun estimatedDurationAndMatchingPreview() {
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val ctx = host.get()
        val content = ctx.findViewById<View>(android.R.id.content)
        draw(content, "before")
        val edit = all(content).filterIsInstance<EditText>().single()
        val original = edit.textSize
        edit.setText("yksi kaksi kolme ".repeat(9))
        val labels = all(content).filterIsInstance<TextView>()
        assertTrue(labels.any { it.text.contains("00:12") && it.text.contains("135") })
        labels.first { it.text == "Aa" }.performClick()
        val sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val sheetView = sheet.findViewById<View>(android.R.id.content)
        val buttons = all(sheetView).filterIsInstance<TextView>()
        buttons.first { it.text == "A+" }.performClick()
        assertEquals(original, edit.textSize)
        draw(sheetView, "settings")
        val sample = all(sheetView).filterIsInstance<PromptView>().single()
        val panel = CameraOverlay(ctx, true, edit.text.toString(), {}, {}, {}, {}, {}, {})
        draw(panel, "check")
        assertEquals(panel.prompt.width, sample.width)
        assertEquals(panel.prompt.aligner!!.lines, sample.aligner!!.lines)
        buttons.first { it.text == "3 riviä" }.performClick()
        assertEquals(3, TextSettings(ctx).rows)
        buttons.first { it.text == "Palauta oletukset" }.performClick()
        assertEquals(4, TextSettings(ctx).rows)
        assertEquals(21, TextSettings(ctx).size)
        sheet.dismiss()
        host.pause().stop().destroy()
    }

    @Test fun countdownCancellationWarningsAndResult() {
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val ctx = host.get()
        var take: Boolean? = null
        ctx.getSharedPreferences(MainActivity.PREFERENCES, 0).edit().putBoolean("aalto", false).apply()
        val panel = CameraOverlay(ctx, true, MainActivity.DEMO, {}, {}, {}, { take = it }, {}, {})
        ctx.setContentView(panel)
        fun text(s: String) = all(panel).filterIsInstance<TextView>().first { it.text == s }
        panel.ready(true)
        panel.countdown(3)
        draw(panel, "countdown")
        assertTrue(text("Alkaa · 3 s").isShown)
        panel.countdown(0)
        assertNull(take)
        panel.prompt.aligner!!.moveTo(1)
        panel.progress()
        text("Jatka tästä").performClick()
        assertEquals(false, take)
        panel.recordButton.performClick()
        assertEquals(true, take)
        panel.recording(true)
        panel.notice("Ääniraita ei toimi")
        draw(panel, "warning", 320, 640)
        assertTrue(text("Ääniraita ei toimi").isShown)
        panel.notice()
        panel.recording(false)
        panel.saved("Tallennettu · 01:05") {}
        draw(panel, "saved")
        assertTrue(text("Katso video").isShown)
        draw(panel, "landscape", 852, 393)
        assertTrue(panel.prompt.width < ctx.dp(580))
        host.pause().stop().destroy()
    }

    @Test fun cancelThenStartAgainOnlyWhenAllSecondsElapsed() {
        val main = android.os.Looper.getMainLooper()
        val time = org.robolectric.Shadows.shadowOf(main)
        val seen = mutableListOf<Int>()
        var count = 0
        val timer = TakeCountdown(android.os.Handler(main), { seen += it }) { count++ }
        timer.start(5)
        time.idleFor(java.time.Duration.ofSeconds(2))
        assertEquals(listOf(5, 4, 3), seen)
        assertTrue(timer.cancel())
        time.idleFor(java.time.Duration.ofSeconds(6))
        assertEquals(0, count)
        timer.start(3)
        time.idleFor(java.time.Duration.ofMillis(2999))
        assertEquals(0, count)
        time.idleFor(java.time.Duration.ofMillis(1))
        assertEquals(1, count)
        timer.start(0)
        assertEquals(2, count)
    }

    @Test fun repeatedTakesResetOnlyOnNewAndLastPageStaysStill() {
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val events = mutableListOf<String>()
        val panel = CameraOverlay(host.get(), true, MainActivity.DEMO, { events += it }, {}, {}, {}, {}, {})
        host.get().setContentView(panel)
        draw(panel, "first")
        panel.prompt.setListening(true)
        val reader = panel.prompt.aligner!!
        repeat(3) {
            reader.moveTo(2)
            val word = reader.position
            panel.prepareTake(false)
            assertEquals(word, reader.position)
            panel.prepareTake(true)
            assertEquals(0, reader.position)
            assertEquals(0f, reader.progress)
            assertFalse(reader.needsConfirmation)
        }
        panel.recording(true)
        panel.confirmed()
        for (row in reader.lines) {
            reader.hear(row)
            panel.prompt.follow()
            panel.progress()
        }
        assertTrue(reader.finished)
        assertFalse(reader.hear(reader.lines.last()))
        panel.elapsed(3000)
        draw(panel, "finished")
        assertTrue(all(panel).filterIsInstance<TextView>().any { it.text == "Teksti luettu" })
        assertTrue(panel.recordButton.recording)
        assertTrue(events.isEmpty())
        host.pause().stop().destroy()
    }

    @Test fun narrowLargeFontAndLandscapeKeepControlsClear() {
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val ctx = host.get()
        val config = android.content.res.Configuration(ctx.resources.configuration)
        config.fontScale = 1.65f
        val scaled = ctx.createConfigurationContext(config)
        scaled.getSharedPreferences(MainActivity.PREFERENCES, 0).edit().putInt("koko", 32)
            .putInt("leveys", 65).putInt("keskikohta", 80).putInt("yläreuna", 12).apply()
        val panel = CameraOverlay(scaled, true, MainActivity.DEMO, {}, {}, {}, {}, {}, {})
        ctx.setContentView(panel)
        panel.recording(true)
        panel.confirmed()
        panel.paused(true)
        for ((w,h) in listOf(320 to 568, 760 to 320)) {
            draw(panel, "scaled$w", w, h)
            val labels = all(panel).filterIsInstance<TextView>()
            val pause = labels.first { it.text == "Jatka tekstiä" }
            assertEquals(1, pause.lineCount)
            assertTrue(pause.layout.getLineWidth(0) <= pause.width)
            val text = android.graphics.Rect()
            val button = android.graphics.Rect()
            panel.prompt.getGlobalVisibleRect(text)
            labels.first { it.text == "Edellinen" }.getGlobalVisibleRect(button)
            assertFalse(android.graphics.Rect.intersects(text, button))
        }
        host.pause().stop().destroy()
    }

    @Test fun deniedMicrophoneAndCameraShowTheCorrectAction() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val shadow = org.robolectric.Shadows.shadowOf(app)
        shadow.denyPermissions(android.Manifest.permission.CAMERA, android.Manifest.permission.RECORD_AUDIO)
        val controller = Robolectric.buildActivity(PromptActivity::class.java).setup()
        val content = controller.get().findViewById<View>(android.R.id.content)
        fun shows(text: String) = all(content).filterIsInstance<TextView>().any { it.text == text && it.isShown }
        assertTrue(shows("Mikrofonilupa puuttuu"))
        assertTrue(shows("Avaa asetukset"))
        controller.pause()
        shadow.grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        controller.resume()
        assertTrue(shows("Kameralupa puuttuu"))
        controller.pause().stop().destroy()
    }
}
