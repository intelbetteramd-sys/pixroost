package app.pixroost.desktop.library

import java.nio.file.Path

/** Separate JVM. After signalling ownership, keep the descriptor open until the parent kills us. */
internal object DesktopProfileProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        val lock = DesktopProfileLock.tryAcquire(Path.of(args.single()))
        if (lock == null) {
            println("busy")
        } else {
            lock.use {
                println("acquired")
                System.`in`.read()
            }
        }
    }
}
