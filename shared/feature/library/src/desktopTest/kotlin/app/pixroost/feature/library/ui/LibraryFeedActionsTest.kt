package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_actions
import app.pixroost.feature.library.resources.feed_density_columns
import app.pixroost.feature.library.resources.feed_open_settings
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryFeedState
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LibraryFeedActionsTest {
    @Test
    fun `app bar menu exposes settings and density as working commands`() =
        runDesktopComposeUiTest(width = 360, height = 640) {
            var settings = 0
            var columns: Int? = null
            var actionLabel = ""
            var settingsLabel = ""
            var denseLabel = ""
            setContent {
                val actions = stringResource(Res.string.feed_actions)
                val open = stringResource(Res.string.feed_open_settings)
                val dense = stringResource(Res.string.feed_density_columns, 6)
                SideEffect {
                    actionLabel = actions
                    settingsLabel = open
                    denseLabel = dense
                }
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    LibraryFeedActions(
                        false,
                        LibraryConnectAction.Settings,
                        { settings++ },
                        null,
                        onSelectDensity = { columns = it },
                    )
                }
            }
            onNodeWithContentDescription(runOnIdle { actionLabel }).performClick()
            onNodeWithText(runOnIdle { settingsLabel }).performClick()
            assertEquals(1, settings)
            onNodeWithContentDescription(runOnIdle { actionLabel }).performClick()
            onNodeWithText(runOnIdle { denseLabel }).performClick()
            assertEquals(6, columns)
        }

    @Test
    fun `empty denied library keeps a working open settings action`() = runComposeUiTest {
        var settings = 0
        var label = ""
        setContent {
            val open = stringResource(Res.string.feed_open_settings)
            SideEffect { label = open }
            PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                LibraryScreen(
                    LibraryFeedState(loading = false), {}, {}, {}, {},
                    thumbnail = { _, modifier -> Spacer(modifier) },
                    connectAction = LibraryConnectAction.Settings,
                    onConnect = { settings++ },
                    connectionError = PermissionDeniedError(),
                    windowWidthDp = 360.dp,
                )
            }
        }
        onNodeWithText(runOnIdle { label }).performClick()
        assertEquals(1, settings)
    }
}
