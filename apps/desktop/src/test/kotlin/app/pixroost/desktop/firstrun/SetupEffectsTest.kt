package app.pixroost.desktop.firstrun

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.archive.ArchiveInspector
import app.pixroost.desktop.archive.ArchiveStore
import app.pixroost.desktop.archive.DesktopArchive
import app.pixroost.desktop.firstrun.data.SetupEnvironment
import app.pixroost.desktop.firstrun.data.SetupFolders
import app.pixroost.desktop.firstrun.data.SetupProgress
import app.pixroost.desktop.firstrun.ui.model.SetupState.Notice
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import app.pixroost.desktop.startup.DesktopStartup
import app.pixroost.desktop.startup.StartupEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SetupEffectsTest {
    private class RecordingEntry(private val denied: Boolean) : StartupEntry {
        var writes = 0
        override var command: String? = null
            set(value) {
                writes++
                if (denied) throw IOException()
                field = value
            }
    }

    private suspend fun DesktopSetup.idle() = withTimeout(15_000) { state.first { !it.busy } }

    @Test
    fun `startup is applied only once on explicit completion and failure does not trap the user`() = runBlocking {
        for (scenario in listOf("decline", "accept", "denied")) {
            DesktopLibrarySourcesFixture().use { fixture ->
                fixture.withSession {
                    val profile = fixture.privateDirectory
                    val entry = RecordingEntry(scenario == "denied")
                    val startup = DesktopStartup(profile, profile.resolve("Pixroost.exe"), entry)
                    val archive = DesktopArchive(
                        ArchiveStore(profile),
                        ArchiveInspector(profile, folders::connectedPaths, { null }),
                        DefaultDispatcherProvider,
                    )
                    val setup = DesktopSetup(
                        this@runBlocking,
                        SetupStep.Welcome,
                        SetupProgress(profile),
                        archive,
                        SetupFolders(folders, {
                            error("No registration expected")
                        }, SetupEnvironment({ null }, { null })),
                        { startup },
                        { assertIs<ArchiveCheck.Ready>(archive.inspect(fixture.root)) },
                    )
                    setup.next(setup.state.value)
                    setup.idle()
                    setup.next(setup.state.value)
                    setup.idle()
                    skipAndRepeatStaleActions(setup)
                    assertNull(entry.command)
                    if (scenario == "decline") setup.toggleStartup()
                    if (scenario == "accept") {
                        val marker = profile.resolve(SetupConstants.PROGRESS_FILE)
                        Files.move(marker, profile.resolve("old-step"))
                        Files.createDirectory(marker)
                        setup.next(setup.state.value)
                        val pending = setup.idle()
                        assertEquals(SetupStep.Feed, pending.pendingStep)
                        assertFalse(pending.startupAvailable)
                        assertEquals(1, entry.writes)
                        Files.move(marker, profile.resolve("unblocked"))
                    }
                    setup.next(setup.state.value)
                    if (scenario == "denied") {
                        assertEquals(Notice.Startup, setup.idle().notice)
                        assertFalse(setup.idle().startupAvailable)
                        setup.next(setup.state.value)
                    }
                    assertEquals(SetupStep.Feed, setup.idle().step)
                    assertEquals(scenario == "accept", entry.command != null)
                    assertEquals(if (scenario == "decline") 0 else 1, entry.writes)
                    assertEquals(SetupStep.Feed, SetupProgress(profile).open())
                }
            }
        }
    }

    private suspend fun skipAndRepeatStaleActions(setup: DesktopSetup) {
        val previous = setup.state.value
        setup.next(previous, skipFolders = true)
        assertEquals(SetupStep.Done, setup.idle().step)
        setup.next(previous, skipFolders = true)
        setup.next(previous)
        assertEquals(SetupStep.Done, setup.idle().step)
    }

    @Test
    fun `partial folder failure retains the successful registration and allows retry`() = runBlocking {
        DesktopLibrarySourcesFixture().use { fixture ->
            fixture.withSession {
                val profile = fixture.privateDirectory
                val archive = DesktopArchive(
                    ArchiveStore(profile),
                    ArchiveInspector(profile, folders::connectedPaths, { null }),
                    DefaultDispatcherProvider,
                )
                val directory = Files.createDirectory(profile.resolveSibling("archive"))
                val second = Files.createDirectory(profile.resolveSibling("second"))
                val ready = assertIs<ArchiveCheck.Ready>(archive.inspect(directory))
                assertNotNull(archive.confirm(ready).getOrNull())
                var allowSecond = false
                val connector = SetupFolders(
                    folders,
                    { items ->
                        items.all { item ->
                            val allowed = item.root != second || allowSecond
                            if (allowed) folders.connect(item)
                            allowed
                        }
                    },
                    SetupEnvironment({ null }, { null }),
                )
                val setup = DesktopSetup(
                    this@runBlocking,
                    SetupStep.Folders,
                    SetupProgress(profile),
                    archive,
                    connector,
                    {
                        DesktopStartup(
                            profile,
                            null,
                            object : StartupEntry {
                                override var command: String? = null
                            },
                        )
                    },
                )
                setup.idle()
                setup.pick(SetupSelection.capture(fixture.root))
                setup.idle()
                setup.pick(SetupSelection.capture(second))
                setup.idle()
                setup.next(setup.state.value)
                assertEquals(Notice.Connect, setup.idle().notice)
                assertEquals(1, setup.idle().folders.count { it.connected })
                allowSecond = true
                setup.next(setup.state.value)
                assertEquals(SetupStep.Done, setup.idle().step)
                assertEquals(2, folders.connectedPaths().size)
            }
        }
    }
}
