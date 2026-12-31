package app.pixroost.desktop.firstrun

import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.archive.ArchiveLayout
import app.pixroost.desktop.firstrun.data.SetupEnvironment
import app.pixroost.desktop.firstrun.data.SetupProgress
import app.pixroost.desktop.library.DesktopLibraryRuntime
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopSetupTest {
    private val fixture = DesktopLibrarySourcesFixture()
    private val profile = fixture.privateDirectory
    private val destination = Files.createDirectory(profile.resolveSibling("Archive"))

    @AfterTest
    fun close() = fixture.close()

    private val environment = SetupEnvironment({ null }, { null }) {
        app.pixroost.desktop.archive.ArchiveLocations(emptyList(), null)
    }

    private fun open() = assertNotNull(DesktopLibraryRuntime.open(profile, environment))

    private suspend fun DesktopSetup.idle() = withTimeout(15_000) { state.first { !it.busy } }

    private suspend fun prepareArchive() {
        open().use { runtime ->
            val choice = assertIs<ArchiveCheck.Ready>(runtime.archive.inspect(destination))
            assertNotNull(runtime.archive.confirm(choice).getOrNull())
            SetupProgress(profile).save(SetupStep.Archive)
        }
    }

    @Test
    fun `mandatory archive validation and cancellation preserve the last confirmed settings`() = runBlocking {
        prepareArchive()
        open().use { runtime ->
            val setup = runtime.setup
            val initial = setup.idle()
            assertEquals(destination, initial.archive.path)
            setup.pick(null)
            assertEquals(initial, setup.idle())
            setup.pick(SetupSelection.capture(profile))
            assertFalse(setup.idle().canAdvance)
            setup.next(setup.state.value)
            assertEquals(SetupStep.Archive, setup.idle().step)
            setup.pick(SetupSelection.capture(fixture.root))
            val draft = setup.idle().archive
            setup.change(draft.copy(kind = ArchiveLayout.Kind.CUSTOM, template = "../{name}"))
            assertFalse(setup.idle().canAdvance)
            assertEquals(destination, runtime.archive.restore().getOrNull()?.settings?.path)
        }
    }

    @Test
    fun `the worker registers the checked source before completion and restart never adds it twice`() = runBlocking {
        prepareArchive()
        open().use {
            val setup = it.setup
            setup.idle()
            setup.next(setup.state.value)
            assertEquals(SetupStep.Folders, setup.idle().step)
        }
        open().use {
            val setup = it.setup
            val initial = setup.idle()
            assertEquals(SetupStep.Folders, initial.step)
            initial.folders.forEachIndexed { index, item -> if (item.checked) setup.toggleFolder(index) }
            setup.pick(SetupSelection.capture(fixture.root))
            setup.idle()
            setup.next(setup.state.value)
            val done = setup.idle()
            assertEquals(SetupStep.Done, done.step)
            assertEquals(listOf(fixture.root), done.folders.map { item -> item.path })
        }
        open().use {
            val setup = it.setup
            assertEquals(SetupStep.Done, setup.idle().step)
            setup.back()
            assertTrue(setup.idle().folders.single().connected)
            setup.next(setup.state.value)
            assertEquals(SetupStep.Done, setup.idle().step)
            setup.next(setup.state.value)
            assertEquals(SetupStep.Feed, setup.idle().step)
        }
        open().use { assertEquals(SetupStep.Feed, it.setup.idle().step) }
    }

    @Test
    fun `returning to folders can reconnect a renamed directory without a duplicate`() = runBlocking {
        prepareArchive()
        open().use { runtime ->
            val setup = runtime.setup
            setup.next(setup.idle())
            setup.idle()
            setup.pick(SetupSelection.capture(fixture.root))
            setup.next(setup.idle())
            assertEquals(SetupStep.Done, setup.idle().step)
            setup.back()
            setup.idle()
            val moved = Files.move(fixture.root, fixture.root.resolveSibling("moved"))
            setup.pick(SetupSelection.capture(moved))
            assertFalse(setup.idle().folders.single().connected)
            setup.next(setup.idle())
            assertEquals(moved, setup.idle().folders.single().path)
            assertEquals(SetupStep.Done, setup.idle().step)
            assertEquals(1, runtime.connections.state.value.connectedSources)
        }
    }

    @Test
    fun `checkpoint failure after connection shows the committed state and retry persists only the step`() =
        runBlocking {
            prepareArchive()
            open().use { runtime ->
                val setup = runtime.setup
                setup.next(setup.idle())
                setup.idle()
                setup.pick(SetupSelection.capture(fixture.root))
                val selected = setup.idle()
                val marker = profile.resolve(SetupConstants.PROGRESS_FILE)
                Files.move(marker, profile.resolve("old-step"))
                Files.createDirectory(marker)
                setup.next(selected)
                val retry = setup.idle()
                assertEquals(SetupStep.Done, retry.pendingStep)
                assertTrue(retry.folders.single().connected)
                Files.move(marker, profile.resolve("unblocked"))
                setup.next(retry)
                assertEquals(null, setup.idle().pendingStep)
                assertEquals(SetupStep.Done, SetupProgress(profile).open())
            }
        }

    @Test
    fun `a picker result cannot silently change to another directory before IO runs`() = runBlocking {
        prepareArchive()
        open().use { runtime ->
            val setup = runtime.setup
            setup.idle()
            val old = SetupSelection.capture(fixture.root)
            fixture.replaceRootWithEmptyFolder()
            setup.pick(old)
            assertEquals(ArchiveCheck.Blocked.REPLACED, setup.idle().archive.check)
            assertFalse(setup.idle().canAdvance)
        }
    }

    @Test
    fun `changing the archive to Pictures removes the old automatic selection`() = runBlocking {
        prepareArchive()
        val local = SetupEnvironment({ fixture.root }, { null })
        assertNotNull(DesktopLibraryRuntime.open(profile, local)).use { runtime ->
            val setup = runtime.setup
            setup.next(setup.idle())
            assertTrue(setup.idle().folders.single().checked)
            setup.back()
            setup.idle()
            setup.pick(SetupSelection.capture(fixture.root))
            setup.next(setup.idle())
            assertTrue(setup.idle().folders.isEmpty())
            setup.next(setup.idle())
            assertEquals(SetupStep.Done, setup.idle().step)
            assertEquals(0, runtime.connections.state.value.connectedSources)
        }
    }

    @Test
    fun `a replaced archive blocks finishing even after skipping folders`() = runBlocking {
        prepareArchive()
        open().use {
            val setup = it.setup
            setup.idle()
            setup.next(setup.state.value)
            setup.idle()
            setup.next(setup.state.value, skipFolders = true)
            assertEquals(SetupStep.Done, setup.idle().step)
            Files.move(destination, destination.resolveSibling("old"))
            Files.createDirectory(destination)
            setup.next(setup.state.value)
            val blocked = setup.idle()
            assertEquals(SetupStep.Archive, blocked.step)
            assertEquals(ArchiveCheck.Blocked.REPLACED, blocked.archive.check)
        }
    }
}
