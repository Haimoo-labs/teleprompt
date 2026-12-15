package fi.kameraprompti

import androidx.camera.video.PcmInput
import androidx.camera.video.internal.encoder.InputBuffer
import java.nio.ByteBuffer
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class RecordingPcmTest {
    @Test fun copyCannotChangeTheVideoInputOrItsTimestamp() {
        val bytes = ByteBuffer.allocateDirect(12).apply { putInt(5); putInt(9); flip(); position(4) }
        var pts = 0L
        var sent = 0
        val source = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(InputBuffer::class.java)) { _, method, args ->
            when (method.name) {
                "getByteBuffer" -> bytes
                "setPresentationTimeUs" -> { pts = args!![0] as Long; null }
                "submit" -> { sent++; true }
                else -> error(method.name)
            }
        } as InputBuffer
        val tap = PcmInput(source, 48000, 2) { pcm, rate, channels, time ->
            assertTrue(pcm.isReadOnly)
            assertEquals(48000, rate)
            assertEquals(2, channels)
            assertEquals(9, pcm.int)
            assertEquals(1234L, time)
        }
        tap.setPresentationTimeUs(1234)
        assertTrue(tap.submit())
        assertEquals(1, sent)
        assertEquals(1234L, pts)
        assertEquals(4, bytes.position())
        assertEquals(8, bytes.limit())
    }
}
