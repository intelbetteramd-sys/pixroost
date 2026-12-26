package app.pixroost.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.NavigationRail
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppSections
import app.pixroost.designsystem.theme.PixroostTokens

/** Tablet layout: main sections in a rail on the side, the settings at the rail's end. */
@Composable
internal fun RailLayout(
    sections: AppSections,
    current: AppDestination,
    onSelect: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
    appBarActions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Row(modifier.fillMaxSize().background(PixroostTokens.colors.background).safeDrawingPadding()) {
        if (LocalDensity.current.fontScale >= NavigationUiConstants.LARGE_TEXT_SCALE) {
            WideRail(sections, current, onSelect)
        } else {
            NavigationRail(
                modifier = Modifier.width(NavigationUiConstants.RAIL_WIDTH).fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                containerColor = PixroostTokens.colors.background,
            ) {
                sections.primary.forEach { destination ->
                    RailItem(destination, destination == current, onSelect)
                }
                Spacer(Modifier.weight(1f))
                sections.secondary.forEach { destination ->
                    RailItem(destination, destination == current, onSelect)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            SectionAppBar(current, sections, onSelect, showSettings = false, actions = appBarActions)
            Box(Modifier.weight(1f)) { content() }
        }
    }
}
