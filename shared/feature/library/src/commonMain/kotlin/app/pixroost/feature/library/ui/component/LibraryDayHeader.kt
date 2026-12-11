package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import kotlinx.datetime.LocalDate

@Composable
internal fun LibraryDayHeader(
    date: LocalDate?,
    today: LocalDate?,
    modifier: Modifier = Modifier,
    totalCount: Long? = null,
    videoCount: Long? = null,
    horizontalInset: Dp = PixroostSpacing.space16,
) {
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val padding = if (desktop) PixroostSpacing.space8 else PixroostSpacing.space16
    FlowRow(
        modifier = modifier.fillMaxWidth()
            .padding(
                start = if (desktop) 0.dp else horizontalInset,
                end = if (desktop) 0.dp else horizontalInset,
                top = padding,
                bottom = PixroostSpacing.space8,
            )
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = if (desktop) Arrangement.spacedBy(PixroostSpacing.space8) else Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space4),
    ) {
        Text(
            LibraryDateText.day(date, today),
            style = PixroostTokens.typography.bodyStrong,
            color = PixroostTokens.colors.text,
        )
        if (totalCount != null) {
            Text(
                LibraryCountText.media(totalCount, videoCount),
                style = PixroostTokens.typography.caption,
                color = PixroostTokens.colors.textSecondary,
            )
        }
    }
}
