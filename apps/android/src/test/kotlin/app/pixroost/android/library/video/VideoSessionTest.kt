package app.pixroost.android.library.video

import android.app.Application
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VideoSessionTest {
    private val source = VideoTestSource()
    private val players = mutableListOf<TestVideoEngine>()

    @Test
    fun `play pause seek and replay are explicit and background releases synchronously`() = runTest {
        val session = open()
        val first = players.single()
        assertFalse(first.running)
        session.toggle()
        assertTrue(session.state.value.playing)
        session.seek(5_000)
        session.pause()
        assertEquals(5_000L, session.state.value.positionMs)
        assertFalse(first.running)
        session.toggle()
        session.setForeground(false)
        assertFalse(first.running)
        assertEquals(1, first.released)
        assertNull(session.engine.value)
        assertClosed()
        session.setForeground(true)
        runCurrent()
        assertEquals(5_000L, session.state.value.positionMs)
        session.setForeground(false)
        session.setForeground(true)
        runCurrent()
        val next = players.last()
        assertFalse(next.running)
        assertEquals(5_000L, next.position)
        next.ended = true
        advanceTimeBy(VideoConstants.PROGRESS_MS + 1)
        assertTrue(session.state.value.ended)
        session.toggle()
        assertTrue(next.running)
        assertEquals(0L, next.position)
        session.close()
        assertNull(session.state.value.selectedItem)
        assertClosed()
    }

    @Test
    fun `replacement and missing revision release the playing engine`() = runTest {
        val session = open()
        session.toggle()
        source.original.value = source.original.value?.copy(ref = source.item.bestCopy.copy(revision = "r2"))
        runCurrent()
        assertEquals(1, players.first().released)
        assertFalse(players.last().running)
        source.original.value = null
        runCurrent()
        assertEquals(LibraryVideoFailure.MISSING, session.state.value.failure)
        assertClosed()
        session.close()
    }

    @Test
    fun `metadata and media denial never construct a player and revoke stops playback`() = runTest {
        source.denied = LibraryVideoFailure.METADATA
        val session = open()
        assertEquals(LibraryVideoFailure.METADATA, session.state.value.failure)
        source.denied = LibraryVideoFailure.ACCESS
        session.retry()
        assertTrue(source.descriptors.isEmpty())
        assertEquals(LibraryVideoFailure.ACCESS, session.state.value.failure)
        source.denied = null
        session.retry()
        runCurrent()
        session.toggle()
        source.denied = LibraryVideoFailure.ACCESS
        session.recheck()
        assertEquals(LibraryVideoFailure.ACCESS, session.state.value.failure)
        assertFalse(players.single().running)
        assertClosed()
        session.close()
    }

    @Test
    fun `provider change invalidates buffered playback and decoder failure releases resources`() = runTest {
        val session = open()
        session.toggle()
        source.lost = LibraryVideoFailure.ACCESS
        session.recheck()
        runCurrent()
        assertEquals(LibraryVideoFailure.ACCESS, session.state.value.failure)
        assertClosed()
        source.lost = null
        session.retry()
        runCurrent()
        players.last().failure = LibraryVideoFailure.UNSUPPORTED
        advanceTimeBy(VideoConstants.PROGRESS_MS + 1)
        assertEquals(LibraryVideoFailure.UNSUPPORTED, session.state.value.failure)
        assertClosed()
        session.close()
    }

    @Test
    fun `a late descriptor after close is released without starting a player`() = runTest {
        val delayed = CompletableDeferred<Unit>()
        source.beforeOpen = { withContext(NonCancellable) { delayed.await() } }
        val session = open()
        session.close()
        delayed.complete(Unit)
        runCurrent()
        assertEquals(1, source.descriptors.size)
        assertTrue(players.isEmpty())
        assertClosed()
    }

    @Test
    fun `a decoder failure retries once with a fresh descriptor and stays paused`() = runTest {
        val attempts = mutableListOf<Boolean>()
        val session = VideoSession(source, backgroundScope, StandardTestDispatcher(testScheduler)) { _, software ->
            attempts.add(software)
            TestVideoEngine().apply {
                decoderFailed = true
                failure = LibraryVideoFailure.PLAYBACK
                players.add(this)
            }
        }
        session.setForeground(true)
        session.open(source.item)
        runCurrent()
        assertEquals(listOf(false, true), attempts)
        assertFalse(session.state.value.playing)
        assertEquals(LibraryVideoFailure.PLAYBACK, session.state.value.failure)
        assertClosed()
        session.close()
    }

    @Test
    fun `losing a candidate stops playback before a slow provider returns`() = runTest {
        val delayed = CompletableDeferred<Unit>()
        val validating = CompletableDeferred<Unit>()
        source.beforeValidate = {
            validating.complete(Unit)
            withContext(NonCancellable) { delayed.await() }
        }
        val session = open()
        session.toggle()
        session.recheck()
        try {
            runCurrent()
            assertTrue(validating.isCompleted)
            source.original.value = null
            runCurrent()
            assertFalse(players.single().running)
            assertNull(session.engine.value)
            assertEquals(LibraryVideoFailure.MISSING, session.state.value.failure)
            assertClosed()
        } finally {
            delayed.complete(Unit)
        }
        runCurrent()
        assertEquals(LibraryVideoFailure.MISSING, session.state.value.failure)
        session.close()
        assertClosed()
    }

    @Test
    fun `deselecting a video keeps the settings action through provider and index updates`() = runTest {
        source.fullAccess = false
        val session = open()
        session.toggle()
        source.missing = true
        session.recheck()
        runCurrent()
        assertEquals(LibraryVideoFailure.ACCESS, session.state.value.failure)
        assertClosed()
        source.original.value = null
        runCurrent()
        assertEquals(LibraryVideoFailure.ACCESS, session.state.value.failure)
        assertClosed()
        session.close()
    }

    private fun TestScope.open(): VideoSession {
        val session = VideoSession(source, backgroundScope, StandardTestDispatcher(testScheduler)) { _, _ ->
            TestVideoEngine().also { players.add(it) }
        }
        session.setForeground(true)
        session.open(source.item)
        runCurrent()
        return session
    }

    private fun assertClosed() {
        for (descriptor in source.descriptors) assertFailsWith<IllegalStateException> { descriptor.fd }
        assertTrue(players.all { it.released == 1 })
    }
}
