package app.pixroost.desktop.firstrun.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.desktop.firstrun.ui.model.SetupState
import java.util.ResourceBundle

@Composable
internal fun SetupSummary(state: SetupState, strings: ResourceBundle, tray: Boolean, toggle: () -> Unit) {
    val colors = PixroostTokens.colors
    val type = PixroostTokens.typography
    val rules = ResourceBundle.getBundle("setup_archive")
    val connected = state.folders.filter { it.connected }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(space16)) {
        Column(
            Modifier.fillMaxWidth().background(colors.background, PixroostTokens.shapes.card).padding(space16),
            verticalArrangement = Arrangement.spacedBy(space8),
        ) {
            Text(strings.getString("step.Archive"), color = colors.text, style = type.bodyStrong)
            val layout = rules.getString("layout." + state.archive.kind.name)
            Text(
                listOfNotNull(state.archive.path, layout).joinToString(" · "),
                color = colors.textSecondary,
                style = type.body,
            )
            Text(strings.getString("step.Folders"), color = colors.text, style = type.bodyStrong)
            if (connected.isEmpty()) {
                Text(strings.getString("empty"), color = colors.textSecondary, style = type.body)
            }
            connected.forEach {
                Text(it.path.toString(), color = colors.textSecondary, style = type.body)
            }
        }
        if (state.startupAvailable) {
            SetupCheck(
                strings.getString("startup"),
                state.autoStart,
                toggle,
                Modifier.testTag("setup-startup"),
                enabled = state.editable,
            )
        }
        Text(strings.getString(if (tray) "tray" else "noTray"), color = colors.textSecondary, style = type.body)
        if (connected.isEmpty()) {
            Text(
                strings.getString("laterFolders"),
                color = colors.textSecondary,
                style = type.caption,
            )
        }
    }
}
