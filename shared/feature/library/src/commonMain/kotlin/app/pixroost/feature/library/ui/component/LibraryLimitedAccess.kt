package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_limited_access
import app.pixroost.feature.library.resources.feed_select_more
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryLimitedAccess(onConnect: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().background(PixroostTokens.colors.surface, PixroostTokens.shapes.card)
            .padding(PixroostSpacing.space16),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
    ) {
        Text(
            stringResource(Res.string.feed_limited_access),
            style = PixroostTokens.typography.body,
            color = PixroostTokens.colors.text,
        )
        if (onConnect != null) TonalButton(stringResource(Res.string.feed_select_more), onConnect)
    }
}
