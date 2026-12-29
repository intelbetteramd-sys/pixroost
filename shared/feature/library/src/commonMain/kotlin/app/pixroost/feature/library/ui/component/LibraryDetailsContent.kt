package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_retry
import app.pixroost.feature.library.resources.video_unavailable_desktop
import app.pixroost.feature.library.resources.where_last_updated
import app.pixroost.feature.library.resources.where_no_copies
import app.pixroost.feature.library.resources.where_preview
import app.pixroost.feature.library.resources.where_preview_unavailable
import app.pixroost.feature.library.resources.where_read_error
import app.pixroost.feature.library.ui.model.LibraryDetailsState
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.sources.api.domain.model.MediaType
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryDetailsContent(
    state: LibraryDetailsState,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    preview: @Composable (LibraryItem, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    accessError: AppError? = null,
    videoPlaybackUnavailable: Boolean = false,
) {
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(
            start = PixroostSpacing.space16,
            top = if (desktop) PixroostSpacing.space12 else PixroostSpacing.space8,
            end = PixroostSpacing.space16,
            bottom = PixroostSpacing.space24,
        ),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
    ) {
        LibraryDetailsHeader(onClose)
        if (videoPlaybackUnavailable && state.selectedItem?.type == MediaType.VIDEO) VideoUnavailable()
        Text(stringResource(Res.string.where_last_updated), style = typography.caption, color = colors.textSecondary)
        if (state.loading) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth(),
                color = colors.primary,
                trackColor = colors.line,
            )
        }
        if (accessError != null) LibraryConnectionError(accessError)
        if (state.error != null) {
            Text(stringResource(Res.string.where_read_error), style = typography.body, color = colors.text)
            TonalButton(stringResource(Res.string.feed_retry), onRetry)
        }
        state.details?.let { details ->
            // The desktop image loader cannot decode videos. Never offer an ineffective preview retry.
            if (!desktop || state.selectedItem?.type != MediaType.VIDEO) {
                DetailsPreview(details.previewItem, accessError, preview)
            }
            LibraryDetailsMetadata(details)
            if (details.copies.isEmpty()) {
                Text(stringResource(Res.string.where_no_copies), style = typography.body, color = colors.text)
            }
            LibraryCopyOrder.sorted(details.copies).forEach { copy ->
                HorizontalDivider(color = colors.line)
                LibraryCopyRow(copy)
            }
        }
    }
}

@Composable
private fun VideoUnavailable() {
    Text(
        stringResource(Res.string.video_unavailable_desktop),
        modifier = Modifier.testTag("library-video-unavailable"),
        style = PixroostTokens.typography.body,
        color = PixroostTokens.colors.text,
    )
}

@Composable
private fun DetailsPreview(
    item: LibraryItem?,
    accessError: AppError?,
    preview: @Composable (LibraryItem, Modifier) -> Unit,
) {
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    Column(verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space12)) {
        if (item != null && accessError == null) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(
                    LibraryDetailsConstants.PREVIEW_RATIO,
                ).clip(PixroostTokens.shapes.small),
            ) {
                preview(item, Modifier.matchParentSize())
            }
            Text(stringResource(Res.string.where_preview), style = typography.caption, color = colors.textSecondary)
        } else {
            Text(
                stringResource(Res.string.where_preview_unavailable),
                style = typography.body,
                color = colors.textSecondary,
            )
        }
    }
}
