package fi.kameraprompti

import android.content.Context
import fi.kameraprompti.core.Recognition
import fi.kameraprompti.core.Words
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

/** One recognizer per script, confined to the recognition thread. */
class English {
    private var handle = 0L
    private var lastSequence = -1L
    private var lastEpoch = -1

    fun load(context: Context, script: String) {
        System.loadLibrary("stream")
        val dir = File(context.noBackupFilesDir, "vosk-model-small-en-us-0.15")
        if (!dir.exists()) {
            val tmp = File(context.noBackupFilesDir, "english.tmp")
            tmp.deleteRecursively()
            ZipInputStream(context.assets.open("english.zip")).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    require(entry.name.startsWith(dir.name + "/"))
                    val file = File(tmp, entry.name.substringAfter('/'))
                    require(file.canonicalPath.startsWith(tmp.canonicalPath + "/"))
                    file.parentFile?.mkdirs()
                    file.outputStream().use { zip.copyTo(it) }
                }
            }
            check(tmp.renameTo(dir)) { "Englannin mallin purku epäonnistui." }
        }
        val phrases = Words.grammar(script)
        handle = open(dir.absolutePath, JSONArray(phrases).toString())
        check(handle != 0L) { "Englannin puhemalli ei latautunut." }
    }

    fun accept(epoch: Int, sequence: Long, samples: FloatArray): Recognition {
        val reset = epoch != lastEpoch || sequence != lastSequence + 1
        val pcm = ShortArray(samples.size) { (samples[it] * 32768).toInt().coerceIn(-32768, 32767).toShort() }
        val json = JSONObject(checkNotNull(feed(handle, pcm, reset)))
        lastSequence = sequence
        lastEpoch = epoch
        val partial = json.has("partial")
        return Recognition(json.getString(if (partial) "partial" else "text").trim(), partial)
    }

    fun release() {
        if (handle != 0L) close(handle)
        handle = 0
    }

    private external fun open(dir: String, grammar: String): Long
    private external fun feed(handle: Long, pcm: ShortArray, reset: Boolean): String?
    private external fun close(handle: Long)
}
