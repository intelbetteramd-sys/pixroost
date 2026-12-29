package app.pixroost.desktop.shell

import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.DesktopConstants
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchService
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.FileTime
import javax.swing.Timer

/** Linux reports a touch of the profile lock as IN_ATTRIB (ENTRY_MODIFY). Never reopen it in the owner. */
internal class LinuxWindowRequests private constructor(private val watch: WatchService, show: () -> Unit) :
    AutoCloseable {
    private val timer = Timer(POLL_MILLIS) {
        val key = watch.poll() ?: return@Timer
        val requested = key.pollEvents().any { event ->
            event.context()?.toString() ==
                DesktopConstants.PROFILE_LOCK_FILE
        }
        key.reset()
        if (requested) show()
    }.apply { start() }

    override fun close() {
        timer.stop()
        watch.close()
    }

    companion object {
        private const val POLL_MILLIS = 500
        val supported = System.getProperty("os.name").startsWith("Linux")

        fun request(directory: Path): Boolean = appCatching {
            val file = directory.resolve(DesktopConstants.PROFILE_LOCK_FILE)
            val view = Files.getFileAttributeView(file, BasicFileAttributeView::class.java, LinkOption.NOFOLLOW_LINKS)
            check(view.readAttributes().isRegularFile)
            view.setTimes(FileTime.fromMillis(System.currentTimeMillis()), null, null)
            true
        }.getOrNull() == true

        fun listen(directory: Path, show: () -> Unit): LinuxWindowRequests? = appCatching {
            val watch = directory.fileSystem.newWatchService()
            try {
                directory.register(watch, StandardWatchEventKinds.ENTRY_MODIFY)
                LinuxWindowRequests(watch, show)
            } catch (failure: java.io.IOException) {
                watch.close()
                throw failure
            }
        }.getOrNull()
    }
}
