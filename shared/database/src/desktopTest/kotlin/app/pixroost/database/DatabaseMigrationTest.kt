package app.pixroost.database

import androidx.room3.RoomDatabase
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.database.model.CleanupStatus
import app.pixroost.database.model.InstanceState
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * How migrations are tested. Each schema version is exported to `schemas/` by the Room plugin.
 * A new version adds a test that creates the database at the old version, fills it with rows,
 * runs `runMigrationsAndValidate` with [DatabaseMigrations.all] and checks that the rows survived.
 */
class DatabaseMigrationTest {
    private val directory: Path = Files.createTempDirectory("pixroost-migration")

    @get:Rule
    val helper = MigrationTestHelper(
        schemaDirectoryPath = schemaDirectory,
        databasePath = directory.resolve(DatabaseConstants.FILE_NAME),
        driver = BundledSQLiteDriver(),
        databaseClass = PixroostDatabase::class,
    )

    @AfterTest
    fun tearDown() {
        directory.toFile().deleteRecursively()
    }

    @Test
    fun everyVersionHasAnExportedSchema() {
        for (version in 1..DatabaseConstants.VERSION) {
            val file = schemaDirectory.resolve(PixroostDatabase::class.qualifiedName.orEmpty()).resolve("$version.json")
            assertTrue(Files.exists(file), "Missing exported schema $file; commit it with the schema change")
        }
    }

    @Test
    fun migrationsFormAChainToTheCurrentVersion() {
        val container = RoomDatabase.MigrationContainer().apply { addMigrations(DatabaseMigrations.all) }

        if (DatabaseConstants.VERSION > 1) {
            assertNotNull(container.findMigrationPath(start = 1, end = DatabaseConstants.VERSION))
        } else {
            assertTrue(DatabaseMigrations.all.isEmpty(), "Version 1 has nothing to migrate from")
        }
    }

    @Test
    fun databaseCreatedFromTheFirstSchemaOpensWithTheCurrentCode() = runTest {
        helper.createDatabase(version = 1).use(::seedInventoryAndJournal)
        helper.runMigrationsAndValidate(DatabaseConstants.VERSION, DatabaseMigrations.all).close()
        assertMigratedRows()
    }

    @Test
    fun visibilityMigrationDefaultsExistingCopiesToAccessibleAndPreservesProof() = runTest {
        helper.createDatabase(version = 2).use(::seedInventoryAndJournal)
        helper.runMigrationsAndValidate(DatabaseConstants.VERSION, DatabaseMigrations.all).close()
        assertMigratedRows()
    }

    @Test
    fun revisionMigrationPreservesVisibilityAndTracksFutureWrites() = runTest {
        helper.createDatabase(version = 3).use { connection ->
            seedInventoryAndJournal(connection)
            connection.execSQL("UPDATE instance SET is_accessible = 0 WHERE id = 2")
        }
        helper.runMigrationsAndValidate(DatabaseConstants.VERSION, DatabaseMigrations.all).close()
        assertMigratedRows(secondAccessible = false)
        val database = pixroostDatabaseBuilder(directory.toFile())
            .applyPixroostDefaults(DefaultDispatcherProvider).build()
        try {
            val dao = database.assetFeedDao()
            val old = dao.revision()
            assertEquals(false, database.instanceDao().getById(2)?.isAccessible)
            database.instanceIndexDao().setAccessibility(listOf(2L), true)
            assertTrue(old != dao.revision())
        } finally {
            database.close()
        }
    }

    private suspend fun assertMigratedRows(secondAccessible: Boolean = true) {
        val database = pixroostDatabaseBuilder(directory.toFile())
            .applyPixroostDefaults(DefaultDispatcherProvider)
            .build()
        try {
            assertEquals(listOf("Dropbox"), database.sourceDao().getAll().map { it.title })
            assertEquals("checkpoint", database.sourceDao().getById(1)?.syncCursor)
            val asset = assertNotNull(database.assetDao().getById(1))
            assertEquals(123L, asset.takenAt)
            assertEquals(1L, asset.bestInstanceId)
            val copies = database.instanceDao().getByAsset(1)
            assertEquals(listOf(1L, 2L), copies.map { it.id })
            assertTrue(copies.all { it.state == InstanceState.PRESENT })
            assertEquals(listOf(true, secondAccessible), copies.map { it.isAccessible })
            val original = assertNotNull(database.instanceDao().getById(1))
            assertEquals("first", original.remoteKey)
            assertEquals("r1", original.revision)
            assertEquals("r1", original.hashedRevision)
            assertEquals(100L, original.verifiedAt)
            assertContentEquals(ByteArray(32), assertNotNull(original.sha256))
            val journal = assertNotNull(database.cleanupActionDao().getById(1))
            assertEquals("plan", journal.planId)
            assertEquals(CleanupStatus.PLANNED, journal.status)
            assertEquals(1L, journal.instanceId)
            assertEquals(2L, journal.keeperInstanceId)
            assertContentEquals(ByteArray(32), journal.deletedSha256)
            assertContentEquals(ByteArray(32), journal.keeperSha256)
            assertEquals(listOf(1L), database.assetFeedDao().getFeedPage(limit = 10).map { it.id })
        } finally {
            database.close()
        }
    }

    private fun seedInventoryAndJournal(connection: SQLiteConnection) {
        connection.execSQL(
            "INSERT INTO source (kind, title, status, sync_cursor) VALUES ('DROPBOX', 'Dropbox', 'OK', 'checkpoint')",
        )
        connection.execSQL("INSERT INTO asset (id, media_type, taken_at) VALUES (1, 'PHOTO', 123)")
        connection.execSQL(
            """
            INSERT INTO instance (
                id, asset_id, source_id, remote_key, quality, state, last_seen_at,
                revision, sha256, hashed_revision, verified_at
            ) VALUES
                (1, 1, 1, 'first', 'ORIGINAL', 'PRESENT', 100, 'r1', zeroblob(32), 'r1', 100),
                (2, 1, 1, 'mirror', 'UNKNOWN', 'PRESENT', 100, 'r1', zeroblob(32), NULL, NULL)
            """.trimIndent(),
        )
        connection.execSQL("UPDATE asset SET best_instance_id = 1 WHERE id = 1")
        connection.execSQL(
            """
            INSERT INTO cleanup_action (
                id, plan_id, instance_id, source_kind, source_title, remote_key, deleted_sha256,
                keeper_kind, keeper_instance_id, keeper_title, keeper_sha256, action, status
            ) VALUES (
                1, 'plan', 1, 'DROPBOX', 'Dropbox', 'first', zeroblob(32),
                'INSTANCE', 2, 'Dropbox', zeroblob(32), 'TRASH', 'PLANNED'
            )
            """.trimIndent(),
        )
    }

    private companion object {
        val schemaDirectory: Path = Path.of("schemas")
    }
}
