package app.pixroost.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Every migration between schema versions, in the order they were written.
 *
 * Each version exports its schema and extends DatabaseMigrationTest to cover preservation of existing data.
 */
object DatabaseMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL("DROP INDEX asset_taken_at")
            connection.execSQL("CREATE INDEX asset_taken_at ON asset (taken_at DESC, id DESC)")
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE instance ADD COLUMN is_accessible INTEGER NOT NULL DEFAULT 1")
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE feed_revision (id INTEGER NOT NULL PRIMARY KEY, revision INTEGER NOT NULL)",
            )
            FeedRevisionTriggers.install(connection)
        }
    }

    val all: List<Migration> = listOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
