package fi.kameraprompti

import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LatestOnlyTest {
    @Test
    fun newestRequestReplacesPendingAndOnlyOneRuns() = runTest {
        val started = mutableListOf<Int>()
        val delivered = mutableListOf<Int>()
        var running = 0
        var mostRunning = 0
        val runner = LatestOnly<Int, Int>(
            this,
            EmptyCoroutineContext,
            isCurrent = { true },
            work = {
                started += it
                running++
                mostRunning = maxOf(mostRunning, running)
                delay(1_000)
                running--
                it
            },
            deliver = { _, result -> delivered += result },
        )
        runner.submit(1)
        runCurrent()
        for (request in 2..5) runner.submit(request)
        advanceUntilIdle()

        assertEquals(listOf(1, 5), started)
        assertEquals(listOf(1, 5), delivered)
        assertEquals(1, mostRunning)
        runner.close()
    }

    @Test
    fun staleResultIsDropped() = runTest {
        var epoch = 0
        val delivered = mutableListOf<Int>()
        val runner = LatestOnly<Int, Int>(
            this,
            EmptyCoroutineContext,
            isCurrent = { it == epoch },
            work = {
                delay(1_000)
                it
            },
            deliver = { _, result -> delivered += result },
        )
        runner.submit(0)
        runCurrent()
        epoch = 1
        advanceUntilIdle()
        assertEquals(emptyList<Int>(), delivered)
        runner.close()
    }
}

class StreamQueueTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun burstKeepsContiguousTailAndReportsDrops() = runTest {
        val delivered = mutableListOf<Int>()
        val dropped = mutableListOf<Int>()
        val runner = LatestOnly<Int, Int>(this, EmptyCoroutineContext, { true },
            { delay(100); it }, { _, result -> delivered += result }, capacity = 3,
            discarded = { item, _ -> dropped += item })
        runner.submit(1)
        runCurrent()
        for (request in 2..6) runner.submit(request)
        advanceUntilIdle()
        assertEquals(listOf(1, 4, 5, 6), delivered)
        assertEquals(listOf(2, 3), dropped)
        runner.close()
    }
}
