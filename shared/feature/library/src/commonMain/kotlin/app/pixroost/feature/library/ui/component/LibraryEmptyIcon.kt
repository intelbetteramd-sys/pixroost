package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import app.pixroost.designsystem.theme.PixroostTokens

@Composable
internal fun LibraryEmptyIcon(camera: Boolean, modifier: Modifier = Modifier) {
    val data = if (camera) LibraryEmptyIconConstants.CAMERA else LibraryEmptyIconConstants.PHOTOS
    val path = remember(data) { PathParser().parsePathString(data).toPath() }
    val color = PixroostTokens.colors.onTonal
    Box(
        modifier.size(LibraryEmptyIconConstants.ART)
            .background(PixroostTokens.colors.tonal, PixroostTokens.shapes.round)
            .clearAndSetSemantics { hideFromAccessibility() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(LibraryEmptyIconConstants.ICON)) {
            scale(size.width / LibraryEmptyIconConstants.VIEWBOX, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(path, color, style = Stroke(LibraryEmptyIconConstants.STROKE))
            }
        }
    }
}
