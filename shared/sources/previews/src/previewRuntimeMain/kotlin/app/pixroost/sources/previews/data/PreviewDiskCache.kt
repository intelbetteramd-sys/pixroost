package app.pixroost.sources.previews.data

import app.pixroost.sources.previews.domain.PreviewConstants
import coil3.disk.DiskCache
import okio.ByteString.Companion.toByteString
import okio.IOException

internal class PreviewDiskCache(private val cache: DiskCache) {
    fun read(key: String): ByteArray? {
        val bytes = try {
            cache.openSnapshot(key)?.use { snapshot ->
                val expected = cache.fileSystem.read(snapshot.metadata) {
                    if (request(PreviewDiskCacheConstants.SHA256_HEX_BYTES + 1)) {
                        null
                    } else {
                        readUtf8()
                    }
                }
                cache.fileSystem.read(snapshot.data) {
                    if (request(PreviewConstants.MAX_BYTES.toLong() + 1)) {
                        null
                    } else {
                        readByteArray().takeIf { it.isNotEmpty() && checksum(it) == expected }
                    }
                }
            }
        } catch (_: IOException) {
            null
        }
        return bytes
    }

    fun write(key: String, bytes: ByteArray) {
        try {
            val editor = cache.openEditor(key) ?: return
            try {
                cache.fileSystem.write(editor.data) { write(bytes) }
                cache.fileSystem.write(editor.metadata) { writeUtf8(checksum(bytes)) }
            } catch (error: IOException) {
                editor.abort()
                throw error
            }
            editor.commit()
        } catch (_: IOException) {
            // Eviction, write errors or an unavailable cache must not lose a generated preview.
        }
    }

    private fun checksum(bytes: ByteArray): String = bytes.toByteString().sha256().hex()
}
