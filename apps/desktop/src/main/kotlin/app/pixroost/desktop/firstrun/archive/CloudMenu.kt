package app.pixroost.desktop.firstrun.archive

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.desktop.archive.ArchiveCloud
import java.util.ResourceBundle

@Composable
internal fun CloudMenu(
    provider: ArchiveCloud,
    enabled: Boolean,
    strings: ResourceBundle,
    onSelect: (ArchiveCloud) -> Unit,
) {
    var expanded by remember(enabled) { mutableStateOf(false) }
    val name = strings.getString("cloud.$provider")
    Box {
        SecondaryButton(
            text = "$name ▾",
            onClick = { expanded = true },
            modifier = Modifier.semantics {
                contentDescription = strings.getString("provider").format(name)
                stateDescription = strings.getString(if (expanded) "expanded" else "collapsed")
            },
            enabled = enabled,
        )
        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
            containerColor = PixroostTokens.colors.surface,
        ) {
            ArchiveCloud.entries.forEach { cloud ->
                DropdownMenuItem(
                    text = { Text(strings.getString("cloud.$cloud"), style = PixroostTokens.typography.body) },
                    onClick = {
                        expanded = false
                        onSelect(cloud)
                    },
                )
            }
        }
    }
}
