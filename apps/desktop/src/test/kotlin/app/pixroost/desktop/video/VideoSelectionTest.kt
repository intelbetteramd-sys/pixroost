package app.pixroost.desktop.video

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoSelectionTest {
    @Test
    fun `initial denial prevents even the first block`() = runBlocking {
        var opened = false
        val result = VideoSelection.whileValid(MutableStateFlow(false)) {
            opened = true
            AppResult.Success(Unit)
        }
        assertFalse(opened)
        assertEquals(AppResult.Failure(NotFoundError()), result)
    }

    @Test
    fun `loss while opening cancels the source owner and prevents consumer delivery`() = runBlocking {
        val valid = MutableStateFlow(true)
        val entered = CompletableDeferred<Unit>()
        var released = false
        val task = async {
            VideoSelection.whileValid<Unit>(valid) {
                try {
                    entered.complete(Unit)
                    awaitCancellation()
                } finally {
                    released = true
                }
            }
        }
        withTimeout(5000) {
            entered.await()
            valid.value = false
            assertEquals(AppResult.Failure(NotFoundError()), task.await())
        }
        assertTrue(released)
    }
}
