package fi.kameraprompti

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaRecorder
import android.os.SystemClock
import fi.kameraprompti.core.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.sqrt

class Snapshot(
    val samples: FloatArray, val audioEnd: Long, val captureDelay: Long, val sequence: Long,
    val rms: Double, val rate: Int, val channels: Int, val lastSpeech: Long, val dropped: Int, val bufferMs: Long,
)

/** Only preview opens AudioRecord. While filming, consume a bounded copy of the encoder input. */
class Microphone(
    private val filming: Boolean,
    private val streaming: Boolean,
    private val onSpeech: (Boolean, Long, Float) -> Unit,
    private val onSnapshot: (Snapshot) -> Unit,
    private val onMeter: (Long, String, Boolean) -> Unit,
    private val onError: (String) -> Unit,
) {
    private class Packet(val pcm: ShortArray, val rate: Int, val channels: Int, val end: Long, val dropped: Int)
    private val packets = ArrayBlockingQueue<Packet>(8)
    @Volatile private var running = true
    @Volatile var silenced = false
    private var dropped = 0

    fun start() {
        thread(name = "fi-mikrofoni") {
            try {
                if (filming) camera() else preview()
            } catch (error: RuntimeException) {
                if (running) onError("Mikrofoni keskeytyi. ${error.message}")
            }
        }
    }

    fun stop() { running = false }

    fun offer(data: ByteBuffer, rate: Int, channels: Int, startUs: Long) {
        if (!running || !filming || rate <= 0 || channels <= 0) return
        val input = data.order(ByteOrder.nativeOrder()).asShortBuffer()
        val pcm = ShortArray(input.remaining())
        input.get(pcm)
        val endUs = startUs + pcm.size * 1_000_000L / (rate * channels)
        val age = ((System.nanoTime() / 1000 - endUs) / 1000).coerceAtLeast(0)
        if (packets.remainingCapacity() == 0) {
            dropped += packets.size
            packets.clear()
        }
        packets.offer(Packet(pcm, rate, channels, SystemClock.elapsedRealtime() - age, dropped))
    }

    private fun camera() {
        var stream: Stream? = null
        while (running) {
            val packet = packets.poll(1, TimeUnit.SECONDS)
            if (packet == null) {
                if (running) onMeter(SystemClock.elapsedRealtime(), "Kamerasta ei tullut ääntä", true)
                continue
            }
            if (stream == null || stream.rate != packet.rate || stream.channels != packet.channels ||
                stream.drops != packet.dropped) {
                stream = Stream(packet.rate, packet.channels, packet.dropped)
            }
            stream.add(packet.pcm, packet.pcm.size, packet.end)
        }
    }

    @SuppressLint("MissingPermission")
    private fun open(): Pair<AudioRecord, Int> {
        for (rate in intArrayOf(48_000, 44_100, 16_000)) {
            val minimum = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minimum <= 0) continue
            val record = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minimum, rate / 5 * 2))
            if (record.state == AudioRecord.STATE_INITIALIZED) return record to rate
            record.release()
        }
        error("Mikrofonia ei voitu avata.")
    }

    private fun preview() {
        val (record, rate) = open()
        try {
            if (!running) return
            record.startRecording()
            val stream = Stream(rate, 1, 0)
            val buffer = ShortArray(rate / 50)
            val timestamp = AudioTimestamp()
            var frames = 0L
            var checkAt = 0L
            while (running) {
                val count = record.read(buffer, 0, buffer.size)
                check(count > 0) { "Lukuvirhe $count" }
                frames += count
                val now = SystemClock.elapsedRealtime()
                if (now >= checkAt) {
                    checkAt = now + 1000
                    silenced = record.activeRecordingConfiguration?.isClientSilenced == true
                }
                val end = if (record.getTimestamp(timestamp, AudioTimestamp.TIMEBASE_BOOTTIME) == AudioRecord.SUCCESS) {
                    timestamp.nanoTime / 1_000_000L + (frames - timestamp.framePosition) * 1000L / rate
                } else now
                stream.add(buffer, count, minOf(end, now))
            }
        } finally {
            record.release()
        }
    }

    private var sequence = 0L

    private inner class Stream(val rate: Int, val channels: Int, val drops: Int) {
        private val converter = PcmConverter(rate, channels)
        private val window = AudioWindow()
        private val gate = VoiceGate()
        private var lastSpeech = 0L
        private var since = 0
        private var checkAt = SystemClock.elapsedRealtime() + 1000
        private var peak = 0
        private var speechFrames = 0
        private var requests = 0

        init { sequence++ } // A format change or lost packet breaks streaming continuity.

        fun add(buffer: ShortArray, count: Int, end: Long) {
            val samples = converter.convert(buffer, count)
            window.append(samples)
            since += samples.size
            val speech = gate.isSpeech(samples)
            if (speech) { lastSpeech = end; speechFrames++ }
            onSpeech(speech, end, gate.level)
            for (i in 0 until count) peak = maxOf(peak, abs(buffer[i].toInt()))
            val now = SystemClock.elapsedRealtime()
            if (now >= checkAt) {
                onMeter(now, meterReading(peak, speechFrames, requests, silenced) + " · $rate Hz × $channels · hävikki $drops", silenced)
                peak = 0
                speechFrames = 0
                requests = 0
                checkAt = now + 1000
            }
            // Stream every sample, including pauses. Only Whisper needs overlapping windows.
            if (streaming) {
                if (since < 1280) return
            } else if (since < 4000 || window.size < 8000 || lastSpeech == 0L || end - lastSpeech >= 600) return
            requests++
            since = 0
            val clip = window.snapshot()
            if (streaming) window.clear()
            var energy = 0.0
            var maximum = 0f
            for (x in clip) {
                energy += x * x
                maximum = maxOf(maximum, abs(x))
            }
            if (!streaming && maximum > 0.0055f && maximum < 0.25f) {
                val gain = minOf(4f, 0.25f / maximum)
                for (i in clip.indices) clip[i] *= gain
            }
            val buffered = clip.size / 16L + packets.sumOf { it.pcm.size * 1000L / it.rate / it.channels }
            onSnapshot(Snapshot(clip, end, (now - end).coerceAtLeast(0), ++sequence,
                sqrt(energy / clip.size), rate, channels, lastSpeech, drops, buffered))
        }
    }
}
