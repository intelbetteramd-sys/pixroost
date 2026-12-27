package app.pixroost.feature.library.ui

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.util.concurrent.atomic.AtomicInteger

/** Count executions rather than prepares: Room reuses prepared statements. */
internal class FeedQueryCounter : SQLiteDriver {
    private val driver = BundledSQLiteDriver()
    val reads = AtomicInteger()
    val summaries = AtomicInteger()

    override fun open(fileName: String): SQLiteConnection {
        val database = driver.open(fileName)
        return object : SQLiteConnection by database {
            override fun prepare(sql: String): SQLiteStatement {
                val stmt = database.prepare(sql)
                val text = sql.trimStart().uppercase()
                val query = text.startsWith("SELECT") || text.startsWith("WITH")
                if (!query || "ROOM_TABLE_MODIFICATION_LOG" in text) return stmt
                val summary = "AS NEWESTASSETID" in text
                return object : SQLiteStatement by stmt {
                    private var fresh = true

                    override fun reset() {
                        stmt.reset()
                        fresh = true
                    }

                    override fun step(): Boolean {
                        if (fresh) {
                            reads.incrementAndGet()
                            if (summary) summaries.incrementAndGet()
                            fresh = false
                        }
                        return stmt.step()
                    }
                }
            }
        }
    }
}
