package app.pixroost.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.ui.component.NavigationUiConstants
import app.pixroost.designsystem.theme.PixroostTokens

/** Stand-in for a section until its feature is built. */
@Composable
internal fun PlaceholderScreen(destination: AppDestination, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier.fillMaxSize().testTag(NavigationTestTags.content(destination)),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxHeight < NavigationUiConstants.SHORT_WINDOW_HEIGHT
        Text(
            sectionTitle(destination),
            style = if (compact) PixroostTokens.typography.heading else MaterialTheme.typography.headlineMedium,
            color = PixroostTokens.colors.text,
            textAlign = TextAlign.Center,
        )
    }
}
