package app.pixroost.designsystem.catalog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser

@Composable
internal fun MarksCatalogBadgeIcon(pathData: String) {
    val color = LocalContentColor.current
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(Modifier.fillMaxSize()) {
        scale(size.minDimension / MarksCatalogConstants.ICON_GRID, pivot = Offset.Zero) {
            drawPath(
                path,
                color,
                style = Stroke(MarksCatalogConstants.ICON_STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}
