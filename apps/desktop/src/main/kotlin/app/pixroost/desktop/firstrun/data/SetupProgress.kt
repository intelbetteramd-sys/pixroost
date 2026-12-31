package app.pixroost.desktop.firstrun.data

import app.pixroost.database.DatabaseConstants
import app.pixroost.desktop.firstrun.SetupConstants
import app.pixroost.desktop.firstrun.SetupStep
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes

/** Read under the profile lock, before Room can create the first database. No draft paths are stored here. */
internal class SetupProgress(private val profile: Path) {
    private val file = profile.resolve(SetupConstants.PROGRESS_FILE)

    fun open(): SetupStep {
        if (Files.notExists(file, NOFOLLOW_LINKS)) {
            val existing = Files.isRegularFile(profile.resolve(DatabaseConstants.FILE_NAME), NOFOLLOW_LINKS)
            return if (existing) SetupStep.Feed else SetupStep.Welcome.also(::save)
        }
        check(Files.readAttributes(file, BasicFileAttributes::class.java, NOFOLLOW_LINKS).isRegularFile)
        val value = Files.newInputStream(file, NOFOLLOW_LINKS).use { it.readNBytes(SetupConstants.MAX_STEP_BYTES) }
        return SetupStep.entries.firstOrNull { it.name == value.decodeToString() } ?: SetupStep.Welcome
    }

    fun save(step: SetupStep) {
        val temp = Files.createTempFile(profile, ".setup-", ".tmp")
        try {
            FileChannel.open(temp, WRITE, NOFOLLOW_LINKS).use { channel ->
                val data = ByteBuffer.wrap(step.name.encodeToByteArray())
                while (data.hasRemaining()) channel.write(data)
                channel.force(true)
            }
            Files.move(temp, file, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temp)
        }
    }
}
