package app.pixroost.sources.folder.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FolderAvailabilityTest {
    @Test
    fun `availability verifies the root without scanning or hashing originals`() = runTest {
        val files = FolderSourceFake()
        files.beforeScan = { error("Availability must never scan original files") }
        val source = files.source(testScheduler, expectedRoot = "root-1")

        repeat(3) { assertEquals(AppResult.Success(Unit), source.checkAvailability()) }

        files.snapshot = FolderSnapshot("replacement-root", emptyList())
        assertEquals(AppResult.Failure(StorageError()), source.checkAvailability())
        assertEquals("root-1", source.attachedRootIdentity)
    }
}
