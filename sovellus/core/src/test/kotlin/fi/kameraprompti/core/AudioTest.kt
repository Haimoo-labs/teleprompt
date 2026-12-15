package fi.kameraprompti.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioTest {
    @Test
    fun resamplesToSixteenKilohertz() {
        for (rate in listOf(48_000, 44_100)) {
            for (channels in 1..2) {
                val converter = PcmConverter(rate, channels)
                val chunk = ShortArray(rate / 10 * channels) { 8192 }
                var total = 0
                repeat(10) { total += converter.convert(chunk).size }
                assertTrue(abs(total - 16_000) <= 16, "$rate/$channels: $total")
            }
        }
    }

    @Test
    fun mixesStereoChannels() {
        val pcm = ShortArray(9_600) { if (it % 2 == 0) 16384 else 0 }
        val out = PcmConverter(48_000, 2).convert(pcm)
        assertEquals(0.25f, out[out.size / 2], 0.01f)
    }

    @Test
    fun keepsAmplitudeInRange() {
        val pcm = ShortArray(44_100) { if ((it / 50) % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
        val out = PcmConverter(44_100, 1).convert(pcm)
        assertTrue(out.all { it in -1f..1f })
        assertTrue(out.any { it > 0.9f })
    }

    @Test
    fun windowIsBoundedAndKeepsNewestAudio() {
        val window = AudioWindow()
        var next = 0
        repeat(1_000) {
            window.append(FloatArray(1_600) { (next++).toFloat() })
            assertTrue(window.size <= 3 * PcmConverter.OUTPUT_RATE)
        }
        val snapshot = window.snapshot()
        assertEquals(48_000, snapshot.size)
        assertEquals((next - 48_000).toFloat(), snapshot.first())
        assertEquals((next - 1).toFloat(), snapshot.last())
    }

    @Test
    fun oversizedAppendKeepsTail() {
        val window = AudioWindow(1)
        window.append(FloatArray(100) { it.toFloat() })
        assertEquals(84f, window.snapshot().first())
        assertEquals(99f, window.snapshot().last())
    }

    @Test
    fun voiceGateSeparatesSpeechFromSilence() {
        val gate = VoiceGate()
        repeat(50) { assertTrue(!gate.isSpeech(FloatArray(320) { 0.001f })) }
        assertTrue(gate.isSpeech(FloatArray(320) { if (it % 2 == 0) 0.1f else -0.1f }))
    }
}

class ResamplingTest {
    @kotlin.test.Test fun streamingMatchesContinuousAudio() {
        for (rate in listOf(44100, 48000)) {
            val wave = ShortArray(rate) { (14000 * kotlin.math.sin(it * 2 * kotlin.math.PI * 440 / rate)).toInt().toShort() }
            val single = PcmConverter(rate, 1).convert(wave)
            val split = PcmConverter(rate, 1)
            val frames = wave.asList().chunked(1024).flatMap { split.convert(it.toShortArray()).asList() }
            kotlin.test.assertEquals(single.size, frames.size)
            for (i in 20 until single.size) {
                kotlin.test.assertEquals(single[i], frames[i])
                val expected = 14000 / 32768.0 * kotlin.math.sin(i * 2 * kotlin.math.PI * 440 / 16000)
                kotlin.test.assertEquals(expected.toFloat(), single[i], 0.001f)
            }
        }
    }
}
