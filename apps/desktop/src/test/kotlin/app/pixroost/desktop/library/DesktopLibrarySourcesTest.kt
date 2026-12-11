package app.pixroost.desktop.library

import app.pixroost.app.library.LibrarySourceConfigs
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.InstanceState
import app.pixroost.sources.folder.data.FolderMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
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
