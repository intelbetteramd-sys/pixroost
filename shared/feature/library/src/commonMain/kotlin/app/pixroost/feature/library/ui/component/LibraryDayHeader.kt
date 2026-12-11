package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import kotlinx.datetime.LocalDate

@Composable
internal fun LibraryDayHeader(date: LocalDate?, today: LocalDate?, modifier: Modifier = Modifier) {
    Text(
        LibraryDateText.day(date, today),
        modifier = modifier.fillMaxWidth()
            .padding(horizontal = PixroostSpacing.space8, vertical = PixroostSpacing.space8)
            .semantics { heading() },
        style = PixroostTokens.typography.bodyStrong,
        color = PixroostTokens.colors.text,
    )
}
