package app.pixroost.sources.folder.data

import java.nio.channels.SeekableByteChannel
import java.nio.file.DirectoryStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchKey
import java.nio.file.WatchService

/** Tree operations that require an already verified root. */
internal open class NioFolderAccess {
    open fun entries(path: Path): DirectoryStream<Path> = Files.newDirectoryStream(path)

    open fun open(path: Path): SeekableByteChannel = Files.newByteChannel(path, NioFolderConstants.READ_NOFOLLOW)

    open fun register(path: Path, service: WatchService): WatchKey = path.register(
        service,
        StandardWatchEventKinds.ENTRY_CREATE,
        StandardWatchEventKinds.ENTRY_MODIFY,
        StandardWatchEventKinds.ENTRY_DELETE,
    )
}
