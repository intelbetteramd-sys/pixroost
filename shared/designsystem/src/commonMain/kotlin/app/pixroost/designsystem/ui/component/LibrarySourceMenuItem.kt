package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun LibrarySourceMenuItem(name: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(name, style = PixroostTokens.typography.body) },
        onClick = onClick,
        modifier = Modifier
            .background(if (selected) PixroostTokens.colors.tonal else Color.Transparent)
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            },
        leadingIcon = {
            if (selected) {
                SourceMarkIcon(LibraryFilterConstants.CHECK_PATH, PixroostTokens.colors.primary, false)
            } else {
                Spacer(Modifier.size(LibraryFilterConstants.ICON_SIZE))
            }
        },
        trailingIcon = { Text(count.toString(), style = PixroostTokens.typography.caption) },
    )
}
