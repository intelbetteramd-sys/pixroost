package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.model.LibraryFilter
import app.pixroost.designsystem.ui.model.LibrarySourceOption

/** Stateless single-selection filters; only the place menu and scroll offset are local UI state. */
@Composable
fun LibraryFilters(
    selected: LibraryFilter,
    onSelect: (LibraryFilter) -> Unit,
    sources: List<LibrarySourceOption>,
    totalCount: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    videosEnabled: Boolean = true,
) {
    val spacing = Arrangement.spacedBy(PixroostSpacing.space8)
    if (PixroostTokens.formFactor == PixroostFormFactor.Mobile) {
        Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = spacing) {
            LibraryFilterItems(selected, onSelect, sources, totalCount, enabled, videosEnabled)
        }
    } else {
        FlowRow(modifier, horizontalArrangement = spacing, verticalArrangement = spacing) {
            LibraryFilterItems(selected, onSelect, sources, totalCount, enabled, videosEnabled)
        }
    }
}
