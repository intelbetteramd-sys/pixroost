package app.pixroost.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppSections
import app.pixroost.designsystem.theme.PixroostTokens

/** Keep text beside each icon so large labels can be reached even with very little vertical space. */
@Composable
internal fun CompactBottomBar(sections: AppSections, selected: AppDestination, onSelect: (AppDestination) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(PixroostTokens.colors.background)
            .horizontalScroll(rememberScrollState()).selectableGroup(),
    ) {
        sections.primary.forEach { PaneItem(it, selected == it, onSelect, wideRail = true) }
    }
}
