package app.pixroost.desktop.archive

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes

/** The desktop profile lock serialises processes. Replace a complete record or keep the previous one. */
internal class ArchiveStore(private val directory: Path) {
    private val file = directory.resolve(FILE_NAME)

    fun read(): ArchiveSettings? {
        val bytes = try {
            val attributes = Files.readAttributes(file, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(attributes.isRegularFile && !attributes.isOther)
            Files.newInputStream(file, NOFOLLOW_LINKS).use { it.readNBytes(MAX_BYTES + 1) }
        } catch (_: NoSuchFileException) {
            return null
        }
        require(bytes.size <= MAX_BYTES)
        val json = Json.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)) as JsonObject
        require(json.string("version") == VERSION)
        val kind = ArchiveLayout.Kind.valueOf(json.string("layout"))
        val layout = if (kind == ArchiveLayout.Kind.CUSTOM) {
            requireNotNull(ArchiveLayout.custom(json.string("template")))
        } else {
            ArchiveLayout.preset(kind)
        }
        val answer = when (val value = json.string("answer")) {
            "UNANSWERED" -> null
            "UNKNOWN" -> ArchiveSettings.Answer.Unknown
            "LOCAL" -> ArchiveSettings.Answer.Local
            else -> ArchiveSettings.Answer.Synced(ArchiveCloud.valueOf(value))
        }
        val path = Path.of(json.string("path"))
        require(path.isAbsolute && path == path.normalize())
        return ArchiveSettings(path, json.string("identity"), layout, answer)
    }

    suspend fun write(settings: ArchiveSettings, validate: suspend () -> Unit) {
        val bytes = buildJsonObject {
            put("version", VERSION)
            put("path", settings.path.toString())
            put("identity", settings.identity)
            put("layout", settings.layout.kind.name)
            if (settings.layout.kind == ArchiveLayout.Kind.CUSTOM) put("template", settings.layout.template)
            put(
                "answer",
                when (val answer = settings.answer) {
                    null -> "UNANSWERED"
                    ArchiveSettings.Answer.Unknown -> "UNKNOWN"
                    ArchiveSettings.Answer.Local -> "LOCAL"
                    is ArchiveSettings.Answer.Synced -> answer.cloud.name
                },
            )
        }.toString().encodeToByteArray()
        require(bytes.size <= MAX_BYTES)
        val temporary = Files.createTempFile(directory, ".archive-", ".tmp")
        try {
            FileChannel.open(temporary, WRITE, NOFOLLOW_LINKS).use { channel ->
                val data = ByteBuffer.wrap(bytes)
                while (data.hasRemaining()) channel.write(data)
                channel.force(true)
            }
            validate()
            // The atomic move is the commit point. Until then cancellation leaves the old record intact.
            currentCoroutineContext().ensureActive()
            Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            // Only our private staging file. Never clean up anything in the chosen archive.
            Files.deleteIfExists(temporary)
        }
    }

    private fun JsonObject.string(key: String): String {
        val field = getValue(key) as JsonPrimitive
        require(field.isString && field.content.isNotBlank())
        return field.content
    }

    companion object {
        const val FILE_NAME = "archive-settings.json"
        private const val VERSION = "1"
        private const val MAX_BYTES = 64 * 1024
    }
}
