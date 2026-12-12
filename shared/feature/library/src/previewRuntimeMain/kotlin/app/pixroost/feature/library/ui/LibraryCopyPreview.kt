package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_retry
import app.pixroost.feature.library.resources.where_preview_error
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.sources.previews.domain.PreviewConstants
import app.pixroost.sources.previews.domain.PreviewRequest
import coil3.ImageLoader
import coil3.compose.AsyncImage
import org.jetbrains.compose.resources.stringResource

/** An explicitly labelled, bounded preview; this never opens the original. */
@Composable
fun LibraryCopyPreview(item: LibraryItem, imageLoader: ImageLoader, modifier: Modifier = Modifier) {
    var failed by remember(item.bestCopy) { mutableStateOf(false) }
    var loaded by remember(item.bestCopy) { mutableStateOf(false) }
    var attempt by remember(item.bestCopy) { mutableIntStateOf(0) }
    BoxWithConstraints(
        modifier.testTag(
            if (loaded &&
                !failed
            ) {
                "where-preview-ready"
            } else {
                "where-preview-pending"
            },
        ),
        contentAlignment = Alignment.Center,
    ) {
        val size = constraints.maxWidth.coerceIn(1, PreviewConstants.MAX_SIDE_PX)
        if (failed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
            ) {
                Text(
                    stringResource(Res.string.where_preview_error),
                    style = PixroostTokens.typography.body,
                    color = PixroostTokens.colors.text,
                )
                TonalButton(stringResource(Res.string.feed_retry), {
                    failed = false
                    loaded = false
                    attempt++
                })
            }
        } else {
            key(item.bestCopy, attempt) {
                AsyncImage(
                    model = PreviewRequest(item.bestCopy, size),
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onError = { failed = true },
                    onSuccess = { loaded = true },
                )
            }
            if (!loaded) CircularProgressIndicator(color = PixroostTokens.colors.primary)
        }
    }
}
