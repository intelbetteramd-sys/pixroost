package app.pixroost.sources.folder.data

import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes

/** Identity is opaque. A provider without file IDs must not fall back to a path as an independent identity. */
internal object FolderFileIdentity {
    fun read(path: Path, attributes: BasicFileAttributes): String? =
        if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
            WindowsFileIdentity.read(path)
        } else {
            attributes.fileKey()?.toString()
        }
}
