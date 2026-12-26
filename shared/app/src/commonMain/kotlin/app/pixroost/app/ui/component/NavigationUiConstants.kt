package app.pixroost.app.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal object NavigationUiConstants {
    /** Width of the Windows navigation pane in the mockups (docs/design/README.md). */
    val PANE_WIDTH: Dp = 248.dp
    val RAIL_WIDTH: Dp = 96.dp
    val APP_BAR_HEIGHT: Dp = 64.dp
    val ICON_SIZE: Dp = 24.dp
    val PANE_ICON_SIZE: Dp = 18.dp
    val PANE_ITEM_HEIGHT: Dp = 36.dp
    val PANE_MARK_WIDTH: Dp = 3.dp
    val PANE_MARK_HEIGHT: Dp = 16.dp
    val BOTTOM_BAR_HEIGHT: Dp = 80.dp
    val LARGE_TEXT_BOTTOM_BAR_HEIGHT: Dp = 128.dp
    val SHORT_WINDOW_HEIGHT: Dp = 280.dp

    // A standard header, bottom bar, divider and at least one 48 dp content row.
    val MIN_PHONE_HEIGHT: Dp = APP_BAR_HEIGHT + BOTTOM_BAR_HEIGHT + 1.dp + 48.dp
    const val LARGE_TEXT_SCALE = 2f
    const val NAVIGATION_LABEL_MAX_LINES = 3
    const val GLYPH_VIEWPORT = 24f
    const val GLYPH_STROKE = 1.8f
    val WIDE_RAIL_MIN: Dp = 220.dp
    val WIDE_RAIL_MAX: Dp = 360.dp
    val WIDE_RAIL_DECORATION: Dp = 100.dp
    val WIDE_RAIL_ITEM_HEIGHT: Dp = 56.dp
    val WIDE_RAIL_ICON_WIDTH: Dp = 48.dp
    val WIDE_RAIL_ICON_HEIGHT: Dp = 40.dp
    val WIDE_RAIL_ITEM_END: Dp = 20.dp
}
