package app.pixroost.desktop.library

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.sources.folder.data.FolderMediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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
                    requests.awaitRequest()
                    coordinator.run(scan = false, restartStopped = false)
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
                    requests.awaitRequest()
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
                    requests.awaitRequest()
                    watchers.update(emptyList(), restartStopped = false)

                    DesktopLibraryRefresh(connections, folders, watchers).run(scan = false, restartStopped = true)

                    requests.awaitRequest()
                    val source = assertIs<FolderMediaSource>(connections.resolver.resolve(1))
                    assertIs<AppResult.Success<Unit>>(source.checkAvailability())
                } finally {
                    owner.cancelAndJoin()
                    requests.close()
                }
            }
        }
    }

    @Test
    fun `registration precedes indexing and later changes scan only the affected folder`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                folders.connect(fixture.root)
                val first = folders.readyToWatch().single().id
                folders.connect(Files.createDirectory(fixture.root.resolveSibling("other")))
                val second = folders.readyToWatch().single { it.id != first }.id
                val events = Channel<AppResult<Unit>>(Channel.UNLIMITED)
                val other = Channel<AppResult<Unit>>(Channel.UNLIMITED)
                other.send(AppResult.Success(Unit))
                val requests = Channel<Unit>(Channel.UNLIMITED)
                val owner = SupervisorJob()
                val watchers = DesktopFolderWatchers(
                    CoroutineScope(coroutineContext + owner),
                    observe = { (if (it.id == first) events else other).receiveAsFlow() },
                ) { requests.trySend(Unit) }
                val coordinator = DesktopLibraryRefresh(connections, folders, watchers)
                try {
                    fixture.writePhoto(PHOTO_NAME)
                    coordinator.run(scan = true, restartStopped = true)
                    requests.awaitRequest()
                    coordinator.run(scan = false, restartStopped = false)
                    assertNull(database.instanceDao().findBySourceAndKey(first, PHOTO_NAME))
                    fixture.writePhoto("during.png")
                    events.send(AppResult.Success(Unit))
                    requests.awaitRequest()
                    coordinator.run(scan = false, restartStopped = false)
                    assertNotNull(database.instanceDao().findBySourceAndKey(first, "during.png"))
                    val original = assertNotNull(database.instanceDao().findBySourceAndKey(first, PHOTO_NAME))
                    database.instanceDao().update(original.copy(lastSeenAt = SENTINEL_SEEN_AT))
                    val epoch = connections.state.value.previewEpoch
                    coordinator.run(scan = false, restartStopped = false)
                    assertEquals(epoch, connections.state.value.previewEpoch)
                    assertTrue(requests.tryReceive().isFailure)
                    assertEquals(SENTINEL_SEEN_AT, database.instanceDao().getById(original.id)?.lastSeenAt)

                    fixture.writePhoto("later.png")
                    other.close()
                    requests.awaitRequest()
                    coordinator.run(scan = false, restartStopped = false)
                    assertEquals(setOf(second), watchers.failedIds.value)
                    assertEquals(SENTINEL_SEEN_AT, database.instanceDao().getById(original.id)?.lastSeenAt)
                    connections.refresh(sourceIds = setOf(second), beforePage = { throw IOException() })
                    val failure = assertNotNull(connections.state.value.error)
                    assertNull(database.instanceDao().findBySourceAndKey(first, "later.png"))
                    events.send(AppResult.Success(Unit))
                    requests.awaitRequest()
                    coordinator.run(scan = false, restartStopped = false)
                    assertNotNull(database.instanceDao().findBySourceAndKey(first, "later.png"))
                    assertEquals(failure, connections.state.value.error)
                    assertEquals(setOf(second), watchers.failedIds.value)
                } finally {
                    owner.cancelAndJoin()
                }
            }
        }
    }

    @Test
    fun `first refusal allows manual scans and recovery reconciles each gap once`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                folders.connect(fixture.root)
                val sources = folders.readyToWatch()
                val id = sources.single().id
                val events = Channel<AppResult<Unit>>(Channel.UNLIMITED)
                val requests = Channel<Unit>(Channel.UNLIMITED)
                val owner = SupervisorJob()
                var attempts = 0
                val watchers = DesktopFolderWatchers(
                    CoroutineScope(coroutineContext + owner),
                    observe = {
                        attempts++
                        if (attempts == 1) flowOf(AppResult.Failure(StorageError())) else events.receiveAsFlow()
                    },
                ) { requests.trySend(Unit) }
                val coordinator = DesktopLibraryRefresh(connections, folders, watchers)
                try {
                    fixture.writePhoto(PHOTO_NAME)
                    coordinator.run(scan = true, restartStopped = true)
                    requests.awaitRequest()
                    coordinator.run(scan = false, restartStopped = false)
                    assertNotNull(database.instanceDao().findBySourceAndKey(id, PHOTO_NAME))
                    assertEquals(setOf(id), watchers.failedIds.value)
                    assertEquals(1, attempts)

                    fixture.writePhoto("manual.png")
                    coordinator.run(scan = true, restartStopped = true)
                    events.send(AppResult.Failure(StorageError()))
                    requests.awaitRequest()
                    coordinator.run(scan = false, restartStopped = false)
                    assertNotNull(database.instanceDao().findBySourceAndKey(id, "manual.png"))
                    assertEquals(setOf(id), watchers.failedIds.value)
                    assertEquals(2, attempts)

                    coordinator.run(scan = false, restartStopped = true)
                    assertEquals(setOf(id), watchers.failedIds.value)
                    fixture.writePhoto("gap.png")
                    events.send(AppResult.Success(Unit))
                    requests.awaitRequest()
                    coordinator.run(scan = false, restartStopped = false)
                    assertNotNull(database.instanceDao().findBySourceAndKey(id, "gap.png"))
                    events.send(AppResult.Success(Unit))
                    requests.awaitRequest()
                    assertEquals(setOf(id), watchers.update(sources, restartStopped = false))
                    assertTrue(watchers.failedIds.value.isEmpty())
                    events.send(AppResult.Failure(StorageError()))
                    requests.awaitRequest()
                    assertEquals(setOf(id), watchers.update(sources, restartStopped = false))
                    assertTrue(watchers.update(sources, restartStopped = false).isEmpty())
                    assertEquals(3, attempts)
                    assertTrue(requests.tryReceive().isFailure)
                } finally {
                    owner.cancelAndJoin()
                }
            }
        }
    }

    @Test
    fun `late registration reconciles changes after fallback and keeps receiving events`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                folders.connect(fixture.root)
                val sources = folders.readyToWatch()
                val ids = setOf(sources.single().id)
                val events = Channel<AppResult<Unit>>(Channel.UNLIMITED)
                val requests = Channel<Unit>(Channel.UNLIMITED)
                val owner = SupervisorJob()
                val watchers = DesktopFolderWatchers(
                    CoroutineScope(coroutineContext + owner),
                    observe = { events.receiveAsFlow() },
                    registrationTimeoutMillis = 0L,
                ) { requests.trySend(Unit) }
                try {
                    watchers.update(sources, restartStopped = true)
                    requests.awaitRequest()
                    assertEquals(ids, watchers.failedIds.value)
                    assertEquals(ids, watchers.update(sources, restartStopped = false))
                    repeat(2) {
                        events.send(AppResult.Success(Unit))
                        requests.awaitRequest()
                        assertEquals(ids, watchers.update(sources, restartStopped = false))
                        assertTrue(watchers.failedIds.value.isEmpty())
                    }
                    assertTrue(watchers.update(sources, restartStopped = false).isEmpty())
                } finally {
                    owner.cancelAndJoin()
                }
            }
        }
    }

    @Test
    fun `events during the first scan are consumed once by the later folder`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                folders.connect(fixture.root)
                folders.connect(Files.createDirectory(fixture.root.resolveSibling("Second")))
                val sources = folders.readyToWatch()
                val first = sources.first().id
                val signals = sources.associate { it.id to Channel<AppResult<Unit>>(Channel.UNLIMITED) }
                val requests = Channel<Unit>(Channel.UNLIMITED)
                val owner = SupervisorJob()
                val watchers = DesktopFolderWatchers(
                    CoroutineScope(coroutineContext + owner),
                    observe = { signals.getValue(it.id).receiveAsFlow() },
                ) { requests.trySend(Unit) }
                try {
                    watchers.update(sources, restartStopped = true)
                    signals.values.forEach { it.send(AppResult.Success(Unit)) }
                    repeat(2) { requests.awaitRequest() }
                    val ids = watchers.update(sources, restartStopped = false)
                    val visited = mutableListOf<Long>()
                    connections.refresh(
                        sourceIds = ids,
                        beforeSource = watchers::beginScan,
                        beforePage = { source ->
                            visited.add(source.id)
                            if (source.id == first) {
                                signals.values.forEach { it.send(AppResult.Success(Unit)) }
                                repeat(2) { requests.awaitRequest() }
                            }
                        },
                    )
                    assertEquals(sources.map { it.id }, visited)
                    assertEquals(setOf(first), watchers.update(sources, restartStopped = false))
                    assertTrue(watchers.update(sources, restartStopped = false).isEmpty())
                } finally {
                    owner.cancelAndJoin()
                }
            }
        }
    }

    private suspend fun Channel<Unit>.awaitRequest() = withTimeout(WATCH_TIMEOUT_MILLIS) { receive() }

    private companion object {
        const val PHOTO_NAME = "fixture.png"
        const val SENTINEL_SEEN_AT = 7L
        const val WATCH_TIMEOUT_MILLIS = 10_000L
    }
}
