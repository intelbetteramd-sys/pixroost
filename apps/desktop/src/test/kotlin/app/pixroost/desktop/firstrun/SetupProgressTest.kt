package app.pixroost.desktop.firstrun

import app.pixroost.database.DatabaseConstants
import app.pixroost.desktop.firstrun.data.SetupProgress
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SetupProgressTest {
    private val fixture = DesktopLibrarySourcesFixture()
    private val folder = fixture.privateDirectory

    @AfterTest
    fun close() = fixture.close()

    @Test
    fun `an existing library without a setup marker goes straight to the feed`() {
        Files.createFile(folder.resolve(DatabaseConstants.FILE_NAME))
        assertEquals(SetupStep.Feed, SetupProgress(folder).open())
    }

    @Test
    fun `after the database is created each confirmed step survives restart`() {
        assertEquals(SetupStep.Welcome, SetupProgress(folder).open())
        Files.createFile(folder.resolve(DatabaseConstants.FILE_NAME))
        assertEquals(SetupStep.Welcome, SetupProgress(folder).open())
        for (next in listOf(SetupStep.Archive, SetupStep.Folders, SetupStep.Archive, SetupStep.Done, SetupStep.Feed)) {
            SetupProgress(folder).save(next)
            assertEquals(next, SetupProgress(folder).open())
        }
    }
}
