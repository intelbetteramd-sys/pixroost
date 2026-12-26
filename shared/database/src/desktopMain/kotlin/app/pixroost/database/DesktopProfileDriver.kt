package app.pixroost.database

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/** Owns even connections whose opening coroutine was cancelled before Room registered them in its pool. */
class DesktopProfileDriver(private val driver: SQLiteDriver = BundledSQLiteDriver()) :
    SQLiteDriver by driver,
    AutoCloseable {
    private val handles = mutableSetOf<Handle>()
    private var closed = false

    override fun open(fileName: String): SQLiteConnection = synchronized(handles) {
        check(!closed) { "Profile already closed" }
        Handle(driver.open(fileName)).also { handles.add(it) }
    }

    /** Called after all query jobs have finished and Room has closed the connections it owns. */
    override fun close() {
        val remaining = synchronized(handles) {
            closed = true
            handles.toList()
        }
        var failure: Throwable? = null
        for (handle in remaining) {
            runCatching { handle.close() }.onFailure { error ->
                val first = failure
                if (first == null) failure = error else first.addSuppressed(error)
            }
        }
        failure?.let { throw it }
    }

    private inner class Handle(private val connection: SQLiteConnection) : SQLiteConnection by connection {
        override fun close() {
            synchronized(handles) {
                if (handles.remove(this)) connection.close()
            }
        }
    }
}
