package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NioFolderFilesLinksTest {
    @Test
    fun `hard links keep separate paths and share the same file identity`() = runTest {
        FolderFixture().use { fixture ->
            val original = fixture.write("original.jpg", "abc")
            val alias = fixture.root.resolve("alias.jpg")
            if (!tryLink { Files.createLink(alias, original) }) return@runTest
            fixture.write("copy.jpg", "abc")

            val items = NioFolderFiles(1, fixture.root).scan().items.associateBy { it.ref.key }
            val originalItem = items.getValue("original.jpg")
            val aliasItem = items.getValue("alias.jpg")
            val copy = items.getValue("copy.jpg")
            assertEquals(assertNotNull(originalItem.fileId), aliasItem.fileId)
            assertEquals(originalItem.ref.revision, aliasItem.ref.revision)
            assertNotEquals(originalItem.ref.revision, copy.ref.revision)
        }
    }

    @Test
    fun `replacing the configured directory changes the root identity`() = runTest {
        FolderFixture().use { fixture ->
            val files = NioFolderFiles(1, fixture.root)
            val before = assertNotNull(files.scan().rootIdentity)
            Files.move(fixture.root, fixture.outside.resolve("old-root"))
            Files.createDirectory(fixture.root)

            assertNotEquals(before, assertNotNull(files.scan().rootIdentity))
        }
    }

    @Test
    fun `scan and open reject links to files directories and configured ancestors`() = runTest {
        FolderFixture().use { fixture ->
            val outsideImage = Files.writeString(fixture.outside.resolve("private.jpg"), "private")
            val fileLink = fixture.root.resolve("link.jpg")
            if (!tryLink { Files.createSymbolicLink(fileLink, outsideImage) }) return@runTest
            val directoryLink = Files.createSymbolicLink(fixture.root.resolve("linked-dir"), fixture.outside)
            Files.createDirectory(fixture.outside.resolve("nested"))

            assertLinksAreExcluded(fixture, directoryLink)
            val videoLink = fixture.root.resolve("link.mp4")
            Files.createSymbolicLink(videoLink, outsideImage)
            assertVideoLinkExcluded(fixture, videoLink)
            assertEquals(InventoryCoverage.COMPLETE, NioFolderFiles(1, fixture.root).scan().coverage)
            assertFailsWith<NoSuchFileException> {
                NioFolderFiles(1, fixture.root).open(RemoteRef(1, fileLink.fileName.toString()))
            }
            val files = NioFolderFiles(1, fixture.root)
            val identity = assertNotNull(files.rootIdentity())
            val ref = RemoteRef(1, fileLink.fileName.toString())
            assertFailsWith<NoSuchFileException> {
                files.openOriginal(ref, 1024, identity, currentCoroutineContext())
            }
        }
    }

    @Test
    fun `Windows junctions are excluded and prevent confirming absence`() = runTest {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return@runTest
        FolderFixture().use { fixture ->
            if (Files.getFileStore(fixture.root).type() != "NTFS") return@runTest
            Files.writeString(fixture.outside.resolve("private.jpg"), "private")
            Files.createDirectory(fixture.outside.resolve("nested"))
            val junction = fixture.root.resolve("junction")
            createJunction(junction, fixture.outside)

            assertLinksAreExcluded(fixture, junction)
            val snapshot = NioFolderFiles(1, fixture.root).scan()
            assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, snapshot.coverage)
            assertEquals(InventoryCoverage.ACCESSIBLE_ONLY, snapshot.copy(items = emptyList()).coverage)
        }
    }

    private suspend fun assertLinksAreExcluded(fixture: FolderFixture, link: Path) {
        fixture.write("visible.jpg", "visible")
        val files = NioFolderFiles(1, fixture.root)
        assertEquals("visible.jpg", files.scan().items.single().ref.key)
        val linkedFile = fixture.root.relativize(link.resolve("private.jpg")).toString()
        assertFailsWith<NoSuchFileException> { files.open(RemoteRef(1, linkedFile)) }
        val identity = assertNotNull(files.rootIdentity())
        assertFailsWith<NoSuchFileException> { files.validateOriginal(RemoteRef(1, linkedFile), 1024, identity) }
        assertFailsWith<NoSuchFileException> {
            files.openOriginal(RemoteRef(1, linkedFile), 1024, identity, currentCoroutineContext())
        }
        assertFailsWith<NoSuchFileException> { NioFolderFiles(1, link).scan() }
        assertFailsWith<NoSuchFileException> { NioFolderFiles(1, link.resolve("nested")).scan() }
        assertEquals("private", Files.readString(fixture.outside.resolve("private.jpg")))
        Files.writeString(fixture.outside.resolve("private.mp4"), "private")
        assertVideoLinkExcluded(fixture, link.resolve("private.mp4"))
    }

    private suspend fun assertVideoLinkExcluded(fixture: FolderFixture, path: Path) {
        val files = NioFolderFiles(1, fixture.root)
        val ref = RemoteRef(1, fixture.root.relativize(path).toString(), "pinned:must-not-open")
        val identity = assertNotNull(files.rootIdentity())
        assertFailsWith<IOException> {
            files.withVideo(ref, identity) { error("Linked file reached the video consumer") }
        }
    }

    private fun tryLink(create: () -> Path): Boolean = try {
        create()
        true
    } catch (_: UnsupportedOperationException) {
        false
    } catch (_: FileSystemException) {
        false
    }

    private fun createJunction(path: Path, target: Path) {
        require(
            listOf(path, target).all { entry ->
                entry.isAbsolute && entry == entry.normalize() &&
                    entry.toString().none { it == '"' || it == '\r' || it == '\n' }
            },
        )
        // Quoted environment expansion keeps fixture paths out of command syntax; /v:off preserves literal '!'.
        val command = ProcessBuilder(
            "cmd.exe",
            "/d",
            "/v:off",
            "/c",
            "mklink /J \"%PIXROOST_TEST_JUNCTION%\" \"%PIXROOST_TEST_TARGET%\"",
        )
        command.environment()["PIXROOST_TEST_JUNCTION"] = path.toString()
        command.environment()["PIXROOST_TEST_TARGET"] = target.toString()
        val process = command.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS), "Timed out while creating test junction")
            assertEquals(0, process.exitValue(), "Windows could not create the test junction")
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
