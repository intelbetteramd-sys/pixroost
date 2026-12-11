package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import app.pixroost.designsystem.theme.PixroostTokens

/** Three fixed geometry dots independent of text scaling. */
@Composable
internal fun LibraryMenuIcon(modifier: Modifier = Modifier) {
    val ink = PixroostTokens.colors.text
    Canvas(modifier.fillMaxSize()) {
        val gap = size.height / LibraryGridConstants.MENU_DOT_DIVISOR
        val radius = size.width / LibraryGridConstants.MENU_DOT_RADIUS_DIVISOR
        for (step in -1..1) {
            drawCircle(ink, radius, Offset(center.x, center.y + step * gap))
        }
    }
}
