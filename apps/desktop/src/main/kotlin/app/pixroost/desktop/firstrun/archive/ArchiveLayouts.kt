package app.pixroost.desktop.firstrun.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space8
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.desktop.archive.ArchiveLayout
import java.util.ResourceBundle

@Composable
internal fun ArchiveLayouts(
    draft: ArchiveDraft,
    enabled: Boolean,
    change: (ArchiveDraft) -> Unit,
    strings: ResourceBundle,
) {
    val colors = PixroostTokens.colors
    val type = PixroostTokens.typography
    Column(verticalArrangement = Arrangement.spacedBy(space16)) {
        Column(Modifier.fillMaxWidth().selectableGroup()) {
            Text(strings.getString("layout"), color = colors.text, style = type.bodyStrong)
            ArchiveLayout.Kind.entries.forEach { kind ->
                val custom = kind == ArchiveLayout.Kind.CUSTOM
                val selected = draft.kind == kind
                val example = when {
                    !custom -> ArchiveLayout.preset(kind).example()
                    selected -> draft.layout?.example()
                    else -> draft.template
                }
                ArchiveOption(
                    strings.getString("layout.$kind"),
                    selected,
                    enabled,
                    onSelect = { change(draft.copy(kind = kind)) },
                    modifier = Modifier.fillMaxWidth().testTag("setup-layout-${kind.name}"),
                    example = example,
                )
            }
        }
        if (draft.kind == ArchiveLayout.Kind.CUSTOM) {
            val label = strings.getString("template")
            val problem = if (draft.layout == null) strings.getString("invalid") else null
            Column(verticalArrangement = Arrangement.spacedBy(space8)) {
                Text(label, color = colors.text, style = type.bodyStrong)
                ArchiveInput(
                    draft.template,
                    label,
                    enabled,
                    Modifier.fillMaxWidth().testTag("setup-custom"),
                    problem,
                ) { change(draft.copy(template = it)) }
                if (problem != null) {
                    Text(
                        problem,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = colors.danger,
                        style = type.caption,
                    )
                }
                Text(strings.getString("variables"), color = colors.textSecondary, style = type.caption)
            }
        }
    }
}
