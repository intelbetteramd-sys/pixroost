package app.pixroost.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.ui.NavigationTestTags
import app.pixroost.app.ui.sectionTitle
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens

/** One section in the computer's left pane. */
@Composable
internal fun PaneItem(
    destination: AppDestination,
    selected: Boolean,
    onSelect: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
    wideRail: Boolean = false,
) {
    val colors = PixroostTokens.colors
    val foreground = when {
        selected && wideRail -> colors.onTonal
        selected -> colors.text
        else -> colors.textSecondary
    }
    val contentSpacing = if (wideRail) PixroostSpacing.space4 else PixroostSpacing.space12
    Box(
        modifier.fillMaxWidth().clip(PixroostTokens.shapes.button)
            .background(if (selected) colors.tonal else colors.background)
            .selectable(selected, role = Role.Tab, onClick = { onSelect(destination) })
            .testTag(NavigationTestTags.item(destination)),
    ) {
        if (selected && !wideRail) {
            Box(
                Modifier.align(Alignment.CenterStart).width(NavigationUiConstants.PANE_MARK_WIDTH)
                    .height(NavigationUiConstants.PANE_MARK_HEIGHT).background(colors.primary),
            )
        }
        CompositionLocalProvider(LocalContentColor provides foreground) {
            Row(
                Modifier.fillMaxWidth().heightIn(
                    min = if (wideRail) {
                        NavigationUiConstants.WIDE_RAIL_ITEM_HEIGHT
                    } else {
                        NavigationUiConstants.PANE_ITEM_HEIGHT
                    },
                ).padding(
                    start = contentSpacing,
                    end = if (wideRail) NavigationUiConstants.WIDE_RAIL_ITEM_END else PixroostSpacing.space12,
                    top = PixroostSpacing.space4,
                    bottom = PixroostSpacing.space4,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (wideRail) {
                    Box(
                        Modifier.width(NavigationUiConstants.WIDE_RAIL_ICON_WIDTH)
                            .height(NavigationUiConstants.WIDE_RAIL_ICON_HEIGHT),
                        contentAlignment = Alignment.Center,
                    ) { SectionGlyph(destination, selected = selected) }
                } else {
                    SectionGlyph(destination, Modifier.size(NavigationUiConstants.PANE_ICON_SIZE), selected)
                }
                Spacer(Modifier.width(contentSpacing))
                Text(
                    sectionTitle(destination),
                    style = (if (wideRail) PixroostTokens.typography.caption else PixroostTokens.typography.body).copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = foreground,
                )
            }
        }
    }
}
