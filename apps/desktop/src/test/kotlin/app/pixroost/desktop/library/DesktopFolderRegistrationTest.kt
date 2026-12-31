package app.pixroost.desktop.library

import app.pixroost.app.library.LibrarySourceConfig
import app.pixroost.app.library.LibrarySourceConfigs
import app.pixroost.core.result.AppResult
import app.pixroost.database.entity.SourceEntity
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopFolderRegistrationTest {
    @Test
    fun `a second path with the saved root identity keeps the original registration`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                val selection = folders.capture(fixture.root)
                // Simulate a bind mount without requiring mount privileges or probing the saved path.
                val original = fixture.root.resolveSibling("original")
                val config = LibrarySourceConfig(path = original.toString(), rootIdentity = selection.identity)
                val row = SourceEntity(
                    kind = SourceKind.LOCAL_FOLDER,
                    title = "Original",
                    configJson = LibrarySourceConfigs.encode(config),
                    status = SourceStatus.OK,
                )
                val id = database.sourceDao().insert(row)
                assertIs<AppResult.Success<Unit>>(folders.restore())
                folders.connect(selection)

                assertEquals(row.copy(id = id), database.sourceDao().getAll().single())
                assertEquals(id, folders.readyToWatch().single().id)
                val connected = folders.connectedSelections().single()
                assertEquals(original, connected.root)
                assertEquals(selection.identity, connected.identity)
            }
        }
    }

    @Test
    fun `a known identity cannot replace a different identity pinned to the selected path`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                val other = Files.createDirectory(fixture.root.resolveSibling("other"))
                folders.connect(other)
                folders.connect(fixture.root)
                val registered = database.sourceDao().getAll().associateBy { it.id }
                Files.move(fixture.root, fixture.root.resolveSibling("offline"))
                Files.move(other, fixture.root)

                assertFailsWith<IllegalStateException> { folders.connect(fixture.root) }
                assertEquals(registered, database.sourceDao().getAll().associateBy { it.id })
            }
        }
    }

    @Test
    fun `saved selections omit disabled folders and never infer a missing identity from disk`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                val legacy = SourceEntity(
                    kind = SourceKind.LOCAL_FOLDER,
                    title = "Legacy",
                    configJson = LibrarySourceConfigs.encode(LibrarySourceConfig(path = fixture.root.toString())),
                    status = SourceStatus.DISABLED,
                )
                val id = database.sourceDao().insert(legacy)
                assertTrue(folders.connectedSelections().isEmpty())
                database.sourceDao().update(legacy.copy(id = id, status = SourceStatus.ERROR))
                assertEquals("", folders.connectedSelections().single().identity)
                database.sourceDao().update(legacy.copy(id = id))

                folders.connect(fixture.root)
                assertEquals(id, database.sourceDao().getAll().single().id)
                assertEquals(folders.capture(fixture.root).identity, folders.connectedSelections().single().identity)
            }
        }
    }

    @Test
    fun `one failed choice leaves both valid registrations in place before scanning`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                val first = Files.createDirectory(fixture.root.resolveSibling("first"))
                val last = Files.createDirectory(fixture.root.resolveSibling("last"))
                val items = listOf(first, fixture.root, last).map(folders::capture)
                fixture.replaceRootWithEmptyFolder()
                val receipt = CompletableDeferred<Boolean>()
                val batch = DesktopLibraryRuntime.RegistrationBatch(items, receipt)

                assertIs<AppResult.Failure>(batch.register(folders))
                assertTrue(receipt.isCompleted)
                assertFalse(receipt.await())
                assertEquals(setOf(first, last), folders.connectedPaths().toSet())
                assertEquals(2, folders.readyToWatch().size)
                database.sourceDao().getAll().forEach { assertNull(it.lastSyncAt) }

                fixture.restoreOriginalRoot()
                val retry = CompletableDeferred<Boolean>()
                val repeated = DesktopLibraryRuntime.RegistrationBatch(items, retry)
                assertIs<AppResult.Success<Unit>>(repeated.register(folders))
                assertTrue(retry.isCompleted)
                assertTrue(retry.await())
                assertEquals(3, database.sourceDao().getAll().size)
            }
        }
    }
}
