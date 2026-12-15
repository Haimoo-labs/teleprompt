package fi.kameraprompti

import android.content.res.AssetManager
import fi.kameraprompti.core.Language
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher

/** Yksi malli koko prosessille. [load] ja [transcribe] ajetaan vain [dispatcher]-säikeessä. */
object Whisper {
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "fi-tunnistus") }
    val dispatcher = executor.asCoroutineDispatcher()
    fun releaseAfterWork(english: English) { executor.execute { english.release() } }

    /** Kolmen sekunnin ikkunaan riittävä enkooderin konteksti (täysi arvo 1500 = 30 s). */
    private const val AUDIO_CONTEXT = 512
    private const val MIN_SAMPLES = 17_600
    private var handle = 0L

    fun load(assets: AssetManager) {
        if (handle != 0L) return
        val features = File("/proc/cpuinfo").readText()
        check("asimddp" in features && "asimdhp" in features) { "Suoritin ei tue ARMv8.2 dotprod -käskyjä." }
        System.loadLibrary("prompti")
        handle = open(assets)
        check(handle != 0L) { "Puhemalli puhe.bin ei latautunut." }
    }

    fun transcribe(samples: FloatArray, language: Language): String {
        val input = if (samples.size < MIN_SAMPLES) samples.copyOf(MIN_SAMPLES) else samples
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val bytes = checkNotNull(decode(handle, input, language.whisperCode, AUDIO_CONTEXT, threads)) {
            "Tunnistus epäonnistui."
        }
        return String(bytes, Charsets.UTF_8).trim()
    }

    private external fun open(assets: AssetManager): Long

    private external fun decode(
        handle: Long,
        samples: FloatArray,
        language: String,
        audioContext: Int,
        threads: Int,
    ): ByteArray?
}
