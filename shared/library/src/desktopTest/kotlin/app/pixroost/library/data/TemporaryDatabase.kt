package app.pixroost.library.data

import androidx.room3.useWriterConnection
import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.database.PixroostDatabase
import app.pixroost.database.applyPixroostDefaults
import app.pixroost.database.pixroostDatabaseBuilder
import java.nio.file.Files

internal class TemporaryDatabase : AutoCloseable {
    private val directory = Files.createTempDirectory("pixroost-library")
    var database = open()
        private set

    fun reopen() {
        database.close()
        database = open()
    }

    suspend fun execute(sql: String) {
        database.useWriterConnection { connection -> connection.usePrepared(sql) { it.step() } }
    }

    private fun open(): PixroostDatabase = pixroostDatabaseBuilder(directory.toFile())
        .applyPixroostDefaults(DefaultDispatcherProvider)
        .build()

    override fun close() {
        database.close()
        directory.toFile().deleteRecursively()
    }
}
