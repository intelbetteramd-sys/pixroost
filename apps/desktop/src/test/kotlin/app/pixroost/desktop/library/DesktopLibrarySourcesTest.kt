package app.pixroost.desktop.library

import app.pixroost.app.library.LibrarySourceConfig
import app.pixroost.app.library.LibrarySourceConfigs
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import app.pixroost.sources.folder.data.FolderMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopLibrarySourcesTest {
    @Test
    fun `a queued selection cannot register another folder at the same path`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                val pending = ArrayDeque<DesktopFolderSources.Selection>()
                val chooser = DesktopFolderChooser(folders::capture, pending::addLast) { error("Approval failed") }
                chooser.approve(fixture.root)
                val selection = pending.removeFirst()
                fixture.replaceRootWithEmptyFolder()
                fixture.writePhoto("foreign.png")
                assertFailsWith<IllegalStateException> { folders.connect(selection) }
                assertTrue(database.sourceDao().getAll().isEmpty())
                assertTrue(folders.readyToWatch().isEmpty())
            }
        }
    }

    @Test
    fun `exit after registration leaves a bound source before the first scan`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.writePhoto(PHOTO_NAME)
            val selected = FolderMediaSource.selectedRootIdentity(fixture.root)
            val registered = fixture.withSession {
                folders.connect(fixture.root)
                val row = database.sourceDao().getAll().single()
                assertEquals(selected, LibrarySourceConfigs.decode(row.configJson).rootIdentity)
                assertEquals(selected, folders.readyToWatch().single().attachedRootIdentity)
                assertNull(row.lastSyncAt)
                row
            }

            fixture.replaceRootWithEmptyFolder()
            fixture.writePhoto("foreign.png")
            fixture.withSession {
                assertIs<AppResult.Success<Unit>>(folders.restore())
                val source = folders.readyToWatch().single()
                assertIs<AppResult.Failure>(withTimeout(10_000) { source.invalidations().first() })
                refresh()
                assertNotNull(connections.state.value.error)
                assertEquals(0, database.instanceDao().countBySource(registered.id))
                val failed = database.sourceDao().getAll().single()
                assertNull(failed.lastSyncAt)
                assertEquals(registered.configJson, failed.configJson)

                fixture.restoreOriginalRoot()
                refresh()
                assertNull(connections.state.value.error)
                assertNotNull(database.instanceDao().findBySourceAndKey(registered.id, PHOTO_NAME))
                assertEquals(1, database.instanceDao().countBySource(registered.id))
            }
        }
    }

    @Test
    fun `legacy path only registration requires explicit selection before activation`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.writePhoto(PHOTO_NAME)
            val config = LibrarySourceConfigs.encode(LibrarySourceConfig(path = fixture.root.toString()))
            val id = fixture.withSession {
                database.sourceDao().insert(
                    SourceEntity(
                        kind = SourceKind.LOCAL_FOLDER,
                        title = "Pictures",
                        configJson = config,
                        status = SourceStatus.SYNCING,
                    ),
                )
            }
            fixture.withSession {
                assertIs<AppResult.Failure>(folders.restore())
                assertEquals(SourceStatus.ERROR, database.sourceDao().getById(id)?.status)
                refresh()
                assertNull(connections.resolver.resolve(id))
                assertTrue(folders.readyToWatch().isEmpty())
                assertEquals(config, database.sourceDao().getAll().single().configJson)
                assertEquals(0, database.instanceDao().countBySource(id))

                folders.connect(fixture.root)
                val row = database.sourceDao().getAll().single()
                assertEquals(id, row.id)
                val identity = assertNotNull(LibrarySourceConfigs.decode(row.configJson).rootIdentity)
                assertEquals(identity, folders.readyToWatch().single().attachedRootIdentity)
                refresh()
                assertNull(connections.state.value.error)
                assertEquals(1, database.instanceDao().countBySource(id))
            }
        }
    }

    @Test
    fun `scanning another folder does not clear a failed restoration`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val other = Files.createDirectory(fixture.root.resolveSibling("Other"))
            fixture.withSession {
                database.sourceDao().insert(
                    SourceEntity(
                        kind = SourceKind.LOCAL_FOLDER,
                        title = "Legacy",
                        configJson = LibrarySourceConfigs.encode(LibrarySourceConfig(path = fixture.root.toString())),
                        status = SourceStatus.ERROR,
                    ),
                )
                folders.connect(other)
            }
            fixture.withSession {
                assertIs<AppResult.Failure>(folders.restore())
                val healthy = folders.readyToWatch().single()
                connections.refresh(sourceIds = setOf(healthy.id))
                assertTrue(folders.needsReconnection.value)
                folders.connect(fixture.root)
                assertEquals(2, folders.readyToWatch().size)
                assertEquals(false, folders.needsReconnection.value)
            }
        }
    }

    @Test
    fun `an interrupted sync recovers before scanning a missing folder and succeeds when it returns`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val registered = fixture.registerAndScan()
            fixture.withSession {
                database.sourceDao().update(registered.copy(status = SourceStatus.SYNCING))
            }
            val offline = Files.move(fixture.root, fixture.root.resolveSibling("offline"))

            fixture.withSession {
                assertIs<AppResult.Success<Unit>>(folders.restore())
                val failed = registered.copy(status = SourceStatus.ERROR)
                assertEquals(failed, database.sourceDao().getById(registered.id))

                refresh()
                assertIs<NotFoundError>(connections.state.value.error)
                assertEquals(failed, database.sourceDao().getById(registered.id))

                Files.move(offline, fixture.root)
                refresh()
                assertNull(connections.state.value.error)
                assertEquals(SourceStatus.OK, database.sourceDao().getById(registered.id)?.status)
                assertEquals(1, database.instanceDao().countBySource(registered.id))
            }
        }
    }

    @Test
    fun `nonempty replacement preserves the indexed copy and checkpoint across restart`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val registered = fixture.registerAndScan()
            fixture.withSession {
                assertIs<AppResult.Success<Unit>>(folders.restore())
                refresh()
                val original = assertNotNull(database.instanceDao().findBySourceAndKey(registered.id, PHOTO_NAME))
                val before = database.sourceDao().getAll().single()
                fixture.replaceRootWithEmptyFolder()
                fixture.writePhoto("foreign.png")
                refresh()
                assertNotNull(connections.state.value.error)
                val after = database.sourceDao().getAll().single()
                assertEquals(before.lastSyncAt, after.lastSyncAt)
                assertEquals(before.syncCursor, after.syncCursor)
                assertEquals(original.lastSeenAt, database.instanceDao().getById(original.id)?.lastSeenAt)
                assertEquals(1, database.instanceDao().countBySource(registered.id))
                after
            }.let { before ->
                fixture.withSession {
                    assertIs<AppResult.Success<Unit>>(folders.restore())
                    refresh()
                    assertNotNull(connections.state.value.error)
                    val after = database.sourceDao().getAll().single()
                    assertEquals(before.configJson, after.configJson)
                    assertEquals(before.lastSyncAt, after.lastSyncAt)
                    assertEquals(before.syncCursor, after.syncCursor)
                    assertNull(database.instanceDao().findBySourceAndKey(after.id, "foreign.png"))
                    val copy = assertNotNull(database.instanceDao().findBySourceAndKey(after.id, PHOTO_NAME))
                    assertEquals(InstanceState.PRESENT, copy.state)
                    assertTrue(copy.isAccessible)

                    fixture.restoreOriginalRoot()
                    refresh()
                    assertNull(connections.state.value.error)
                    assertEquals(copy.id, database.instanceDao().findBySourceAndKey(after.id, PHOTO_NAME)?.id)
                }
            }
        }
    }

    @Test
    fun `a crash after the first indexed page retains the root receipt before replacement on restart`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.writePhoto(PHOTO_NAME)
            val receipt = fixture.withSession {
                folders.connect(fixture.root)
                assertFailsWith<CancellationException> {
                    connections.refresh(beforePage = { source -> folders.persistRoot(source as FolderMediaSource) }) {
                        throw CancellationException("Simulated process exit before afterScan persistence")
                    }
                }
                val registered = database.sourceDao().getAll().single()
                assertEquals(1, database.instanceDao().countBySource(registered.id))
                assertNotNull(LibrarySourceConfigs.decode(registered.configJson).rootIdentity)
            }
            fixture.replaceRootWithEmptyFolder()

            fixture.withSession {
                assertIs<AppResult.Success<Unit>>(folders.restore())
                refresh()

                assertNotNull(connections.state.value.error)
                val row = database.sourceDao().getAll().single()
                assertEquals(receipt, LibrarySourceConfigs.decode(row.configJson).rootIdentity)
                val original = assertNotNull(database.instanceDao().findBySourceAndKey(row.id, PHOTO_NAME))
                assertEquals(InstanceState.PRESENT, original.state)
                assertTrue(original.isAccessible)
            }
        }
    }

    @Test
    fun `registration survives a fresh database and registry without duplicate sources or copies`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val registered = fixture.registerAndScan()
            val receipt = assertNotNull(LibrarySourceConfigs.decode(registered.configJson).rootIdentity)

            fixture.withSession {
                assertIs<AppResult.Success<Unit>>(folders.restore())
                val restored = assertIs<FolderMediaSource>(connections.resolver.resolve(registered.id))
                assertEquals(registered.id, restored.id)
                assertEquals(receipt, restored.attachedRootIdentity)

                folders.connect(fixture.root.resolve("."))
                refresh()

                val after = database.sourceDao().getAll().single()
                assertEquals(registered.id, after.id)
                assertEquals(receipt, LibrarySourceConfigs.decode(after.configJson).rootIdentity)
                assertEquals(1, database.instanceDao().countBySource(registered.id))
                assertEquals(listOf(registered.id), folders.readyToWatch().map { it.id })
                assertNull(connections.state.value.error)
            }
        }
    }

    @Test
    fun `registration rejects app storage ancestors and descendants before inserting a source`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val inside = Files.createDirectory(fixture.privateDirectory.resolve("cache"))
            fixture.withSession {
                for (overlap in listOf(fixture.privateDirectory.parent, fixture.privateDirectory, inside)) {
                    assertFailsWith<IllegalArgumentException> { folders.connect(overlap) }
                }
                assertTrue(database.sourceDao().getAll().isEmpty())
                assertEquals(0, connections.state.value.connectedSources)
            }
        }
    }

    @Test
    fun `a different empty directory at the saved path cannot replace the registered source`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            val registered = fixture.registerAndScan()
            val receipt = assertNotNull(LibrarySourceConfigs.decode(registered.configJson).rootIdentity)
            fixture.replaceRootWithEmptyFolder()

            fixture.withSession {
                val restore = folders.restore()
                val reselect = appCatching({ StorageError() }) { folders.connect(fixture.root) }
                refresh()

                val rootRejected = restore is AppResult.Failure ||
                    reselect is AppResult.Failure ||
                    connections.state.value.error != null
                assertTrue(rootRejected, "The replacement root must be rejected during registration or refresh")
                val after = database.sourceDao().getAll().single()
                assertEquals(registered.id, after.id)
                assertEquals(receipt, LibrarySourceConfigs.decode(after.configJson).rootIdentity)
                assertEquals(registered.lastSyncAt, after.lastSyncAt)
                val copy = assertNotNull(database.instanceDao().findBySourceAndKey(registered.id, PHOTO_NAME))
                assertEquals(InstanceState.PRESENT, copy.state)
            }
        }
    }

    private suspend fun DesktopLibrarySourcesFixture.registerAndScan(): SourceEntity {
        writePhoto(PHOTO_NAME)
        return withSession {
            folders.connect(root)
            refresh()

            assertNull(connections.state.value.error)
            val row = database.sourceDao().getAll().single()
            assertEquals(root.toString(), LibrarySourceConfigs.decode(row.configJson).path)
            assertNotNull(row.lastSyncAt)
            val copy = assertNotNull(database.instanceDao().findBySourceAndKey(row.id, PHOTO_NAME))
            assertEquals(InstanceState.PRESENT, copy.state)
            row
        }
    }

    private companion object {
        const val PHOTO_NAME = "fixture.png"
    }
}
