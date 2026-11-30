package app.pixroost.designsystem.catalog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable
internal fun ButtonCatalogSearchIcon(modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.fillMaxSize()) {
        val scale = size.minDimension / 24
        val stroke = 1.75f * scale
        drawCircle(color, 6.5f * scale, Offset(11 * scale, 11 * scale), style = Stroke(stroke))
        drawLine(color, Offset(15.8f * scale, 15.8f * scale), Offset(20 * scale, 20 * scale), stroke, StrokeCap.Round)
    }
}
