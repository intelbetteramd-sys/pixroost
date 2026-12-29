package app.pixroost.desktop.instance

import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.video.DesktopVideo
import kotlinx.coroutines.delay
import java.io.File

/** The installer talks to the matching distribution in this Windows session only. */
internal class DesktopInstance private constructor(val profile: String, private val windows: WindowsInstance?) :
    AutoCloseable {
    suspend fun listenForQuit(onQuit: () -> Unit) {
        if (windows == null) return
        // Never block the Compose thread. Cancellation needs no background thread or native wake-up.
        while (!windows.awaitQuit(0)) delay(POLL_MILLIS)
        onQuit()
    }

    override fun close() {
        windows?.close()
    }

    companion object {
        private const val POLL_MILLIS = 500L
        private const val SUCCESS = 0
        private const val FAILED = 1
        private const val INVALID_ARGUMENTS = 2
        private val isWindows = File.separatorChar == '\\'

        private fun profile(): String = if (DesktopVideo.trial()) "PixroostVideoCheck" else "Pixroost"

        fun tryAcquire(name: String = profile()): DesktopInstance? {
            if (!isWindows) return DesktopInstance(name, null)
            return WindowsInstance.tryAcquire(name)?.let { DesktopInstance(name, it) }
        }

        /** Null means an ordinary app launch. Never fall through to startup for a malformed quit. */
        fun quitExitCode(args: Array<String>, name: () -> String = ::profile): Int? = when {
            "--quit" !in args -> null

            args.size != 1 -> INVALID_ARGUMENTS

            !isWindows -> FAILED

            else -> appCatching {
                WindowsInstance.requestQuit(name())
                SUCCESS
            }.getOrNull() ?: FAILED
        }
    }
}
