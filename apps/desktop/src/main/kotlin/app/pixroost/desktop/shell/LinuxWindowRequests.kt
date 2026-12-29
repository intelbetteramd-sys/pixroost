package app.pixroost.desktop.shell

import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import java.awt.EventQueue
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.FileTime
import java.security.MessageDigest
import kotlin.time.TimeSource

/** The profile lock must never be reopened in the owner, even to signal another launch. */
internal class LinuxWindowRequests private constructor(channel: Channel, show: () -> Unit) : AutoCloseable {
    @Volatile
    private var closed = false
    private val started = System.currentTimeMillis()
    private val worker = Thread.startVirtualThread {
        appCatching {
            while (!closed) {
                val stamp = channel.pending(started)
                if (stamp != null) {
                    EventQueue.invokeAndWait { if (!closed) show() }
                    if (!closed) channel.acknowledge(stamp)
                }
                Thread.sleep(POLL_MILLIS)
            }
        }
    }

    override fun close() {
        closed = true
        worker.interrupt()
    }

    // Both markers are direct children of the private profile. Never traverse a marker as a parent.
    internal class Channel(private val directory: Path, session: String, wayland: String, display: String) {
        private val key = MessageDigest.getInstance("SHA-256")
            .digest("$session\u0000$wayland\u0000$display".encodeToByteArray()).toHexString()
        private val marker = directory.resolve(".show-$key")
        private val receipt = directory.resolve(".shown-$key")

        fun listen(show: () -> Unit): LinuxWindowRequests = LinuxWindowRequests(this, show)

        fun request(): Boolean = appCatching {
            check(!EventQueue.isDispatchThread())
            // Create the receipt last so initial directory timestamps don't look like a request.
            check(Files.isDirectory(directory, NOFOLLOW_LINKS))
            Files.createDirectories(marker)
            Files.createDirectories(receipt)
            val previous = maxOf(marker.stamp(), receipt.stamp())
            val stamp = maxOf(System.currentTimeMillis(), previous + 1)
            marker.touch(stamp)
            val start = TimeSource.Monotonic.markNow()
            while (start.elapsedNow().inWholeMilliseconds < TIMEOUT_MILLIS) {
                // One show can satisfy several concurrent launches.
                if (receipt.stamp() >= stamp) return@appCatching true
                if (marker.stamp() < stamp) marker.touch(stamp)
                Thread.sleep(RETRY_MILLIS)
            }
            false
        }.getOrNull() == true

        fun pending(started: Long): Long? {
            if (!Files.isDirectory(directory, NOFOLLOW_LINKS) || !Files.isDirectory(receipt, NOFOLLOW_LINKS)) {
                return null
            }
            val stamp = marker.stamp()
            return stamp.takeIf { it >= started && it > receipt.stamp() }
        }

        fun acknowledge(stamp: Long) = receipt.touch(stamp)

        private fun Path.view(): BasicFileAttributeView =
            Files.getFileAttributeView(this, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)

        private fun Path.stamp(): Long {
            val attributes = view().readAttributes()
            check(attributes.isDirectory)
            return attributes.lastModifiedTime().toMillis()
        }

        private fun Path.touch(stamp: Long) {
            val view = view()
            check(view.readAttributes().isDirectory)
            view.setTimes(FileTime.fromMillis(stamp), null, null)
        }
    }

    companion object {
        private const val POLL_MILLIS = 250L
        private const val RETRY_MILLIS = 25L
        private const val TIMEOUT_MILLIS = 2_000L
        val supported = System.getProperty("os.name").startsWith("Linux")

        private fun channel(directory: Path): Channel? {
            val session = System.getenv("XDG_SESSION_ID").orEmpty()
            val wayland = System.getenv("WAYLAND_DISPLAY").orEmpty()
            val display = System.getenv("DISPLAY").orEmpty()
            if (wayland.isBlank() && display.isBlank()) return null
            return Channel(directory, session, wayland, display)
        }

        fun request(directory: Path): Boolean = channel(directory)?.request() == true

        fun listen(directory: Path, show: () -> Unit): LinuxWindowRequests? = channel(directory)?.listen(show)
    }
}
