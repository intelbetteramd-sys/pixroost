package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.LabeledIconButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_actions
import app.pixroost.feature.library.resources.feed_density
import app.pixroost.feature.library.resources.feed_refresh
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import app.pixroost.feature.library.ui.model.LibraryGridDensity
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryActionsMenu(
    selectedDensity: LibraryGridDensity,
    onSelectDensity: ((Int) -> Unit)?,
    isSynchronizing: Boolean,
    connectAction: LibraryConnectAction?,
    onConnect: (() -> Unit)?,
    onRefresh: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    val canConnect = connectAction != null && onConnect != null
    if (onSelectDensity != null || onRefresh != null || canConnect) {
        Box(modifier) {
            LabeledIconButton(stringResource(Res.string.feed_actions), { expanded = true }) {
                LibraryMenuIcon()
            }
            DropdownMenu(expanded, { expanded = false }, containerColor = colors.surface) {
                if (connectAction != null && onConnect != null) {
                    DropdownMenuItem(
                        text = { Text(LibraryConnectLabel.text(connectAction), style = typography.body) },
                        onClick = {
                            expanded = false
                            onConnect()
                        },
                        enabled = !isSynchronizing,
                    )
                }
                if (onRefresh != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.feed_refresh), style = typography.body) },
                        onClick = {
                            expanded = false
                            onRefresh()
                        },
                        enabled = !isSynchronizing,
                    )
                }
                if (onSelectDensity != null) {
                    Text(
                        stringResource(Res.string.feed_density),
                        Modifier.padding(PixroostSpacing.space16),
                        style = typography.caption,
                        color = colors.textSecondary,
                    )
                    LibraryGridDensity.entries.forEach { density ->
                        LibraryDensityChoice(density, density == selectedDensity) {
                            expanded = false
                            onSelectDensity(density.columns)
                        }
                    }
                }
            }
        }
    }
}
