package app.pixroost.feature.library.ui.component

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_density_columns
import app.pixroost.feature.library.ui.model.LibraryGridDensity
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryDensityChoice(density: LibraryGridDensity, isSelected: Boolean, onSelect: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                stringResource(Res.string.feed_density_columns, density.columns),
                style = PixroostTokens.typography.body,
            )
        },
        modifier = Modifier.semantics {
            selected = isSelected
            role = Role.RadioButton
        },
        onClick = onSelect,
    )
}
