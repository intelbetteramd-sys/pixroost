package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.core.result.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class FolderWatcherTest {
    @Test
    fun `a renamed directory replaced at the same path receives a fresh native watch`(): Unit = runBlocking {
        FolderFixture().use { fixture ->
            val nested = Files.createDirectory(fixture.root.resolve("nested"))
            val hints = Channel<AppResult<Unit>>(Channel.UNLIMITED)
            val job = launch { FolderWatcher(fixture.root, dispatchers).events().collect { hints.send(it) } }
            try {
                withTimeout(10_000) {
                    assertIs<AppResult.Success<Unit>>(hints.receive())
                    Files.move(nested, fixture.root.resolve("moved"))
                    Files.createDirectory(nested)
                    assertIs<AppResult.Success<Unit>>(hints.receive())
                    // Await an idle event queue before asserting that a new write is observed.
                    while (withTimeoutOrNull(500) { hints.receive() } != null) { /* drain */ }
                    Files.writeString(nested.resolve("after-replacement.jpg"), "fixture")
                    assertIs<AppResult.Success<Unit>>(hints.receive())
                    while (withTimeoutOrNull(500) { hints.receive() } != null) { /* drain */ }
                    Files.writeString(fixture.root.resolve("moved/after-rename.jpg"), "fixture")
                    assertIs<AppResult.Success<Unit>>(hints.receive())
                }
            } finally {
                job.cancelAndJoin()
                hints.close()
            }
        }
    }

    @Test
    fun `two idle watchers leave a single IO worker available for a scan`() = runBlocking {
        FolderFixture().use { first ->
            FolderFixture().use { second ->
                val single = object : DispatcherProvider by dispatchers {
                    override val io = Dispatchers.IO.limitedParallelism(1)
                }
                val ready = Channel<AppResult<Unit>>(Channel.UNLIMITED)
                val jobs = listOf(first.root, second.root).map { root ->
                    launch { FolderWatcher(root, single).events().collect { ready.send(it) } }
                }
                try {
                    withTimeout(5_000) {
                        repeat(2) { assertIs<AppResult.Success<Unit>>(ready.receive()) }
                        withContext(single.io) { assertEquals(true, Files.isDirectory(first.root)) }
                    }
                } finally {
                    jobs.forEach { it.cancel() }
                    jobs.forEach { it.join() }
                }
            }
        }
    }

    private val dispatchers = object : DispatcherProvider {
        override val io = Dispatchers.IO
        override val main = Dispatchers.Default
        override val default = Dispatchers.Default
    }

    @Test
    fun `native watcher signals a nested file creation and releases its subscription`(): Unit = runBlocking {
        FolderFixture().use { fixture ->
            val directory = Files.createDirectory(fixture.root.resolve("nested"))
            var first = true
            val events = withTimeout(10_000) {
                FolderWatcher(fixture.root, dispatchers).events().onEach { event ->
                    assertIs<AppResult.Success<Unit>>(event)
                    if (first) {
                        first = false
                        Files.writeString(directory.resolve("new.jpg"), "fixture")
                    }
                }.take(2).toList()
            }
            assertEquals(2, events.size)
        }
    }

    @Test
    fun `missing root produces a failure rather than a watcher readiness signal`(): Unit = runBlocking {
        FolderFixture().use { fixture ->
            Files.delete(fixture.root)
            val event = withTimeout(10_000) { FolderWatcher(fixture.root, dispatchers).events().first() }
            assertIs<AppResult.Failure>(event)
        }
    }
}
