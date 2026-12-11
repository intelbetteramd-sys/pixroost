package app.pixroost.app.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.pixroost.app.navigation.AppDestination
import app.pixroost.designsystem.theme.PixroostTokens

/** Decorative navigation symbol; its parent provides the localized destination label. */
@Composable
internal fun SectionGlyph(destination: AppDestination, modifier: Modifier = Modifier, selected: Boolean = false) {
    val glyph = NavigationGlyphPaths.forDestination(destination)
    val foreground = LocalContentColor.current
    val cutout = PixroostTokens.colors.tonal
    Canvas(modifier.size(NavigationUiConstants.ICON_SIZE).clearAndSetSemantics {}) {
        val stroke = Stroke(width = NavigationUiConstants.GLYPH_STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val viewport = NavigationUiConstants.GLYPH_VIEWPORT
        scale(size.width / viewport, size.height / viewport, pivot = Offset.Zero) {
            glyph.outlines.forEach { drawPath(it, foreground, style = stroke) }
            if (selected) {
                glyph.fills.forEach { drawPath(it, foreground) }
                glyph.cutoutLines.forEach { drawPath(it, cutout, style = stroke) }
                glyph.cutoutShapes.forEach { drawPath(it, cutout) }
            }
        }
    }
}
