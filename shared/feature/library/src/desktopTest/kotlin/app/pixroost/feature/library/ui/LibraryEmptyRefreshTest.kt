package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_retry
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.sources.api.domain.model.SourceKind
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LibraryEmptyRefreshTest {
    @Test
    fun `connected empty gallery refreshes instead of connecting again`() = runComposeUiTest {
        var refreshes = 0
        var connections = 0
        var action = ""
        setContent {
            val label = stringResource(Res.string.feed_retry)
            SideEffect { action = label }
            PixroostTheme {
                LibraryScreen(
                    state = LibraryFeedState(
                        loading = false,
                        sources = listOf(LibrarySourceSummary(1, SourceKind.DEVICE_GALLERY, "Phone", 0)),
                    ),
                    onFilter = {},
                    onLoadMore = {},
                    onJumpMonth = {},
                    onRetry = {},
                    thumbnail = { _, modifier -> Spacer(modifier) },
                    connectAction = LibraryConnectAction.Gallery,
                    onConnect = { connections++ },
                    onRefresh = { refreshes++ },
                )
            }
        }
        onNodeWithText(runOnIdle { action }).performClick()
        runOnIdle {
            assertEquals(1, refreshes)
            assertEquals(0, connections)
        }
    }
}
