package app.pixroost.sources.folder.data

import java.io.IOException
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.Path

/** Private opening buffers have no role in keeper verification. The returned channel owns their lifetime. */
internal object NioFolderSnapshots {
    fun create(root: Path): SeekableByteChannel {
        val directory = Path.of(System.getProperty(NioFolderConstants.TEMP_DIRECTORY_PROPERTY)).toRealPath()
        if (directory.startsWith(root.toRealPath())) throw IOException("Temporary storage overlaps the source folder")
        val path = Files.createTempFile(
            directory,
            NioFolderConstants.SNAPSHOT_PREFIX,
            NioFolderConstants.SNAPSHOT_SUFFIX,
        )
        var opened = false
        try {
            val channel = Files.newByteChannel(path, NioFolderConstants.SNAPSHOT_OPTIONS)
            opened = true
            return channel
        } finally {
            if (!opened) Files.deleteIfExists(path)
        }
    }
}
