package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

@Composable
internal fun SourceMarkIcon(pathData: String, color: Color, thumbnail: Boolean) {
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    val diameter = if (thumbnail) SourceMarkConstants.THUMBNAIL_ICON_SIZE else SourceMarkConstants.ICON_SIZE
    val stroke = if (thumbnail) SourceMarkConstants.THUMBNAIL_ICON_STROKE else SourceMarkConstants.ICON_STROKE

    Canvas(Modifier.size(diameter.dp)) {
        scale(size.minDimension / SourceMarkConstants.ICON_GRID, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
