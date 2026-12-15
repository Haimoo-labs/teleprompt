package fi.kameraprompti

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.media.MediaMetadataRetriever
import kotlin.concurrent.thread
import androidx.activity.addCallback
import fi.kameraprompti.core.CaptureSession
import fi.kameraprompti.core.DecodeTimer
import fi.kameraprompti.core.SessionClock
import android.os.SystemClock
import android.provider.MediaStore
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.FrameLayout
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
        var lineAtDispatch = 1
    }

    private class Result(val recognition: Recognition?, val error: String?, val started: Long, val finished: Long)

    private val main = Handler(Looper.getMainLooper())
    private val session = System.currentTimeMillis()
    private val english = English()
    private val streaming get() = language == Language.ENGLISH
    private var transcript = Transcript()
    private val sessionStart = SystemClock.elapsedRealtime()
    private val clock = SessionClock(session, sessionStart)
    private val captureState = CaptureSession()
    private val stall = StallDetector()
    private var useCamera = true
    private var front = true
    private var language = Language.FINNISH
    private lateinit var overlay: CameraOverlay
    private val prompt get() = overlay.prompt
    private val decoding get() = overlay.decoding
    private val meter get() = overlay.meter
    private var preview: PreviewView? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var nextVideoMark = 0L
    private var recording: Recording? = null
    @Volatile private var microphone: Microphone? = null
    private lateinit var recognizer: LatestOnly<Request, Result>
    private var modelReady = false
    private var paused = false
    private var started = false
    private var latestDecision = "Ei osumaa"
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
        language = Language.fromCode(preferences.getString(MainActivity.LANGUAGE, null))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val script = preferences.getString(MainActivity.SCRIPT, MainActivity.DEMO) ?: MainActivity.DEMO
        buildLayout(script)
        onBackPressedDispatcher.addCallback(this) { closeScreen() }
        event("Istunto alkaa")

        recognizer = LatestOnly(
            lifecycleScope,
            Whisper.dispatcher,
            isCurrent = { request ->
                if (request.began == null) request.lineAtDispatch = (prompt.aligner?.line ?: 0) + 1
                request.epoch == epoch
            },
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
        overlay = CameraOverlay(this, useCamera, script,
            motion = { event("Vieritys", detail = it) },
            pause = ::togglePause, step = ::swipe, record = ::toggleRecording,
            flip = {
                if (!captureState.active) {
                    front = !front
                    bindCamera()
                }
            },
            close = ::closeScreen,
        )
        root.addView(overlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        setContentView(root)
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun show(message: String) {
        overlay.status.text = message
    }

    override fun onStart() {
        super.onStart()
        started = true
        listen()
    }

    override fun onPause() {
        // Request stop before CameraX loses its lifecycle-bound source at ON_STOP.
        stopRecording(reason = "taustalle")
        super.onPause()
    }

    override fun onStop() {
        started = false
        stopRecording(reason = "onStop")
        stopListening()
        event("Istunto taustalle")
        super.onStop()
    }

    override fun onDestroy() {
        recognizer.close()
        Whisper.releaseAfterWork(english)
        super.onDestroy()
    }

    private fun listen() {
        if (!started || captureState.stopping || captureState.closing || !modelReady || paused || microphone != null || !granted(Manifest.permission.RECORD_AUDIO)) return
        stall.reset()
        meter.text = "Odotetaan ääntä…"
        latestDecision = "Ei osumaa"
        decoding.text = "Odotetaan tunnistuspyyntöä…"
        event("Kuuntelu alkaa", detail = "Kameraprompti ${BuildConfig.VERSION_NAME}")
        val generation = epoch
        val source = mode
        transcript = Transcript()
        prompt.aligner?.resetPartial()
        val mic = Microphone(
            filming = source == Mode.RECORDING,
            streaming = streaming,
            onSpeech = { speech, now, level ->
                runOnUiThread {
                    if (generation == epoch) {
                        overlay.level(level)
                        checkStall(speech, now)
                    }
                }
            },
            onSnapshot = { if (generation == epoch) recognizer.submit(Request(it, generation, source)) },
            onMeter = { now, reading, silenced ->
                runOnUiThread {
                    if (generation == epoch) {
                        if (silenced) show("Mikrofoni ei välitä ääntä")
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
        show("●  Kuuntelee")
    }

    private fun stopListening() {
        prompt.setListening(false)
        overlay.level(0f)
        microphone?.stop()
        microphone = null
        epoch++
    }

    private fun togglePause() {
        paused = !paused
        overlay.paused(paused)
        event(if (paused) "Tekstitauko" else "Teksti jatkuu")
        if (paused) {
            stopListening()
            show("Teksti tauolla")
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
        overlay.progress()
        event("Käsin siirretty", detail = "sana=${aligner.position}")
    }

    private fun log(row: LogRow) = MeasurementLog.append(this, row.copy(session = session))

    private fun event(type: String, now: Long = SystemClock.elapsedRealtime(), detail: String = "") {
        val line = (prompt.aligner?.line ?: 0) + 1
        log(LogRow(type, mode, language, line, line, detail = detail,
            at = clock.unix(now), error = if (type.endsWith("virhe")) detail else ""))
    }

    private fun row(request: Request, result: Result?, type: String, line: Int): LogRow {
        val audio = request.snapshot
        val start = request.began
        val age = (start ?: SystemClock.elapsedRealtime()) - audio.audioEnd
        val window = audio.samples.size / 16L
        val at = if (type == "Tunnistus alkaa") checkNotNull(start) else SystemClock.elapsedRealtime()
        return LogRow(type, request.mode, language, line, line, audio.captureDelay, audio.audioEnd - sessionStart,
            at = clock.unix(at), decodeStartMs = start?.minus(sessionStart), recognizedMs = if (start == null) null else result?.finished?.minus(sessionStart),
            windowMs = window, heard = result?.recognition?.text.orEmpty(), partial = result?.recognition?.partial == true,
            error = result?.error.orEmpty(), id = "${request.epoch}-${audio.sequence}", rms = audio.rms,
            rate = audio.rate, channels = audio.channels, drops = audio.dropped,
            bufferMs = audio.bufferMs, ageMs = age,
            speechEndMs = audio.lastSpeech.takeIf { it > 0 }?.minus(sessionStart))
    }

    private fun rejected(request: Request, result: Result?, reason: String) {
        val line = (prompt.aligner?.line ?: 0) + 1
        log(row(request, result, "hylätty", line).copy(reason = reason,
            detail = result?.let { "toimitus_ms=${SystemClock.elapsedRealtime() - it.finished}" }.orEmpty()))
    }

    private fun recognize(request: Request): Result {
        val start = SystemClock.elapsedRealtime()
        val audio = request.snapshot
        if (expired(language, start - audio.audioEnd)) return Result(null, "vanha ääni", start, start)
        request.began = start
        val limit = if (streaming) 600L else 3000L
        val timer = DecodeTimer(start, limit)
        val watchdog = Runnable {
            val now = SystemClock.elapsedRealtime()
            if (timer.overdue(now, request.epoch == epoch)) {
                log(row(request, null, "aikakatkaisu", (prompt.aligner?.line ?: 0) + 1)
                    .copy(at = clock.unix(now), error = "tunnistus yhä kesken"))
                decoding.text = "Tunnistus viivästyy"
            }
        }
        // Enqueue the start on the worker before a fast result can return to the UI.
        log(row(request, null, "Tunnistus alkaa", request.lineAtDispatch))
        main.postDelayed(watchdog, limit)
        val attempt = runCatching {
            if (streaming) english.accept(request.epoch, audio.sequence, audio.samples)
            else Recognition(Whisper.transcribe(audio.samples, language))
        }
        val finished = SystemClock.elapsedRealtime()
        timer.finish()
        main.removeCallbacks(watchdog)
        return Result(attempt.getOrNull(), attempt.exceptionOrNull()?.toString(), start, finished)
    }

    private fun follow(request: Request, result: Result) {
        val now = SystemClock.elapsedRealtime()
        if (expired(language, now - request.snapshot.audioEnd)) {
            prompt.aligner?.resetPartial()
            val reason = when {
                result.error == "vanha ääni" -> "vanha ääni ennen tunnistusta"
                expired(language, result.finished - result.started) -> "tunnistus ylitti aikarajan"
                expired(language, result.finished - request.snapshot.audioEnd) -> "ääni vanheni käsittelyssä"
                else -> "toimitus käyttöliittymään viivästyi"
            }
            latestDecision = reason
            rejected(request, result, reason)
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
            overlay.heard.text = "Kuultu · ${update.shown}"
            if (update.progressed) {
                stall.progress()
                prompt.follow()
                overlay.progress()
            }
        }
        if (rejection != "sama tulos") {
            latestDecision = "${request.epoch}-${request.snapshot.sequence} $type ${rejection ?: aligner.reason}"
        }
        val data = row(request, result, type, previous + 1).copy(
            at = clock.unix(selected),
            newLine = aligner.line + 1, proposed = if (update == null) previous + 1 else aligner.proposed + 1,
            score = if (update == null) null else aligner.score, reason = rejection ?: aligner.reason,
            selectedMs = selected - sessionStart,
        )
        val word = aligner.position
        log(data.copy(detail = "sana=$word toimitus_ms=${now - result.finished}"))
        if (rejection != null && recognition != null) return
        decoding.text = "$type · ${result.finished - result.started} ms"
        prompt.refresh { drawn ->
            log(data.copy(type = "Piirto", at = clock.unix(drawn ?: SystemClock.elapsedRealtime()),
                heard = "", partial = false, drawnMs = drawn?.minus(sessionStart),
                detail = if (drawn == null) "sana=$word piirto korvautui" else "sana=$word"))
        }
    }

    private fun checkStall(speech: Boolean, now: Long) {
        if (microphone == null || prompt.aligner?.finished != false) return
        if (stall.update(now, speech)) event(LogRow.STALL, now, "sana=${prompt.aligner?.position} viimeisin=$latestDecision")
    }

    private fun bindCamera() {
        val view = preview ?: return
        if (!granted(Manifest.permission.CAMERA) || recording != null) return
        overlay.recordButton.isEnabled = false
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (isDestroyed || isFinishing || captureState.active) return@addListener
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
                overlay.recordButton.isEnabled = true
            } catch (error: Exception) {
                show("Kamera ei käynnistynyt. ${error.message}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @SuppressLint("MissingPermission")
    private fun toggleRecording() {
        if (captureState.active) return stopRecording()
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
        captureState.begin()
        overlay.recording(true)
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
                        overlay.elapsed(videoMs)
                        if (videoMs >= nextVideoMark) {
                            event("Video", detail = "kesto_ms=$videoMs äänen_tila=${stats.audioState}")
                            nextVideoMark = videoMs + 1000
                        }
                    }
                    if (recordEvent is VideoRecordEvent.Finalize) recordingEnded(recordEvent)
                }
        } catch (error: RuntimeException) {
            captureState.finalized()
            overlay.recording(false)
            event("Tallennusvirhe", detail = error.toString())
            stopListening()
            mode = Mode.PREVIEW
            listen()
            show("Tallennus ei käynnistynyt.")
            return
        }
    }

    private fun closeScreen() {
        if (captureState.active) stopRecording(close = true, reason = "sulje") else finish()
    }

    private fun stopRecording(close: Boolean = false, reason: String = "painike") {
        if (!captureState.stop(close)) return
        event("Lopetuspyyntö", detail = reason)
        overlay.recording(true, stopping = true)
        show("Viimeistellään videota…")
        recording?.stop()
    }

    private fun recordingEnded(event: VideoRecordEvent.Finalize) {
        recording = null
        captureState.finalized()
        val uri = event.outputResults.outputUri
        val duration = event.recordingStats.recordedDurationNanos / 1_000_000
        val inactive = event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE
        event(if (event.hasError()) "Tallennusvirhe" else "Tallennus päättyi",
            detail = "CameraX ${event.error} kesto_ms=$duration tiedosto=${uri != Uri.EMPTY} syy=${event.cause?.javaClass?.simpleName}")
        stopListening()
        mode = Mode.PREVIEW
        overlay.recording(false)
        if (paused) show("Teksti tauolla") else listen()
        if (uri != Uri.EMPTY) inspectVideo(uri)
        val message = when {
            uri == Uri.EMPTY || duration == 0L -> "Tallennusta ei syntynyt"
            inactive -> "Kamera sulkeutui · tarkista video"
            event.hasError() -> "Tallennusvirhe ${event.error} · tarkista video"
            else -> "Video tallennettu"
        }
        android.widget.Toast.makeText(applicationContext, message, android.widget.Toast.LENGTH_LONG).show()
        if (captureState.closing) finish()
    }

    /** Finalize can report an inactive source even when a playable partial file was saved. */
    private fun inspectVideo(uri: Uri) {
        val app = applicationContext
        val line = (prompt.aligner?.line ?: 0) + 1
        thread(name = "videon-tarkistus") {
            val check = runCatching {
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(app, uri)
                    val ms = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    val video = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                    val audio = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                    "kesto_ms=$ms video=$video ääni=$audio"
                } finally {
                    reader.release()
                }
            }
            MeasurementLog.append(app, LogRow("Videon tarkistus", Mode.RECORDING, language, line, line,
                session = session, at = clock.unix(SystemClock.elapsedRealtime()), detail = check.getOrDefault(""),
                error = check.exceptionOrNull()?.javaClass?.simpleName.orEmpty()))
        }
    }

    companion object {
        const val CAMERA = "kamera"
    }
}
