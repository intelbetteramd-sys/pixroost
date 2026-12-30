package app.pixroost.desktop.instance

import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import app.pixroost.desktop.video.DesktopVideo
import java.io.File
import javax.swing.Timer

/** The installer talks to the matching distribution in this Windows session only. */
internal class DesktopInstance private constructor(val profile: String, private val windows: WindowsInstance?) :
    AutoCloseable {
    // Keep trailing-lambda calls bound to quit.
    fun listenForQuit(onQuit: () -> Unit): AutoCloseable = listenForQuit(onQuit, onShow = {})

    /** Both Compose and Swing modal dialogs dispatch on the EDT. Never block that thread. */
    fun listenForQuit(onQuit: () -> Unit, onShow: () -> Unit = {}): AutoCloseable {
        if (windows == null) return AutoCloseable {}
        val timer = Timer(POLL_MILLIS, null)
        timer.initialDelay = 0
        timer.addActionListener {
            when (checkNotNull(windows.awaitSignal(0))) {
                WindowsInstance.Signal.QUIT -> {
                    timer.stop()
                    onQuit()
                }

                WindowsInstance.Signal.SHOW -> onShow()

                WindowsInstance.Signal.NONE -> Unit
            }
        }
        timer.start()
        return AutoCloseable { timer.stop() }
    }

    override fun close() {
        windows?.close()
    }

    companion object {
        private const val POLL_MILLIS = 500
        private const val SUCCESS = 0
        private const val FAILED = 1
        private const val INVALID_ARGUMENTS = 2
        private val isWindows = File.separatorChar == '\\'

        private fun profile(): String = if (DesktopVideo.trial()) "PixroostVideoCheck" else "Pixroost"

        fun tryAcquire(name: String = profile()): DesktopInstance? = tryAcquire(name, activateExisting = true)

        fun tryAcquire(name: String = profile(), activateExisting: Boolean): DesktopInstance? {
            if (!isWindows) return DesktopInstance(name, null)
            return WindowsInstance.tryAcquire(name, activateExisting)?.let { DesktopInstance(name, it) }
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
