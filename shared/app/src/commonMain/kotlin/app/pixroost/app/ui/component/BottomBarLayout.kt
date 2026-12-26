package app.pixroost.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.NavigationTestTags
import app.pixroost.app.ui.sectionTitle
import app.pixroost.designsystem.theme.PixroostTokens

/**
 * Phone layout: main sections in a bottom bar, the settings in a top row.
 * [selected] is the main section to highlight, which differs from [current] while the settings are open.
 */
@Composable
internal fun BottomBarLayout(
    sections: AppSections,
    current: AppDestination,
    selected: AppDestination,
    onSelect: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
    appBarActions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val colors = PixroostTokens.colors
    val largeText = LocalDensity.current.fontScale >= NavigationUiConstants.LARGE_TEXT_SCALE
    BoxWithConstraints(modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
        val compact = maxHeight < NavigationUiConstants.SHORT_WINDOW_HEIGHT &&
            (largeText || maxHeight < NavigationUiConstants.MIN_PHONE_HEIGHT)
        Column(Modifier.fillMaxSize()) {
            SectionAppBar(current, sections, onSelect, compact = compact, actions = appBarActions)
            Column(Modifier.weight(1f)) { content() }
            HorizontalDivider(color = colors.line)
            if (compact) {
                CompactBottomBar(sections, selected, onSelect)
            } else {
                NavigationBar(
                    modifier = Modifier.heightIn(
                        min = if (largeText) {
                            NavigationUiConstants.LARGE_TEXT_BOTTOM_BAR_HEIGHT
                        } else {
                            NavigationUiConstants.BOTTOM_BAR_HEIGHT
                        },
                    ),
                    containerColor = colors.surface,
                ) {
                    sections.primary.forEach { destination ->
                        val active = destination == selected
                        val title = sectionTitle(destination)
                        NavigationBarItem(
                            selected = active,
                            onClick = { onSelect(destination) },
                            icon = { SectionGlyph(destination, selected = active) },
                            modifier = Modifier.testTag(NavigationTestTags.item(destination))
                                .semantics { contentDescription = title },
                            label = { NavigationLabel(destination, active) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.onTonal,
                                selectedTextColor = colors.text,
                                unselectedIconColor = colors.textSecondary,
                                unselectedTextColor = colors.textSecondary,
                                indicatorColor = colors.tonal,
                            ),
                        )
                    }
                }
            }
        }
    }
}
