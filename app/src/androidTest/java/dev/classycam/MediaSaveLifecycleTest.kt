package dev.classycam

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSaveLifecycleTest {
    @Test fun publishedFileIsIndexedEvenWhenCallerIsCancelled() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var indexed: String? = null
        val save = launch {
            finishMediaSave({
                entered.complete(Unit)
                release.await()
                "published-uri"
            }) { indexed = it }
        }
        try {
            withTimeout(5_000) { entered.await() }
            save.cancel()
            release.complete(Unit)
            withTimeout(5_000) { save.join() }
            assertEquals("published-uri", indexed)
        } finally {
            // Don't strand a non-cancellable save if the failure was an assertion or timeout.
            release.complete(Unit)
        }
    }
}
