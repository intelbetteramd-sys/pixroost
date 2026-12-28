package app.pixroost.desktop.video

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Observe the initial binding before any content is read. Revocation cancels the entire operation. */
internal object VideoSelection {
    suspend fun <T> whileValid(valid: Flow<Boolean>, block: suspend () -> AppResult<T>): AppResult<T> = coroutineScope {
        val admitted = CompletableDeferred<Unit>()
        val revoked = CompletableDeferred<Unit>()
        val operation = async {
            admitted.await()
            currentCoroutineContext().ensureActive()
            block()
        }
        val observer = launch(start = CoroutineStart.UNDISPATCHED) {
            valid.first { current ->
                if (current) admitted.complete(Unit)
                !current
            }
            revoked.complete(Unit)
            operation.cancel()
        }
        try {
            operation.await()
        } catch (cancelled: CancellationException) {
            currentCoroutineContext().ensureActive()
            if (!revoked.isCompleted) throw cancelled
            AppResult.Failure(NotFoundError())
        } finally {
            observer.cancel()
        }
    }
}
