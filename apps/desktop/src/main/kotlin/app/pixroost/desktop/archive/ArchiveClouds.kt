package app.pixroost.desktop.archive

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

/** Warning only. A null result means the user must identify the folder. */
internal object ArchiveClouds {
    fun detect(path: Path): ArchiveCloud? {
        val windows = System.getProperty("os.name").startsWith("Windows")
        return detect(
            path = path,
            paths = ArchiveCloudPaths.system(Path.of(System.getProperty("user.home")), windows),
            windowsEnvironment = if (windows) System.getenv() else null,
            provider = WindowsCloudRoots::provider,
            accounts = WindowsCloudRoots::oneDriveAccounts,
        )
    }

    internal fun detect(
        path: Path,
        paths: ArchiveCloudPaths,
        windowsEnvironment: Map<String, String>?,
        provider: (Path) -> String?,
        accounts: () -> List<String>,
    ): ArchiveCloud? {
        val target = path.normalize()
        if (windowsEnvironment != null && paths.canProbe(target)) {
            val existing = generateSequence(target) { it.parent }.firstOrNull { Files.exists(it, NOFOLLOW_LINKS) }
            val name = existing?.let(provider)
            if (name != null) return identify(name)
        }
        val dropboxFiles = if (windowsEnvironment != null) {
            ArchiveCloudConstants.appDataVariables.mapNotNull { key ->
                absolute(windowsEnvironment[key])?.resolve("Dropbox/info.json")
            }
        } else {
            listOf(paths.home.resolve(".dropbox/info.json"))
        }
        return when {
            windowsEnvironment != null && paths.inOneDrive(target, windowsEnvironment, accounts) ->
                ArchiveCloud.ONEDRIVE

            dropboxFiles.any { paths.inDropbox(target, it) } -> ArchiveCloud.DROPBOX

            else -> ArchiveCloudConstants.directories.entries.firstOrNull { (_, names) ->
                names.any { paths.contains(paths.home.resolve(it), target) }
            }?.key
        }
    }

    private fun identify(name: String): ArchiveCloud = when (val provider = name.trim().lowercase()) {
        "microsoft onedrive", "onedrive" -> ArchiveCloud.ONEDRIVE

        "google drive for desktop" -> ArchiveCloud.GOOGLE_DRIVE

        "icloud" -> ArchiveCloud.ICLOUD

        else -> ArchiveCloudConstants.directories.entries.firstOrNull { (_, names) ->
            names.any { it.equals(provider, ignoreCase = true) }
        }?.key ?: ArchiveCloud.OTHER
    }

    private fun ArchiveCloudPaths.inOneDrive(
        path: Path,
        environment: Map<String, String>,
        accounts: () -> List<String>,
    ): Boolean {
        val variables = ArchiveCloudConstants.oneDriveVariables.mapNotNull { environment[it] }
        return variables.any { contains(absolute(it), path) } || accounts().any { contains(absolute(it), path) }
    }

    private fun ArchiveCloudPaths.inDropbox(path: Path, config: Path): Boolean {
        val file = canonical(config.parent)?.resolve(config.fileName)
        if (file == null || !canProbe(file) || !Files.isRegularFile(file, NOFOLLOW_LINKS)) return false
        return try {
            val bytes = Files.newInputStream(file, NOFOLLOW_LINKS).use {
                it.readNBytes(ArchiveCloudConstants.MAX_INFO_BYTES + 1)
            }
            val info = bytes.takeIf { it.size <= ArchiveCloudConstants.MAX_INFO_BYTES }
                ?.let { Json.parseToJsonElement(it.decodeToString()) as? JsonObject }
            listOf("personal", "business").any { account ->
                val root = (info?.get(account) as? JsonObject)?.get("path") as? JsonPrimitive
                contains(absolute(root?.content), path)
            }
        } catch (_: IOException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun absolute(value: String?): Path? = try {
        value?.let { Path.of(it).normalize() }?.takeIf { it.isAbsolute && it.nameCount > 0 }
    } catch (_: InvalidPathException) {
        null
    }
}
