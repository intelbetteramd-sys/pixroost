package app.pixroost.database

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** Durable across processes and shared by all readers in the WAL pool, unlike connection-local counters. */
internal object FeedRevisionTriggers : RoomDatabase.Callback() {
    override suspend fun onCreate(connection: SQLiteConnection) = install(connection)

    fun install(connection: SQLiteConnection) {
        connection.execSQL("INSERT OR IGNORE INTO feed_revision(id, revision) VALUES (1, 0)")
        for (table in listOf("asset", "source", "instance")) {
            for (event in listOf("INSERT", "UPDATE", "DELETE")) {
                connection.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS feed_${table}_$event AFTER $event ON $table
                    BEGIN UPDATE feed_revision SET revision = revision + 1 WHERE id = 1; END
                    """.trimIndent(),
                )
            }
        }
    }
}
