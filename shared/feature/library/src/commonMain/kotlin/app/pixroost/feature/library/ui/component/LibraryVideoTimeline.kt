package app.pixroost.feature.library.ui.component

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun LibraryVideoTimeline(current: String, total: String, slider: @Composable () -> Unit) {
    Layout(
        content = {
            Text(current, style = PixroostTokens.typography.caption, color = PixroostTokens.colors.text)
            slider()
            Text(total, style = PixroostTokens.typography.caption, color = PixroostTokens.colors.text)
        },
    ) { (start, track, end), bounds ->
        val width = bounds.maxWidth
        val gap = PixroostSpacing.space16.roundToPx()
        val left = start.measure(bounds)
        val right = end.measure(bounds)
        val free = width - left.width - right.width - gap * 2
        val inline = free >= LibraryVideoConstants.MIN_TRACK_WIDTH.roundToPx()
        val bar = track.measure(Constraints.fixedWidth(if (inline) free else width))
        val separate = left.width + gap + right.width > width
        val labels = if (separate) left.height + gap + right.height else maxOf(left.height, right.height)
        val height = if (inline) maxOf(labels, bar.height) else labels + gap + bar.height
        layout(width, height) {
            val row = if (inline) height else labels
            left.placeRelative(0, if (separate) 0 else (row - left.height) / 2)
            right.placeRelative(width - right.width, if (separate) row - right.height else (row - right.height) / 2)
            if (inline) {
                bar.placeRelative(left.width + gap, (height - bar.height) / 2)
            } else {
                bar.placeRelative(0, labels + gap)
            }
        }
    }
}
