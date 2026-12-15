package fi.kameraprompti.core

/**
 * Rajattu rengaspuskuri 16 kHz:n monoäänelle. Vanhin ääni ylikirjoitetaan,
 * joten tunnistin saa aina uusimman enintään [capacityMs] millisekunnin ikkunan.
 */
class AudioWindow(capacityMs: Int = MAX_MS) {
    init {
        require(capacityMs in 1..MAX_MS) { "Ikkuna on enintään $MAX_MS ms" }
    }

    private val ring = FloatArray(capacityMs * SAMPLES_PER_MS)
    private var write = 0

    var size = 0
        private set

    val capacity: Int get() = ring.size

    fun append(samples: FloatArray) {
        for (i in maxOf(0, samples.size - ring.size) until samples.size) {
            ring[write] = samples[i]
            write = (write + 1) % ring.size
        }
        size = minOf(ring.size, size + samples.size)
    }

    fun snapshot(): FloatArray {
        val start = (write - size + ring.size) % ring.size
        return FloatArray(size) { ring[(start + it) % ring.size] }
    }

    fun clear() {
        write = 0
        size = 0
    }

    companion object {
        const val MAX_MS = 3_000
        const val SAMPLES_PER_MS = PcmConverter.OUTPUT_RATE / 1000
    }
}
