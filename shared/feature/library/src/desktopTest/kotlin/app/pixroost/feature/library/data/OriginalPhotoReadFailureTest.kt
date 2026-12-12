package app.pixroost.feature.library.data

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.encoded
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.loader
import app.pixroost.feature.library.data.OriginalPhotoTestFixtures.original
import kotlinx.coroutines.test.runTest
import java.nio.file.NoSuchFileException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

class OriginalPhotoReadFailureTest {
    @Test
    fun `missing originals during reading or EOF verification return not found and close the stream`() = runTest {
        for (missingAtEof in listOf(false, true)) {
            val source = OriginalPhotoTestSource(encoded("png", 4, 4))
            val missing = NoSuchFileException("original")
            if (missingAtEof) {
                source.endOfInput = { throw missing }
            } else {
                source.readStarted = { throw missing }
            }

            val result = assertIs<AppResult.Failure>(loader(source).load(original(source)))
            val error = assertIs<NotFoundError>(result.error)
            assertSame(missing, error.cause)
            assertEquals(listOf("validate", "open", "close"), source.events)
        }
    }
}
