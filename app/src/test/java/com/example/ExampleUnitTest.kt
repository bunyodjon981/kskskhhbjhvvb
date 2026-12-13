package com.example

import com.example.util.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun runCatchingCancellable_returnsFailureForRegularException() {
        val result = runCatchingCancellable<String> {
            throw IllegalStateException("network failed")
        }
        assertTrue(result.isFailure)
        assertEquals("network failed", result.exceptionOrNull()?.message)
    }

    @Test
    fun runCatchingCancellable_rethrowsCancellationExceptionOnJobCancel() = runTest {
        val started = CompletableDeferred<Unit>()
        var caughtByResult = false

        val job = launch {
            runCatchingCancellable {
                started.complete(Unit)
                CompletableDeferred<Unit>().await()
            }.onFailure {
                caughtByResult = true
            }
        }

        started.await()
        job.cancel()
        job.join()

        assertTrue(job.isCancelled)
        assertEquals(false, caughtByResult)
    }

    @Test(expected = CancellationException::class)
    fun runCatchingCancellable_rethrowsDirectCancellationException() {
        runCatchingCancellable {
            throw CancellationException("cancelled")
        }
    }
}
