package app.pixroost.feature.library.ui.component

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.library.domain.model.LibraryTimelineEntry
import kotlinx.datetime.LocalDate

@Composable
internal fun LibraryMonthMenu(
    timeline: List<LibraryTimelineEntry>,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onSelect: (LocalDate?) -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = PixroostTokens.colors.surface,
    ) {
        timeline.forEach { entry ->
            DropdownMenuItem(
                text = { Text(LibraryDateText.month(entry.monthStart), style = PixroostTokens.typography.body) },
                trailingIcon = { Text(entry.count.toString(), style = PixroostTokens.typography.caption) },
                onClick = {
                    onDismiss()
                    onSelect(entry.monthStart)
                },
            )
        }
    }
}
