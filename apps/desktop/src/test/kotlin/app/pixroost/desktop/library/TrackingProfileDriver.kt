package app.pixroost.desktop.library

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.util.concurrent.atomic.AtomicInteger

/** Count real native connections independently of Room and the profile owner. */
internal class TrackingProfileDriver(private val beforeClose: () -> Unit = {}) : SQLiteDriver {
    private val driver = BundledSQLiteDriver()
    private val count = AtomicInteger()
    val openCount: Int get() = count.get()
    var rejectOpen = false

    override fun open(fileName: String): SQLiteConnection {
        check(!rejectOpen) { "Fixture failed to open the next connection" }
        val connection = driver.open(fileName)
        count.incrementAndGet()
        return object : SQLiteConnection by connection {
            override fun close() {
                beforeClose()
                connection.close()
                count.decrementAndGet()
            }
        }
    }
}
