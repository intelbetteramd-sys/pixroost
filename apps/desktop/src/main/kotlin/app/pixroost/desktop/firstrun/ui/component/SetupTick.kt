package app.pixroost.desktop.firstrun.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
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

@Composable
internal fun SetupTick() {
    val ink = PixroostTokens.colors.onPrimary
    val tick = remember { PathParser().parsePathString("M4 10L8 14L16 6").toPath() }
    Canvas(Modifier.fillMaxSize()) {
        scale(size.width / SetupUiConstants.Check.value, pivot = Offset.Zero) {
            drawPath(tick, ink, style = Stroke(SetupUiConstants.STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
