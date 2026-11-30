package app.pixroost.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.LampMark
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.StatusBadge
import app.pixroost.designsystem.ui.model.StatusBadgeTone

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MarksCatalogBadges() {
    val lampOutline = PixroostTokens.colors.onLamp
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
    ) {
        StatusBadge(MarksCatalogConstants.VERIFIED, StatusBadgeTone.Lamp) {
            LampMark(outline = lampOutline, modifier = Modifier.fillMaxSize())
        }
        StatusBadge(MarksCatalogConstants.SAVED_AT_HOME, StatusBadgeTone.Lamp) {
            LampMark(outline = lampOutline, modifier = Modifier.fillMaxSize())
        }
        StatusBadge(MarksCatalogConstants.AUTO_ARCHIVE, StatusBadgeTone.Tonal) {
            MarksCatalogBadgeIcon(MarksCatalogConstants.SEND_PATH)
        }
        StatusBadge(MarksCatalogConstants.MARKED, StatusBadgeTone.Marked) {
            MarksCatalogBadgeIcon(MarksCatalogConstants.CHECK_PATH)
        }
        StatusBadge(MarksCatalogConstants.COPY, StatusBadgeTone.Neutral)
        StatusBadge(MarksCatalogConstants.BETTER_QUALITY, StatusBadgeTone.Better)
        StatusBadge(MarksCatalogConstants.NEARLY_FULL, StatusBadgeTone.Danger)
        StatusBadge(MarksCatalogConstants.VERIFIED_EN, StatusBadgeTone.Lamp) {
            LampMark(outline = lampOutline, modifier = Modifier.fillMaxSize())
        }
        StatusBadge(MarksCatalogConstants.SAVED_AT_HOME_EN, StatusBadgeTone.Lamp) {
            LampMark(outline = lampOutline, modifier = Modifier.fillMaxSize())
        }
        StatusBadge(MarksCatalogConstants.COPY_EN, StatusBadgeTone.Neutral)
    }
}
