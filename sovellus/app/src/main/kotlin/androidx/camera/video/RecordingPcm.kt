@file:Suppress("RestrictedApi")

package androidx.camera.video

import androidx.camera.core.impl.utils.futures.Futures
import androidx.camera.video.internal.encoder.AudioEncoderConfig
import androidx.camera.video.internal.encoder.Encoder
import androidx.camera.video.internal.encoder.EncoderImpl
import androidx.camera.video.internal.encoder.InputBuffer
import com.google.common.util.concurrent.ListenableFuture
import java.nio.ByteBuffer
import java.util.concurrent.Executor

// CameraX 1.4.1 fills the PCM16 buffer before setting its timestamp. Recheck when upgrading.
internal fun Recorder.Builder.sharePcm(copy: (ByteBuffer, Int, Int, Long) -> Unit): Recorder.Builder =
    setAudioEncoderFactory { executor, config ->
        val audio = config as AudioEncoderConfig
        object : EncoderImpl(executor, config) {
            private val source = super.getInput() as Encoder.ByteBufferInput
            private val shared = object : Encoder.ByteBufferInput by source {
                override fun acquireBuffer(): ListenableFuture<InputBuffer> =
                    Futures.transform(source.acquireBuffer(), { input ->
                        PcmInput(input, audio.sampleRate, audio.channelCount, copy)
                    }, Executor { it.run() })
            }
            override fun getInput(): Encoder.EncoderInput = shared
        }
    }

internal class PcmInput(
    private val source: InputBuffer, private val rate: Int, private val channels: Int,
    private val copy: (ByteBuffer, Int, Int, Long) -> Unit,
) : InputBuffer by source {
    override fun setPresentationTimeUs(timeUs: Long) {
        source.setPresentationTimeUs(timeUs)
        // The recognizer never owns or changes CameraX's buffer or clock.
        copy(source.byteBuffer.asReadOnlyBuffer(), rate, channels, timeUs)
    }
}
