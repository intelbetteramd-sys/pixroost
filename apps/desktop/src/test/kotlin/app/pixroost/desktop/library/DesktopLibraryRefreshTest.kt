package app.pixroost.desktop.library

import app.pixroost.core.result.AppResult
import app.pixroost.sources.folder.data.FolderMediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopLibraryRefreshTest {
    @Test
    fun `focus checks do not scan originals and a working watcher survives a scan error`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.writePhoto(PHOTO_NAME)
            fixture.withSession {
                folders.connect(fixture.root)
                refresh()
                val row = database.sourceDao().getAll().single()
                val original = assertNotNull(database.instanceDao().findBySourceAndKey(row.id, PHOTO_NAME))
                val owner = SupervisorJob()
                val requests = Channel<Unit>(Channel.UNLIMITED)
                val watchers = DesktopFolderWatchers(CoroutineScope(coroutineContext + owner)) {
                    requests.trySend(Unit)
                }
                val coordinator = DesktopLibraryRefresh(connections, folders, watchers)
                try {
                    watchers.update(folders.readyToWatch(), restartStopped = true)
                    withTimeout(WATCH_TIMEOUT_MILLIS) { requests.receive() }
                    database.instanceDao().update(original.copy(lastSeenAt = SENTINEL_SEEN_AT))
                    connections.refresh(beforePage = { throw IOException("Transient receipt write failure") })
                    assertNotNull(connections.state.value.error)

                    repeat(3) { coordinator.run(scan = false, restartStopped = true) }

                    val after = assertNotNull(database.instanceDao().getById(original.id))
                    assertEquals(SENTINEL_SEEN_AT, after.lastSeenAt)
                    assertTrue(
                        requests.tryReceive().isFailure,
                        "An active watcher must survive the transient scan error",
                    )
                    fixture.writePhoto("watcher-still-active.png")
                    withTimeout(WATCH_TIMEOUT_MILLIS) { requests.receive() }
                } finally {
                    owner.cancelAndJoin()
                    requests.close()
                }
            }
        }
    }

    @Test
    fun `focus restores a watcher after an observation gap and requests a rescan`() = runBlocking<Unit> {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.writePhoto(PHOTO_NAME)
            fixture.withSession {
                folders.connect(fixture.root)
                refresh()
                val owner = SupervisorJob()
                val requests = Channel<Unit>(Channel.UNLIMITED)
                val watchers = DesktopFolderWatchers(CoroutineScope(coroutineContext + owner)) {
                    requests.trySend(Unit)
                }
                try {
                    watchers.update(folders.readyToWatch(), restartStopped = true)
                    withTimeout(WATCH_TIMEOUT_MILLIS) { requests.receive() }
                    watchers.update(emptyList(), restartStopped = false)

                    DesktopLibraryRefresh(connections, folders, watchers).run(scan = false, restartStopped = true)

                    withTimeout(WATCH_TIMEOUT_MILLIS) { requests.receive() }
                    val source = assertIs<FolderMediaSource>(connections.resolver.resolve(1))
                    assertIs<AppResult.Success<Unit>>(source.checkAvailability())
                } finally {
                    owner.cancelAndJoin()
                    requests.close()
                }
            }
        }
    }

    private companion object {
        const val PHOTO_NAME = "fixture.png"
        const val SENTINEL_SEEN_AT = 7L
        const val WATCH_TIMEOUT_MILLIS = 10_000L
    }
}
