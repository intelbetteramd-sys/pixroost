package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.core.result.StorageError
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.data.LibraryFeedDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class LibraryRecoveryTest {
    @Test
    fun `read and source failures have independent retries`() = verifyRecovery(brokenObserver = false)

    @Test
    fun `a failed subscription restarts once while the source stays unavailable`() =
        verifyRecovery(brokenObserver = true)

    private fun verifyRecovery(brokenObserver: Boolean) = runDesktopComposeUiTest(width = 412, height = 850) {
        val fake = FakeLibraryFeedDataSource()
        var unavailable = true
        var subscriptions = 0
        var refreshes = 0
        val data = object : LibraryFeedDataSource by fake {
            override fun observeInvalidation(): Flow<Unit> = flow {
                subscriptions++
                check(!brokenObserver || !unavailable)
                emitAll(fake.invalidations)
            }
        }
        fake.readPage = { _, _ ->
            check(!unavailable)
            FeedTestData.page(null, 42)
        }
        lateinit var feed: LibraryFeedController
        setContent {
            val scope = rememberCoroutineScope()
            feed = remember { LibraryFeedController(data, scope, TimeZone.UTC) }
            PixroostTheme {
                LibraryFeedRoute(
                    feed,
                    thumbnail = { _, modifier -> Spacer(modifier.testTag("recovered")) },
                    connectionError = StorageError(),
                    onRefresh = { refreshes++ },
                )
            }
        }
        waitForIdle()
        assertNotNull(feed.state.value.error)
        onNodeWithTag("library-retry-source").assertIsDisplayed().performClick()
        runOnIdle {
            assertEquals(1, refreshes)
            assertEquals(1, subscriptions)
            unavailable = false
        }
        onNodeWithTag("library-retry-read").assertIsDisplayed().performClick()
        onNodeWithTag("recovered", useUnmergedTree = true).assertIsDisplayed()
        runOnIdle {
            assertEquals(1, refreshes)
            assertEquals(if (brokenObserver) 2 else 1, subscriptions)
            assertEquals(if (brokenObserver) 1 else 2, fake.pageCalls.size)
            assertNull(feed.state.value.error)
        }
        onNodeWithTag("library-retry-read").assertDoesNotExist()
    }

    @Test
    fun `a read failure is actionable without leaving the middle of the feed`() =
        runDesktopComposeUiTest(width = 412, height = 650) {
            var unavailable = false
            val data = FakeLibraryFeedDataSource().apply {
                readPage = { _, _ ->
                    check(!unavailable)
                    FeedTestData.page(null, *LongArray(100) { 100L - it })
                }
            }
            lateinit var feed: LibraryFeedController
            setContent {
                val scope = rememberCoroutineScope()
                feed = remember { LibraryFeedController(data, scope, TimeZone.UTC) }
                PixroostTheme {
                    LibraryFeedRoute(
                        feed,
                        thumbnail = { _, modifier -> Spacer(modifier) },
                        connectionError = StorageError(),
                        onRefresh = { error("Reading the index must not scan sources") },
                    )
                }
            }
            onNodeWithTag("library-grid").performScrollToIndex(50)
            val anchor = runOnIdle { assertNotNull(feed.state.value.anchor) }
            runOnIdle {
                unavailable = true
                check(data.invalidations.tryEmit(Unit))
            }
            onNodeWithTag("library-retry-read").assertIsDisplayed()
            runOnIdle {
                check(data.invalidations.tryEmit(Unit))
                unavailable = false
            }
            onNodeWithTag("library-retry-read").performClick()
            onNodeWithTag("library-retry-read").assertDoesNotExist()
            runOnIdle {
                assertEquals(3, data.pageCalls.size)
                assertEquals(anchor, feed.state.value.anchor)
                assertNull(feed.state.value.error)
            }
        }
}
