package fi.kameraprompti.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Muuntaa 16-bittisen lomitetun PCM:n 16 kHz:n monofloatiksi välille [-1, 1].
 * Muunnin on tilallinen: peräkkäiset palat muodostavat yhtenäisen signaalin.
 * Uudelleennäytteistys käyttää ikkunoitua sinc-suodinta, joka estää laskostumisen.
 */
class PcmConverter(private val inputRate: Int, private val channels: Int) {
    init {
        require(inputRate >= OUTPUT_RATE) { "Näytteenottotaajuus $inputRate on liian pieni" }
        require(channels == 1 || channels == 2) { "Vain mono tai stereo" }
    }

    private val step = inputRate.toDouble() / OUTPUT_RATE
    private val cutoff = if (inputRate == OUTPUT_RATE) 0.5 else 0.45 * OUTPUT_RATE / inputRate
    // 48 kHz and 44.1 kHz repeat the same 1 or 160 filter phases.
    private val phases = when (inputRate) { 48000 -> 1; 44100 -> 160; else -> 0 }
    private val filters = Array(phases) { phase ->
        DoubleArray(2 * HALF_TAPS) { kernel((phase * inputRate % OUTPUT_RATE).toDouble() / OUTPUT_RATE + HALF_TAPS - 1 - it) }
    }
    private var history = FloatArray(0)
    private var historyStart = 0L
    private var produced = 0L

    /** [length] on puskurin käytettyjen arvojen määrä (ei kehysten). */
    fun convert(pcm: ShortArray, length: Int = pcm.size): FloatArray {
        val frames = length / channels
        val mono = FloatArray(frames) { frame ->
            var sum = 0f
            for (channel in 0 until channels) sum += pcm[frame * channels + channel] / 32768f
            sum / channels
        }
        if (inputRate == OUTPUT_RATE) return mono

        val data = FloatArray(history.size + mono.size)
        history.copyInto(data)
        mono.copyInto(data, history.size)
        val end = historyStart + data.size

        val out = FloatArray((frames / step).toInt() + 2 + HALF_TAPS)
        var count = 0
        while (count < out.size) {
            val position = produced * step
            val center = floor(position).toLong()
            if (center + HALF_TAPS >= end) break
            var value = 0.0
            var weights = 0.0
            val filter = if (phases == 0) null else filters[(produced % phases).toInt()]
            for (index in center - HALF_TAPS + 1..center + HALF_TAPS) {
                val distance = position - index
                val weight = filter?.get((index - center).toInt() + HALF_TAPS - 1) ?: kernel(distance)
                weights += weight
                if (index >= historyStart) value += data[(index - historyStart).toInt()] * weight
            }
            out[count++] = (value / weights).toFloat().coerceIn(-1f, 1f)
            produced++
        }

        val keepFrom = (floor(produced * step).toLong() - HALF_TAPS).coerceIn(historyStart, end)
        history = data.copyOfRange(min((keepFrom - historyStart).toInt(), data.size), data.size)
        historyStart = keepFrom
        return out.copyOf(count)
    }

    private fun kernel(distance: Double): Double {
        val x = 2 * cutoff * distance
        val sinc = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)
        val window = 0.5 + 0.5 * cos(PI * distance / HALF_TAPS)
        return sinc * window
    }

    companion object {
        const val OUTPUT_RATE = 16_000
        private const val HALF_TAPS = 24
    }
}
