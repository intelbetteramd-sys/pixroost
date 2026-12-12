package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.sources.api.domain.model.RemoteRef
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class FolderOriginalAccessTest {
    @Test
    fun `size is checked before opening and fresh validation requires live read access`() = runTest {
        FolderFixture().use { fixture ->
            val path = fixture.write("private.png", "original")
            val source = FolderMediaSource(1, fixture.root, DefaultDispatcherProvider)
            val unpinned = RemoteRef(1, "private.png")
            val ref = assertIs<AppResult.Success<RemoteRef>>(source.validateOriginal(unpinned, 8)).value
            val restore = denyReading(path) ?: return@runTest
            restore.use {
                // A privileged POSIX test process can read even after the read bits are removed.
                if (Files.isReadable(path)) return@runTest
                val denied = AppResult.Failure(PermissionDeniedError())
                assertEquals(denied, source.validateOriginal(ref, 8))
                assertEquals(denied, source.openOriginal(ref, 8))
                val unsupported = AppResult.Failure(UnsupportedOperationError())
                assertEquals(unsupported, source.validateOriginal(ref, 7))
                assertEquals(unsupported, source.openOriginal(ref, 7))
            }
            assertEquals(AppResult.Success(ref), source.validateOriginal(ref, 8))
        }
    }

    private fun denyReading(path: Path): AutoCloseable? {
        val acl = Files.getFileAttributeView(path, AclFileAttributeView::class.java)
        if (acl != null) {
            val saved = acl.acl
            val deny = AclEntry.newBuilder()
                .setType(AclEntryType.DENY)
                .setPrincipal(acl.owner)
                .setPermissions(AclEntryPermission.READ_DATA)
                .build()
            acl.acl = listOf(deny) + saved
            return AutoCloseable { acl.acl = saved }
        }
        return Files.getFileAttributeView(path, PosixFileAttributeView::class.java)?.let { posix ->
            val saved = posix.readAttributes().permissions()
            posix.setPermissions(
                saved - setOf(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.GROUP_READ,
                    PosixFilePermission.OTHERS_READ,
                ),
            )
            AutoCloseable { posix.setPermissions(saved) }
        }
    }
}
