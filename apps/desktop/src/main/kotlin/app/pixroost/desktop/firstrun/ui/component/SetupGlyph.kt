package app.pixroost.desktop.firstrun.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import app.pixroost.designsystem.theme.PixroostTokens

/** Line icons on the same grid as the desktop navigation. */
@Composable
internal fun SetupGlyph(name: String) {
    val ink = PixroostTokens.colors.onTonal
    val glyph = remember(name) {
        val path = if (name == "archive") {
            "M9 2V11M5 7L9 11L13 7M2 12V15H16V12"
        } else {
            "M3 2H15Q17 2 17 4V14Q17 16 15 16H3Q1 16 1 14V4Q1 2 3 2Z M2 13L6 9L10 13L13 10L16 13 M12 6h0.3"
        }
        PathParser().parsePathString(path).toPath()
    }
    Canvas(Modifier.size(SetupUiConstants.Glyph)) {
        scale(size.width / SetupUiConstants.Glyph.value, pivot = Offset.Zero) {
            drawPath(
                glyph,
                ink,
                style = Stroke(SetupUiConstants.STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}
