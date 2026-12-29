package app.pixroost.app.ui.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.FocusRingScrollSpec
import app.pixroost.app.ui.PaneFocus
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens

/** Computer layout: a permanent left pane with labelled sections and the settings at its end. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PaneLayout(
    sections: AppSections,
    current: AppDestination,
    onSelect: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
    paneFocus: PaneFocus? = null,
    content: @Composable () -> Unit,
) {
    val colors = PixroostTokens.colors
    Row(modifier.fillMaxSize().background(colors.background)) {
        val margin = with(LocalDensity.current) { PixroostSpacing.space4.toPx() }
        val scrollSpec = remember(margin) { FocusRingScrollSpec(margin) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides scrollSpec) {
            Column(
                Modifier.width(NavigationUiConstants.PANE_WIDTH).fillMaxHeight()
                    .verticalScroll(rememberScrollState()).selectableGroup()
                    .padding(PixroostSpacing.space4),
            ) {
                sections.primary.forEach { destination ->
                    PaneItem(destination, destination == current, onSelect, Modifier.paneItemFocus(paneFocus))
                }
                Spacer(Modifier.weight(1f))
                HorizontalDivider(Modifier.padding(horizontal = PixroostSpacing.space8), color = colors.line)
                sections.secondary.forEach { destination ->
                    PaneItem(destination, destination == current, onSelect, Modifier.paneItemFocus(paneFocus))
                }
            }
        }
        VerticalDivider(color = colors.line)
        Box(Modifier.weight(1f).fillMaxHeight()) { content() }
    }
}
