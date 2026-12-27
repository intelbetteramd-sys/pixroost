package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.ui.model.LibraryVideoState

@Composable
internal fun LibraryVideoContent(
    state: LibraryVideoState,
    onClose: () -> Unit,
    onWhere: () -> Unit,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    video: @Composable (Modifier) -> Unit,
    detailsOpen: Boolean,
) {
    val focus = remember { LibraryVideoFocus() }
    BoxWithConstraints(
        Modifier.fillMaxSize().padding(horizontal = PixroostSpacing.space16).then(focus.group(detailsOpen)),
    ) {
        val padding = PixroostSpacing.space16
        val viewport = (
            constraints.maxHeight - with(LocalDensity.current) {
                padding.roundToPx() * 2
            }
            ).coerceAtLeast(0)
        Layout(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = padding),
            content = {
                LibraryVideoHeader(state, onClose, onWhere, focus.close, focus.where)
                Box(contentAlignment = Alignment.Center) {
                    if (state.failure != null) {
                        LibraryVideoError(state.failure, onRetry)
                    } else {
                        val ratio = state.aspectRatio?.takeIf { it.isFinite() && it > 0f }
                        video(if (ratio == null) Modifier.fillMaxSize().alpha(0f) else Modifier.aspectRatio(ratio))
                        if (state.loading) CircularProgressIndicator(color = PixroostTokens.colors.primary)
                    }
                }
                Box {
                    if (state.failure == null) LibraryVideoControls(state, onToggle, onSeek)
                }
            },
        ) { (header, frame, controls), bounds ->
            // Reserve the actual text and button heights before fitting the video. Scroll only the overflow.
            val top = header.measure(bounds)
            val bottom = controls.measure(bounds)
            val gap = PixroostSpacing.space12.roundToPx()
            val footer = if (bottom.height == 0) 0 else bottom.height + gap
            val remaining = viewport - top.height - gap - footer
            val width = bounds.maxWidth
            val middle = if (state.failure == null) {
                val minimum = LibraryVideoConstants.MIN_FRAME_HEIGHT.roundToPx()
                frame.measure(Constraints.fixed(width, maxOf(remaining, minimum)))
            } else {
                frame.measure(Constraints(minWidth = width, maxWidth = width, minHeight = remaining.coerceAtLeast(0)))
            }
            val frameY = top.height + gap
            val height = frameY + middle.height + footer
            layout(width, height) {
                top.placeRelative(0, 0)
                middle.placeRelative(0, frameY)
                bottom.placeRelative((width - bottom.width) / 2, height - bottom.height)
            }
        }
    }
}
