package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.pixroost.designsystem.resources.Res
import app.pixroost.designsystem.resources.library_filter_all_places
import app.pixroost.designsystem.resources.library_filter_menu_collapsed
import app.pixroost.designsystem.resources.library_filter_menu_expanded
import app.pixroost.designsystem.resources.library_filter_place
import app.pixroost.designsystem.resources.library_filter_place_selected
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.model.LibraryFilter
import app.pixroost.designsystem.ui.model.LibrarySourceOption
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibrarySourceMenu(
    selected: LibraryFilter,
    onSelect: (LibraryFilter) -> Unit,
    sources: List<LibrarySourceOption>,
    totalCount: Int,
    enabled: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    val available = enabled && sources.isNotEmpty()
    LaunchedEffect(available) { if (!available) expanded = false }
    val activeSource = sources.firstOrNull { it.id == (selected as? LibraryFilter.AtSource)?.sourceId }
    val label = activeSource?.name ?: stringResource(Res.string.library_filter_place)
    val arrowColor = librarySourceArrowColor(activeSource != null)
    val description = if (activeSource == null) {
        label
    } else {
        stringResource(Res.string.library_filter_place_selected, activeSource.name)
    }
    val menuState = stringResource(
        if (expanded) Res.string.library_filter_menu_expanded else Res.string.library_filter_menu_collapsed,
    )
    Box {
        LibraryFilterChip(
            label,
            activeSource != null,
            { expanded = true },
            available,
            modifier = Modifier.semantics {
                contentDescription = description
                stateDescription = menuState
            },
            trailingIcon = {
                SourceMarkIcon(LibraryFilterConstants.DOWN_PATH, arrowColor, false)
            },
        )
        DropdownMenu(
            expanded = expanded && available,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = LibraryFilterConstants.MENU_WIDTH),
            containerColor = PixroostTokens.colors.surface,
        ) {
            LibrarySourceMenuItem(
                name = stringResource(Res.string.library_filter_all_places),
                count = totalCount,
                selected = selected == LibraryFilter.All,
                onClick = {
                    expanded = false
                    onSelect(LibraryFilter.All)
                },
            )
            sources.forEach { source ->
                LibrarySourceMenuItem(
                    name = source.name,
                    count = source.count,
                    selected = activeSource?.id == source.id,
                    onClick = {
                        expanded = false
                        onSelect(LibraryFilter.AtSource(source.id))
                    },
                )
            }
        }
    }
}
