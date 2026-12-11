package app.pixroost.app.ui.component

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.ui.sectionNavigationLabel
import app.pixroost.designsystem.theme.PixroostTokens

/** Visual breaks do not alter the plain accessible section title on the parent navigation item. */
@Composable
internal fun NavigationLabel(destination: AppDestination, selected: Boolean, modifier: Modifier = Modifier) {
    val style = PixroostTokens.typography.navigationLabel.copy(
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
    )
    val marked = sectionNavigationLabel(destination)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val label = NavigationLabelLines.wrap(marked) { candidate ->
            measurer.measure(candidate, style = style, softWrap = false).size.width <= constraints.maxWidth
        }
        Text(
            label,
            modifier = Modifier.clearAndSetSemantics {},
            style = style,
            textAlign = TextAlign.Center,
            maxLines = NavigationUiConstants.NAVIGATION_LABEL_MAX_LINES,
        )
    }
}
