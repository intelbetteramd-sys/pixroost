package app.pixroost.desktop.archive

import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.archive.ArchiveCheck.Blocked
import app.pixroost.desktop.archive.ArchiveCheck.Ready
import app.pixroost.sources.folder.data.ArchiveDirectoryIdentity
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

/** One inspection never writes to the proposed destination or walks the library. */
internal class ArchiveInspector(
    private val profile: Path,
    private val sources: suspend () -> List<Path>,
    private val cloud: (Path) -> ArchiveCloud? = ArchiveClouds::detect,
    private val space: (Path) -> Long = { Files.getFileStore(it).usableSpace },
    private val writable: (Path) -> Boolean = Files::isWritable,
    private val directory: suspend (Path) -> ArchiveDirectoryIdentity = ArchiveDirectoryIdentity.Companion::inspect,
    private val defaultPictures: Path = Path.of(System.getProperty("user.home"), "Pictures", "Pixroost"),
) {
    suspend fun inspect(path: Path, expected: String? = null, mounts: ArchiveMounts? = null): ArchiveCheck =
        appCatching({ StorageError() }) {
            when {
                !path.isAbsolute || path != path.normalize() || path.parent == null -> Blocked.INVALID_PATH
                overlaps(path, profile) -> Blocked.PRIVATE_STORAGE
                else -> checkDirectory(path, expected, mounts ?: ArchiveMounts.system())
            }
        }.getOrNull() ?: Blocked.UNAVAILABLE

    private suspend fun checkDirectory(path: Path, expected: String?, mounts: ArchiveMounts): ArchiveCheck {
        // Only a new choice may propose a missing leaf. A saved path must never be recreated on restore.
        val existing = !Files.notExists(path, NOFOLLOW_LINKS)
        if (!existing && expected != null) return Blocked.UNAVAILABLE
        val anchor = when {
            existing -> path
            path == defaultPictures && Files.notExists(path.parent, NOFOLLOW_LINKS) -> path.parent.parent
            else -> path.parent
        }
        val identity = directory(anchor)
        val actual = anchor.toRealPath()
        val destination = actual.resolve(anchor.relativize(path))
        return when {
            mounts.overlaps(destination, profile.toRealPath()) -> Blocked.PRIVATE_STORAGE
            intersects(identity, existing, directory(profile)) -> Blocked.PRIVATE_STORAGE
            expected != null && identity.id != expected -> Blocked.REPLACED
            !Files.isReadable(actual) || !writable(actual) -> Blocked.NOT_WRITABLE
            else -> assess(destination, actual, identity, mounts)
        }
    }

    private suspend fun assess(
        destination: Path,
        anchor: Path,
        identity: ArchiveDirectoryIdentity,
        mounts: ArchiveMounts,
    ): ArchiveCheck {
        val bytes = space(anchor)
        if (bytes <= 0L) return Blocked.NO_SPACE
        val nonEmpty = destination == anchor && Files.newDirectoryStream(anchor).use { it.iterator().hasNext() }
        val overlaps = sources().any { source ->
            mounts.overlaps(destination, source) || mounts.overlaps(destination, canonicalOrOriginal(source)) ||
                appCatching({ StorageError() }) {
                    intersects(identity, destination == anchor, directory(source))
                }.getOrNull() == true
        }
        val detected = cloud(destination) ?: ArchiveCloud.OTHER.takeIf { identity.cloud }
        check(directory(anchor).id == identity.id)
        return Ready(destination, anchor, identity.id, bytes, nonEmpty, overlaps, detected)
    }

    // Real paths alone cannot distinguish a second mount of the same directory.
    // For a planned leaf its parent may be a common ancestor of otherwise unrelated folders.
    private fun intersects(
        anchor: ArchiveDirectoryIdentity,
        existing: Boolean,
        other: ArchiveDirectoryIdentity,
    ): Boolean = anchor.includes(other) || (existing && other.includes(anchor))

    private fun canonicalOrOriginal(path: Path): Path =
        appCatching({ StorageError() }) { path.toRealPath() }.getOrNull() ?: path

    private fun overlaps(a: Path, b: Path) = a.startsWith(b) || b.startsWith(a)
}
