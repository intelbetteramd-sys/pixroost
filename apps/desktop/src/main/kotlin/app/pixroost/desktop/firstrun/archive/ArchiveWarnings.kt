package app.pixroost.desktop.firstrun.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing.space12
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.desktop.archive.ArchiveCheck
import app.pixroost.desktop.archive.ArchiveCloud
import java.util.ResourceBundle

@Composable
internal fun ArchiveWarnings(
    ready: ArchiveCheck.Ready,
    cloud: ArchiveCloud?,
    enabled: Boolean,
    choose: () -> Unit,
    strings: ResourceBundle,
) {
    val messages = buildList {
        if (cloud != null) add(strings.getString("synced").format(strings.getString("cloud.$cloud")))
        if (ready.lowSpace) add(strings.getString("low"))
        if (ready.overlapsSource) add(strings.getString("overlap"))
        if (ready.nonEmpty) add(strings.getString("nonEmpty"))
        if (ready.needsCreation) add(strings.getString("create"))
    }
    if (messages.isNotEmpty()) {
        val colors = PixroostTokens.colors
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.tonal, PixroostTokens.shapes.plate)
                .padding(horizontal = space16, vertical = space12)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(space8),
        ) {
            messages.forEach { message ->
                Text(message, color = colors.onTonal, style = PixroostTokens.typography.body)
            }
            if (cloud != null || ready.lowSpace || ready.overlapsSource) {
                SecondaryButton(strings.getString("another"), choose, enabled = enabled)
            }
        }
    }
}
