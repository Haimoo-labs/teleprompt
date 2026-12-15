package fi.kameraprompti

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One worker. Keep short contiguous chunks for Vosk, only the newest full window for Whisper. */
class LatestOnly<I, O>(
    scope: CoroutineScope,
    worker: CoroutineContext,
    isCurrent: (I) -> Boolean,
    work: suspend (I) -> O,
    deliver: (I, O) -> Unit,
    capacity: Int = 1,
    discarded: (I, O?) -> Unit = { _, _ -> },
) {
    private val pending = Channel<I>(capacity, BufferOverflow.DROP_OLDEST) { discarded(it, null) }
    private val job = scope.launch {
        for (request in pending) {
            if (!isCurrent(request)) {
                discarded(request, null)
                continue
            }
            try {
                val result = withContext(worker) { work(request) }
                if (isCurrent(request)) deliver(request, result) else discarded(request, result)
            } catch (cancelled: CancellationException) {
                discarded(request, null)
                throw cancelled
            }
        }
    }

    /** Turvallinen kutsua mistä tahansa säikeestä. */
    fun submit(request: I) {
        pending.trySend(request)
    }

    fun close() {
        pending.cancel()
        job.cancel()
    }
}
