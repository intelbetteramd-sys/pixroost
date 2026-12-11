package app.pixroost.app.ui.component

import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.ui.NavigationTestTags
import app.pixroost.app.ui.sectionNavigationLabel
import app.pixroost.app.ui.sectionTitle
import app.pixroost.designsystem.theme.PixroostTokens

/** One section in the tablet rail. */
@Composable
internal fun RailItem(
    destination: AppDestination,
    selected: Boolean,
    onSelect: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = sectionTitle(destination)
    NavigationRailItem(
        selected = selected,
        onClick = { onSelect(destination) },
        icon = { SectionGlyph(destination, selected = selected) },
        modifier = modifier.testTag(NavigationTestTags.item(destination)).semantics { contentDescription = title },
        label = {
            Text(
                sectionNavigationLabel(destination),
                modifier = Modifier.clearAndSetSemantics {},
                style = PixroostTokens.typography.caption.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                maxLines = 3,
            )
        },
        colors = NavigationRailItemDefaults.colors(
            selectedIconColor = PixroostTokens.colors.onTonal,
            selectedTextColor = PixroostTokens.colors.text,
            unselectedIconColor = PixroostTokens.colors.textSecondary,
            unselectedTextColor = PixroostTokens.colors.textSecondary,
            indicatorColor = PixroostTokens.colors.tonal,
        ),
    )
}
