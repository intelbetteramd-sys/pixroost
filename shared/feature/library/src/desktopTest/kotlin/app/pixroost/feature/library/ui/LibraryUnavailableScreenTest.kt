package app.pixroost.feature.library.ui

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_restart_after_error
import app.pixroost.feature.library.resources.feed_retry
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class LibraryUnavailableScreenTest {
    @Test
    fun `unavailable storage explains recovery without a nonfunctional retry`() = runComposeUiTest {
        var explanation = ""
        var retry = ""
        setContent {
            val body = stringResource(Res.string.feed_restart_after_error)
            val action = stringResource(Res.string.feed_retry)
            SideEffect {
                explanation = body
                retry = action
            }
            PixroostTheme { LibraryUnavailableScreen() }
        }
        onNodeWithText(runOnIdle { explanation }).assertIsDisplayed()
        onNodeWithText(runOnIdle { retry }).assertDoesNotExist()
    }
}
