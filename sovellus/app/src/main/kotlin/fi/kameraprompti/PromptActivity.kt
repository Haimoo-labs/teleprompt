package fi.kameraprompti

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.sharePcm
import androidx.camera.video.AudioStats
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import fi.kameraprompti.core.Following
import fi.kameraprompti.core.Language
import fi.kameraprompti.core.LogRow
import fi.kameraprompti.core.Mode
import fi.kameraprompti.core.Recognition
import fi.kameraprompti.core.StallDetector
import fi.kameraprompti.core.outcome
import fi.kameraprompti.core.Transcript
import fi.kameraprompti.core.expired
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PromptActivity : ComponentActivity() {
    private class Request(val snapshot: Snapshot, val epoch: Int, val mode: Mode) {
        @Volatile var began: Long? = null
    }

    private class Result(val recognition: Recognition?, val error: String?, val started: Long, val finished: Long)

    private var timeout: Runnable? = null
    private val session = System.currentTimeMillis()
    private val english = English()
    private val streaming get() = language == Language.ENGLISH
    private var transcript = Transcript()
    private val sessionStart = SystemClock.elapsedRealtime()
    private val stall = StallDetector()
    private var useCamera = true
    private var front = true
    private var language = Language.FINNISH
    private lateinit var prompt: PromptView
    private lateinit var heard: TextView
    private lateinit var status: TextView
    private var preview: PreviewView? = null
    private var recordButton: Button? = null
    private var switchButton: Button? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var nextVideoMark = 0L
    private var recording: Recording? = null
    @Volatile private var microphone: Microphone? = null
    private lateinit var recognizer: LatestOnly<Request, Result>
    private var modelReady = false
    private var paused = false
    private var started = false
    private var showMeters = true
    private lateinit var meter: TextView
    private lateinit var decoding: TextView
    private var lastResult = ""

    @Volatile private var epoch = 0

    @Volatile private var mode = Mode.PROMPTER

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (granted(Manifest.permission.RECORD_AUDIO)) listen() else show("Puheenseuranta tarvitsee mikrofonin.")
        if (useCamera) {
            if (granted(Manifest.permission.CAMERA)) bindCamera() else show("Kameraa ei voi käyttää ilman lupaa.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useCamera = intent.getBooleanExtra(CAMERA, true)
        mode = if (useCamera) Mode.PREVIEW else Mode.PROMPTER
        val preferences = getSharedPreferences(MainActivity.PREFERENCES, MODE_PRIVATE)
        showMeters = preferences.getBoolean(MainActivity.METERS, true)
        language = Language.fromCode(preferences.getString(MainActivity.LANGUAGE, null))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val script = preferences.getString(MainActivity.SCRIPT, MainActivity.DEMO) ?: MainActivity.DEMO
        buildLayout(script)
        event("Istunto alkaa")

        recognizer = LatestOnly(
            lifecycleScope,
            Whisper.dispatcher,
            isCurrent = { it.epoch == epoch },
            work = { recognize(it) },
            deliver = ::follow,
            capacity = if (streaming) 5 else 1,
            discarded = { request, result ->
                runOnUiThread { rejected(request, result, if (request.epoch != epoch) "istunto vaihtui" else "jono täynnä") }
            },
        )
        show("Ladataan puhemallia…")
        lifecycleScope.launch {
            val error = withContext(Whisper.dispatcher) {
                runCatching { if (streaming) english.load(applicationContext, script) else Whisper.load(assets) }.exceptionOrNull()
            }
            if (error == null) {
                modelReady = true
                listen()
            } else {
                event("Mallivirhe", detail = error.toString())
                show("Puheentunnistus ei käynnistynyt. ${error.message}")
            }
        }

        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (useCamera) add(Manifest.permission.CAMERA)
        }
        if (needed.all(::granted)) {
            if (useCamera) bindCamera()
        } else {
            permissions.launch(needed.toTypedArray())
        }
    }

    private fun buildLayout(script: String) {
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        if (useCamera) {
            preview = PreviewView(this).also { root.addView(it, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        }
        val overlay = FrameLayout(this)
        val top = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        prompt = PromptView(this, script, ::togglePause, ::swipe) { event("Vieritys", detail = it) }
        top.addView(prompt, LinearLayout.LayoutParams(MATCH_PARENT, dp(180)))
        heard = label().apply {
            maxLines = 1
            // Lopun sanat ovat seurannan kannalta tärkeimmät.
            ellipsize = TextUtils.TruncateAt.START
        }
        top.addView(heard)
        status = label()
        top.addView(status)
        meter = label().also { top.addView(it) }
        decoding = label().also { top.addView(it) }
        if (!showMeters) {
            meter.visibility = View.GONE
            decoding.visibility = View.GONE
        }
        overlay.addView(top, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))

        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER }
        if (useCamera) {
            recordButton = button("Tallenna") { toggleRecording() }.also {
                it.isEnabled = false
                controls.addView(it)
            }
            switchButton = button("Vaihda kamera") {
                front = !front
                bindCamera()
            }.also { controls.addView(it) }
        }
        controls.addView(button("Sulje") { finish() })
        overlay.addView(controls, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        overlay.padForSystemBars(dp(6))
        root.addView(overlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        setContentView(root)
    }

    private fun label() = TextView(this).apply {
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.argb(180, 14, 20, 32))
        setPadding(dp(12), dp(3), dp(12), dp(3))
        textSize = 13f
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun show(message: String) {
        status.text = message
    }

    override fun onStart() {
        super.onStart()
        started = true
        listen()
    }

    override fun onStop() {
        started = false
        stopListening()
        stopRecording()
        event("Istunto taustalle")
        super.onStop()
    }

    override fun onDestroy() {
        recognizer.close()
        Whisper.releaseAfterWork(english)
        super.onDestroy()
    }

    private fun listen() {
        if (!started || !modelReady || paused || microphone != null || !granted(Manifest.permission.RECORD_AUDIO)) return
        stall.reset()
        meter.text = "Odotetaan ääntä…"
        lastResult = ""
        decoding.text = "Odotetaan tunnistuspyyntöä…"
        event("Kuuntelu alkaa", detail = "Kameraprompti ${BuildConfig.VERSION_NAME}")
        val generation = epoch
        val source = mode
        transcript = Transcript()
        prompt.aligner?.resetPartial()
        val mic = Microphone(
            filming = source == Mode.RECORDING,
            streaming = streaming,
            onSpeech = { speech, now -> runOnUiThread { if (generation == epoch) checkStall(speech, now) } },
            onSnapshot = { if (generation == epoch) recognizer.submit(Request(it, generation, source)) },
            onMeter = { now, reading, silenced ->
                runOnUiThread {
                    if (generation == epoch) {
                        meter.visibility = if (showMeters || silenced) View.VISIBLE else View.GONE
                        meter.text = reading
                        event("Mikrofoni", now, reading)
                    }
                }
            },
            onError = { message ->
                runOnUiThread {
                    if (generation == epoch) {
                        event("Mikrofonivirhe", detail = message)
                        stopListening()
                        show(message)
                    }
                }
            },
        )
        microphone = mic
        prompt.setListening(true)
        mic.start()
        show(if (source == Mode.RECORDING) "Tallentaa" else "Kuuntelee · ${mode.code}")
    }

    private fun stopListening() {
        prompt.setListening(false)
        timeout?.let { prompt.removeCallbacks(it) }
        timeout = null
        microphone?.stop()
        microphone = null
        epoch++
    }

    private fun togglePause() {
        paused = !paused
        if (paused) {
            stopListening()
            show("Tauko · jatka napauttamalla")
        } else {
            listen()
        }
    }

    private fun swipe(delta: Int) {
        val aligner = prompt.aligner ?: return
        aligner.moveTo(aligner.line + delta)
        stopListening()
        listen()
        stall.reset()
        prompt.manualMove()
    }

    private fun log(row: LogRow) = MeasurementLog.append(this, row.copy(session = session))

    private fun event(type: String, now: Long = SystemClock.elapsedRealtime(), detail: String = "") {
        val line = (prompt.aligner?.line ?: 0) + 1
        log(LogRow(type, mode, language, line, line, detail = detail,
            at = session + now - sessionStart, error = if (type.endsWith("virhe")) detail else ""))
    }

    private fun row(request: Request, result: Result?, type: String, line: Int): LogRow {
        val audio = request.snapshot
        val start = request.began
        val age = (start ?: SystemClock.elapsedRealtime()) - audio.audioEnd
        val window = audio.samples.size / 16L
        return LogRow(type, request.mode, language, line, line, audio.captureDelay, audio.audioEnd - sessionStart,
            decodeStartMs = start?.minus(sessionStart), recognizedMs = result?.finished?.minus(sessionStart),
            windowMs = window, heard = result?.recognition?.text.orEmpty(), partial = result?.recognition?.partial == true,
            error = result?.error.orEmpty(), id = "${request.epoch}-${audio.sequence}", rms = audio.rms,
            rate = audio.rate, channels = audio.channels, drops = audio.dropped,
            bufferMs = audio.bufferMs, ageMs = age,
            speechEndMs = audio.lastSpeech.takeIf { it > 0 }?.minus(sessionStart))
    }

    private fun rejected(request: Request, result: Result?, reason: String) {
        log(row(request, result, "hylätty", (prompt.aligner?.line ?: 0) + 1).copy(reason = reason))
    }

    private fun recognize(request: Request): Result {
        val start = SystemClock.elapsedRealtime()
        val audio = request.snapshot
        request.began = start
        if (expired(language, start - audio.audioEnd)) return Result(null, "vanha ääni", start, start)
        runOnUiThread {
            val initial = row(request, null, "Tunnistus alkaa", (prompt.aligner?.line ?: 0) + 1)
            log(initial)
            if (request.epoch != epoch) return@runOnUiThread
            val watchdog = Runnable {
                log(initial.copy(type = "aikakatkaisu", at = System.currentTimeMillis(), error = "tunnistus yhä kesken"))
                decoding.text = "Tunnistus viivästyy"
            }
            timeout = watchdog
            prompt.postDelayed(watchdog, if (streaming) 600L else 3000L)
            if (lastResult.isEmpty()) decoding.text = "Tunnistus käynnissä"
        }
        val attempt = runCatching {
            if (streaming) english.accept(request.epoch, audio.sequence, audio.samples)
            else Recognition(Whisper.transcribe(audio.samples, language))
        }
        return Result(attempt.getOrNull(), attempt.exceptionOrNull()?.toString(), start, SystemClock.elapsedRealtime())
    }

    private fun follow(request: Request, result: Result) {
        timeout?.let { prompt.removeCallbacks(it) }
        timeout = null
        val now = SystemClock.elapsedRealtime()
        if (expired(language, now - request.snapshot.audioEnd)) {
            prompt.aligner?.resetPartial()
            rejected(request, result, if (result.error == "vanha ääni") "vanha ääni" else "aikakatkaisu")
            decoding.text = "Tunnistustulos vanheni · ${now - request.snapshot.audioEnd} ms"
            return
        }
        val aligner = prompt.aligner ?: return rejected(request, result, "näkymä ei valmis")
        val previous = aligner.line
        val recognition = result.recognition
        val rejection = if (recognition == null) "virhe"
            else transcript.rejection(recognition, request.snapshot.audioEnd - request.snapshot.lastSpeech, aligner.needsConfirmation)
        val update = if (recognition != null && rejection == null) Following(aligner).accept(recognition) else null
        val selected = SystemClock.elapsedRealtime()
        val type = when {
            recognition == null -> "Tunnistusvirhe"
            recognition.text.isBlank() -> "Tyhjä tulos"
            rejection != null -> "hylätty"
            else -> outcome(update)
        }
        if (rejection != null) aligner.resetPartial()
        if (recognition == null) show("Tunnistusvirhe. ${result.error}")
        if (update != null) {
            heard.text = "Kuultu · ${update.shown}"
            if (update.progressed) {
                stall.progress()
                prompt.follow()
            }
        }
        val data = row(request, result, type, previous + 1).copy(
            newLine = aligner.line + 1, proposed = if (update == null) previous + 1 else aligner.proposed + 1,
            score = if (update == null) null else aligner.score, reason = rejection ?: aligner.reason,
            selectedMs = selected - sessionStart,
        )
        if (rejection != null && recognition != null) {
            log(data)
            return
        }
        lastResult = "$type · ${result.finished - result.started} ms"
        decoding.text = lastResult
        val word = aligner.position
        prompt.refresh { drawn ->
            log(data.copy(drawnMs = drawn?.minus(sessionStart),
                detail = if (drawn == null) "sana=$word piirto korvautui" else "sana=$word"))
        }
    }

    private fun checkStall(speech: Boolean, now: Long) {
        if (microphone == null || prompt.aligner?.finished != false) return
        if (stall.update(now, speech)) event(LogRow.STALL, now, decoding.text.toString())
    }

    private fun bindCamera() {
        val view = preview ?: return
        if (!granted(Manifest.permission.CAMERA) || recording != null) return
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val wanted = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val other = if (front) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                val selector = if (provider.hasCamera(wanted)) wanted else other
                val cameraPreview = Preview.Builder().build()
                cameraPreview.setSurfaceProvider(view.surfaceProvider)
                val quality = QualitySelector.from(Quality.FHD, FallbackStrategy.higherQualityOrLowerThan(Quality.FHD))
                val capture = VideoCapture.withOutput(Recorder.Builder().setQualitySelector(quality)
                    .sharePcm { pcm, rate, channels, pts -> microphone?.offer(pcm, rate, channels, pts) }.build())
                provider.unbindAll()
                provider.bindToLifecycle(this, selector, cameraPreview, capture)
                videoCapture = capture
                recordButton?.isEnabled = true
            } catch (error: Exception) {
                show("Kamera ei käynnistynyt. ${error.message}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @SuppressLint("MissingPermission")
    private fun toggleRecording() {
        if (recording != null) return stopRecording()
        val capture = videoCapture ?: return
        if (!granted(Manifest.permission.RECORD_AUDIO)) return show("Tallennus tarvitsee mikrofonin.")
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Kameraprompti-${System.currentTimeMillis()}")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Kameraprompti")
        }
        val options = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values)
            .build()
        stopListening()
        mode = Mode.RECORDING
        nextVideoMark = 0L
        event("Tallennuspyyntö")
        listen()
        try {
            recording = capture.output.prepareRecording(this, options)
                .withAudioEnabled()
                .start(ContextCompat.getMainExecutor(this)) { recordEvent ->
                    val stats = recordEvent.recordingStats.audioStats
                    microphone?.silenced = stats.audioState == AudioStats.AUDIO_STATE_SOURCE_SILENCED
                    if (stats.hasError()) event("Ääniraitavirhe", detail = "CameraX ${stats.audioState}")
                    if (recordEvent is VideoRecordEvent.Start) event("Tallennus alkoi")
                    if (recordEvent is VideoRecordEvent.Status) {
                        val videoMs = recordEvent.recordingStats.recordedDurationNanos / 1_000_000
                        if (videoMs >= nextVideoMark) {
                            event("Video", detail = "kesto_ms=$videoMs äänen_tila=${stats.audioState}")
                            nextVideoMark = videoMs + 1000
                        }
                    }
                    if (recordEvent is VideoRecordEvent.Finalize) recordingEnded(recordEvent)
                }
        } catch (error: RuntimeException) {
            event("Tallennusvirhe", detail = error.toString())
            stopListening()
            mode = Mode.PREVIEW
            listen()
            show("Tallennus ei käynnistynyt.")
            return
        }
        recordButton?.text = "Lopeta"
        switchButton?.visibility = View.GONE
        show("Tallentaa")
    }

    /**
     * Tallennus on ohi vasta Finalize-tapahtumassa. Siihen asti painike on pois
     * käytöstä, jotta uusi tallennus ei voi alkaa vanhan päälle.
     */
    private fun stopRecording() {
        val active = recording ?: return
        event("Lopetuspyyntö")
        recordButton?.isEnabled = false
        active.stop()
    }

    private fun recordingEnded(event: VideoRecordEvent.Finalize) {
        recording = null
        recordButton?.isEnabled = true
        event(if (event.hasError()) "Tallennusvirhe" else "Tallennus päättyi",
            detail = "CameraX ${event.error} kesto_ms=${event.recordingStats.recordedDurationNanos / 1_000_000}")
        stopListening()
        mode = Mode.PREVIEW
        listen()
        recordButton?.text = "Tallenna"
        switchButton?.visibility = View.VISIBLE
        show(if (event.hasError()) "Tallennus päättyi virheeseen ${event.error}." else "Video tallennettu: Movies/Kameraprompti")
    }

    companion object {
        const val CAMERA = "kamera"
    }
}
