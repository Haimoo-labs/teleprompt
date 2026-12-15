package fi.kameraprompti

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Intent
import android.provider.Settings
import fi.kameraprompti.core.videoOutcome
import fi.kameraprompti.core.audioWarning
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

    private val prefs by lazy { getSharedPreferences(MainActivity.PREFERENCES, MODE_PRIVATE) }
    private val countdown by lazy { TakeCountdown(main, overlay::countdown, ::startRecording) }
    private var binding = false
    private var audioFault = false
    private var trackWarning = ""
    private var loading = false
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        connect()
    }

    private fun connect() {
        val missing = when {
            !granted(Manifest.permission.RECORD_AUDIO) -> "Mikrofonilupa puuttuu"
            useCamera && !granted(Manifest.permission.CAMERA) -> "Kameralupa puuttuu"
            else -> null
        }
        if (missing != null) {
            overlay.ready(false)
            overlay.notice(missing, "Avaa asetukset") {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
            return
        }
        if (captureState.active || countdown.running) return
        overlay.notice()
        if (useCamera && videoCapture == null && !binding) bindCamera()
        if (!modelReady && !loading) loadModel()
        overlay.ready(modelReady && videoCapture != null)
        listen()
    }

    override fun onResume() {
        super.onResume()
        connect()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useCamera = intent.getBooleanExtra(CAMERA, true)
        mode = if (useCamera) Mode.PREVIEW else Mode.PROMPTER
        language = Language.fromCode(prefs.getString(MainActivity.LANGUAGE, null))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val script = prefs.getString(MainActivity.SCRIPT, MainActivity.DEMO) ?: MainActivity.DEMO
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
        restoreResult()
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (useCamera) add(Manifest.permission.CAMERA)
        }
        if (!needed.all(::granted)) {
            permissions.launch(needed.toTypedArray())
        }
    }

    private fun loadModel() {
        loading = true
        val script = prefs.getString(MainActivity.SCRIPT, MainActivity.DEMO) ?: MainActivity.DEMO
        show("Ladataan puhemallia…")
        lifecycleScope.launch {
            val error = withContext(Whisper.dispatcher) {
                runCatching { if (streaming) english.load(applicationContext, script) else Whisper.load(assets) }.exceptionOrNull()
            }
            loading = false
            if (error == null) {
                modelReady = true
                overlay.ready(videoCapture != null)
                listen()
            } else {
                event("Mallivirhe", detail = error.toString())
                overlay.details.text = error.toString()
                show("Malli ei ole valmis")
                overlay.notice("Puhemalli ei latautunut", "Yritä uudelleen", ::connect)
            }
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
            initialWord = prefs.getInt(MainActivity.START, 0),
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
    }

    override fun onPause() {
        countdown.cancel()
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
        if (countdown.running || !started || captureState.stopping || captureState.closing || !modelReady ||
            paused || microphone != null || !granted(Manifest.permission.RECORD_AUDIO)) return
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
                        if (source != Mode.RECORDING && (!useCamera || granted(Manifest.permission.CAMERA))) {
                            overlay.signal(audioWarning(silenced, false))
                        } else if (source == Mode.RECORDING && trackWarning.isEmpty()) {
                            overlay.signal(if (silenced) "Seuranta ei saa ääntä" else "")
                        }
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
                        overlay.details.text = message
                        show("Kuuntelu keskeytyi")
                        overlay.notice("Mikrofoni ei vastaa", "Yritä uudelleen") {
                            overlay.notice()
                            listen()
                        }
                    }
                }
            },
        )
        microphone = mic
        prompt.setListening(true)
        mic.start()
        show(if (prompt.aligner?.finished == true) "Teksti luettu" else "●  Kuuntelee")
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
        if (delta == CameraOverlay.RESET) aligner.startAt(0) else aligner.moveTo(aligner.line + delta)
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
        if (request.mode == Mode.RECORDING && !captureState.confirmed)
            return rejected(request, result, "kamera käynnistyy")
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
        if (recognition == null) {
            overlay.details.text = result.error
            show("Seuranta epävarma")
        }
        if (update != null) {
            overlay.heard.text = "Kuultu · ${update.shown}"
            if (update.progressed) {
                stall.progress()
                show("●  Kuuntelee")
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
        if (stall.update(now, speech)) {
            show("Etsii lukukohtaa")
            event(LogRow.STALL, now, "sana=${prompt.aligner?.position} viimeisin=$latestDecision")
        }
    }

    private fun bindCamera() {
        val view = preview ?: return
        if (!granted(Manifest.permission.CAMERA) || recording != null) return
        if (binding) return
        binding = true
        videoCapture = null
        overlay.ready(false)
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            binding = false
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
                overlay.ready(modelReady && granted(Manifest.permission.RECORD_AUDIO))
            } catch (error: Exception) {
                event("Kameravirhe", detail = error.toString())
                overlay.details.text = error.toString()
                overlay.notice("Kamera ei käynnistynyt", "Yritä uudelleen", ::connect)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun cancelCountdown() {
        if (countdown.cancel()) listen()
    }

    private fun toggleRecording(newTake: Boolean) {
        if (countdown.running) return cancelCountdown()
        if (captureState.active) return stopRecording()
        if (videoCapture == null || !modelReady) return
        stopListening()
        paused = false
        overlay.prepareTake(newTake)
        show("Valmis")
        countdown.start(overlay.settings.delay)
    }

    @SuppressLint("MissingPermission")
    private fun startRecording() {
        if (!granted(Manifest.permission.RECORD_AUDIO) || !granted(Manifest.permission.CAMERA)) return connect()
        val capture = videoCapture ?: return
        audioFault = false
        trackWarning = ""
        overlay.notice()
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Kameraprompti-${System.currentTimeMillis()}")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Kameraprompti")
        }
        val options = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values)
            .build()
        mode = Mode.RECORDING
        nextVideoMark = 0L
        captureState.begin()
        overlay.recording(true)
        event("Tallennuspyyntö")
        // Attach the PCM consumer before CameraX can send its first buffer.
        listen()
        try {
            recording = capture.output.prepareRecording(this, options)
                .withAudioEnabled()
                .start(ContextCompat.getMainExecutor(this)) { recordEvent ->
                    val stats = recordEvent.recordingStats.audioStats
                    if (recordEvent is VideoRecordEvent.Start && !captureState.stopping) {
                        captureState.started()
                        overlay.confirmed()
                        event("Tallennus alkoi")
                    }
                    val silenced = stats.audioState == AudioStats.AUDIO_STATE_SOURCE_SILENCED
                    microphone?.silenced = silenced
                    val warning = audioWarning(silenced, stats.hasError())
                    if (trackWarning != warning) {
                        trackWarning = warning
                        overlay.notice(warning)
                        if (warning.isNotEmpty()) {
                            audioFault = true
                            event("Ääniraitavirhe", detail = "CameraX ${stats.audioState}")
                        }
                    }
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
            overlay.details.text = error.toString()
            overlay.notice("Tallennus ei käynnistynyt", "Yritä uudelleen") { toggleRecording(true) }
            return
        }
    }

    private fun closeScreen() {
        if (countdown.running) return cancelCountdown()
        if (captureState.active) stopRecording(close = true, reason = "sulje") else finish()
    }

    private fun stopRecording(close: Boolean = false, reason: String = "painike") {
        if (!captureState.stop(close)) return
        event("Lopetuspyyntö", detail = reason)
        overlay.recording(true, stopping = true)
        stopListening()
        show("Tallennus päättyy")
        recording?.stop()
    }

    private fun recordingEnded(event: VideoRecordEvent.Finalize) {
        recording = null
        captureState.stop()
        overlay.recording(true, stopping = true)
        val uri = event.outputResults.outputUri
        val duration = event.recordingStats.recordedDurationNanos / 1_000_000
        event(if (event.hasError()) "Tallennusvirhe" else "Tallennus päättyi",
            detail = "CameraX ${event.error} kesto_ms=$duration tiedosto=${uri != Uri.EMPTY} syy=${event.cause?.javaClass?.simpleName}")
        stopListening()
        val app = applicationContext
        val line = (prompt.aligner?.line ?: 0) + 1
        val fault = audioFault
        // An inactive camera can still leave a playable partial file. Check both tracks.
        thread(name = "videon-tarkistus") {
            var ms: Long? = null
            var video = false
            var audio = false
            val check = runCatching {
                if (uri != Uri.EMPTY) {
                    val reader = MediaMetadataRetriever()
                    try {
                        reader.setDataSource(app, uri)
                        video = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
                        audio = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                        ms = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    } finally {
                        reader.release()
                    }
                }
            }
            val detail = "CameraX ${event.error} kesto_ms=$ms video=$video ääni=$audio"
            MeasurementLog.append(app, LogRow("Videon tarkistus", Mode.RECORDING, language, line, line,
                session = session, at = clock.unix(SystemClock.elapsedRealtime()), detail = detail,
                error = check.exceptionOrNull()?.javaClass?.simpleName.orEmpty()))
            val message = if (uri == Uri.EMPTY) "Tallennusta ei syntynyt"
                else videoOutcome(ms, video, audio, event.hasError(), fault) + (ms?.let { " · " + durationText(it) } ?: "")
            if (uri != Uri.EMPTY) prefs.edit().putString("tulos", message).putString("video", uri.toString()).apply()
            main.post {
                captureState.finalized()
                if (isDestroyed) return@post
                mode = Mode.PREVIEW
                overlay.details.text = detail
                if (uri == Uri.EMPTY) overlay.notice(message, "Yritä uudelleen") { toggleRecording(true) }
                else overlay.notice()
                overlay.recording(false)
                restoreResult()
                if (captureState.closing) finish() else if (paused) show("Teksti tauolla") else listen()
            }
        }
    }

    private fun restoreResult() {
        if (!useCamera) return
        val message = prefs.getString("tulos", null) ?: return
        val uri = Uri.parse(prefs.getString("video", "").orEmpty())
        overlay.saved(message, if (uri == Uri.EMPTY) null else ({
            try {
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } catch (error: RuntimeException) {
                overlay.details.text = error.toString()
                overlay.notice("Videota ei voitu avata")
            }
        }))
    }

    companion object {
        const val CAMERA = "kamera"
    }
}

internal class TakeCountdown(
    private val main: Handler,
    private val display: (Int) -> Unit,
    private val record: () -> Unit,
) : Runnable {
    private var seconds = 0
    val running get() = seconds > 0

    fun start(delay: Int) {
        seconds = delay
        display(seconds)
        if (running) main.postDelayed(this, 1000) else record()
    }

    override fun run() {
        if (running) start(seconds - 1)
    }

    fun cancel(): Boolean {
        if (!running) return false
        main.removeCallbacks(this)
        seconds = 0
        display(0)
        return true
    }
}
