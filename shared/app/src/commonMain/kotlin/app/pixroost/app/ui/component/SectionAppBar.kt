package app.pixroost.app.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.NavigationTestTags
import app.pixroost.app.ui.sectionTitle
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens

/** Fixed mobile/tablet heading. Feed commands are supplied by the actual platform owner. */
@Composable
internal fun SectionAppBar(
    current: AppDestination,
    sections: AppSections,
    onSelect: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
    showSettings: Boolean = true,
    compact: Boolean = false,
    actions: @Composable () -> Unit = {},
) {
    val height = if (compact) PixroostSpacing.space48 else NavigationUiConstants.APP_BAR_HEIGHT
    Row(
        modifier.fillMaxWidth().heightIn(min = height)
            .padding(horizontal = PixroostSpacing.space16, vertical = if (compact) 0.dp else PixroostSpacing.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            sectionTitle(current),
            Modifier.weight(1f),
            style = if (compact) PixroostTokens.typography.heading else PixroostTokens.typography.title,
            maxLines = if (compact) 1 else Int.MAX_VALUE,
            overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip,
            color = PixroostTokens.colors.text,
        )
        actions()
        if (showSettings) {
            sections.secondary.forEach { destination ->
                val label = sectionTitle(destination)
                IconButton(
                    onClick = { onSelect(destination) },
                    modifier = Modifier.testTag(NavigationTestTags.item(destination))
                        .semantics { contentDescription = label },
                ) {
                    CompositionLocalProvider(LocalContentColor provides PixroostTokens.colors.text) {
                        SectionGlyph(destination)
                    }
                }
            }
        }
    }
}
