package app.pixroost.app.ui.firstrun

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun FirstRunPoint(body: String, title: String? = null, icon: String = FirstRunConstants.CHECK) {
    val colors = PixroostTokens.colors
    val typography = PixroostTokens.typography
    val path = remember(icon) { PathParser().parsePathString(icon).toPath() }
    val tint = if (icon == FirstRunConstants.LOCK) colors.lampTint else colors.tonal
    val badge = if (title == null) {
        Modifier.size(PixroostSpacing.space24)
    } else {
        Modifier.size(FirstRunConstants.BADGE_SIZE)
            .background(tint, PixroostTokens.shapes.round)
            .padding(PixroostSpacing.space8)
    }
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space16),
    ) {
        val leading = if (title ==
            null
        ) {
            badge.testTag("first-run-line-icon").alignBy { it.measuredHeight / 2 }
        } else {
            badge
        }
        Canvas(leading) {
            scale(size.minDimension / FirstRunConstants.VIEWPORT, pivot = Offset.Zero) {
                drawPath(
                    path,
                    color = if (title == null) colors.primary else colors.onTonal,
                    style = Stroke(FirstRunConstants.STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
        if (title == null) {
            Text(
                body,
                modifier = Modifier.testTag("first-run-line-text").alignBy {
                    (
                        it.measuredHeight -
                            (it[LastBaseline] - it[FirstBaseline])
                        ) /
                        2
                },
                style = typography.body,
                color = colors.text,
            )
        } else {
            Column {
                Text(title, style = typography.bodyStrong, color = colors.text)
                Text(body, style = typography.caption, color = colors.textSecondary)
            }
        }
    }
}
