package fi.kameraprompti.core

import kotlin.math.sqrt

/** Yksinkertainen puheen tunnistus energiasta. Taustakohinan taso seurataan mukautuvasti. */
class VoiceGate {
    private var noise = 0.002f
    var level = 0f
        private set

    fun isSpeech(samples: FloatArray): Boolean {
        if (samples.isEmpty()) return false
        var sum = 0.0
        for (sample in samples) sum += sample * sample
        val rms = sqrt(sum / samples.size).toFloat()
        level = rms
        val speech = rms > maxOf(MIN_LEVEL, noise * 3f)
        // Kohinataso laskee nopeasti ja nousee hitaasti, jottei puhe nosta sitä.
        if (!speech) noise = if (rms < noise) noise * 0.7f + rms * 0.3f else minOf(MAX_NOISE, noise * 1.005f)
        return speech
    }

    private companion object {
        const val MIN_LEVEL = 0.0025f
        const val MAX_NOISE = 0.03f
    }
}
