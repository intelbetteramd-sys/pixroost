package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.nio.file.attribute.PosixFileAttributeView
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class FolderVideoAccessTest {
    @Test
    fun `a neighbouring change is harmless but revoking read data stops an open video`() = runTest {
        FolderFixture().use { fixture ->
            val file = fixture.write("video.mp4", "hello")
            val scan = NioFolderFiles(1, fixture.root).scan()
            val source = FolderMediaSource(1, fixture.root, DefaultDispatcherProvider, scan.rootIdentity)
            val ref = scan.items.single().ref
            for (paused in listOf(true, false)) {
                val result = source.withVideo(ref) { video ->
                    fixture.write("neighbour-$paused.jpg", "ok")
                    video.validate()
                    assertEquals(1, video.read(0, ByteBuffer.allocate(1)))
                    revoke(file) {
                        val target = ByteBuffer.allocate(1)
                        if (paused) assertFailsWith<IOException> { video.validate() }
                        assertFailsWith<IOException> { video.read(1, target) }
                        assertEquals(0, target.position())
                    }
                }
                assertIs<AppResult.Success<*>>(result, "Revocation could not be exercised: $result")
            }
        }
    }

    @Test
    fun `cancelled path walk stops before the next component`() {
        val owner = Job()
        val path = VideoPath(Path.of("child.mp4").toAbsolutePath(), 0, "root", "file", owner)
        path.checkDirectory(0, "root")
        owner.cancel()
        assertFailsWith<CancellationException> { path.checkDirectory(1, "parent") }
        assertFailsWith<CancellationException> { path.checkFile("file") }
    }

    private fun revoke(file: Path, check: () -> Unit) {
        val permissions = Files.getFileAttributeView(file, PosixFileAttributeView::class.java)
        if (permissions != null) {
            val original = permissions.readAttributes().permissions()
            try {
                permissions.setPermissions(emptySet())
                // A privileged process can still read this inode. CI uses an unprivileged user.
                if (!Files.isReadable(file)) check()
            } finally {
                permissions.setPermissions(original)
            }
        } else {
            val acl = Files.getFileAttributeView(file, AclFileAttributeView::class.java)
            val original = acl.acl
            val deny = AclEntry.newBuilder()
                .setType(AclEntryType.DENY)
                .setPrincipal(acl.owner)
                .setPermissions(AclEntryPermission.READ_DATA)
                .build()
            try {
                acl.acl = listOf(deny) + original
                check()
            } finally {
                acl.acl = original
            }
        }
    }
}
