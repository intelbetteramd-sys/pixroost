package app.pixroost.feature.library.ui.component

import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostSpacing

internal object LibraryGridConstants {
    const val PHONE_COLUMNS = 4
    val ADAPTIVE_WIDTH = 600.dp
    val MIN_ADAPTIVE_TILE = 104.dp
    val MIN_DESKTOP_TILE = 112.dp
    const val LARGE_FONT_SCALE = 2f
    const val PINCH_THRESHOLD = 1.15f
    const val MENU_DOT_DIVISOR = 3
    const val MENU_DOT_RADIUS_DIVISOR = 12
    val DESKTOP_CONTENT_PADDING = 20.dp
    val DESKTOP_SCROLLER_THUMB = 6.dp
    val DESKTOP_SCROLLER_HEIGHT = 64.dp
    val TILE_GAP = 2.dp
    val DESKTOP_TILE_GAP = PixroostSpacing.space4
    val SCROLLER_HIT = PixroostSpacing.space48
    val SCROLLER_TRACK = 4.dp
    val SCROLLER_THUMB = 8.dp
    const val SCROLLER_LINGER_MS = 1_500L
    val SCROLLER_BUBBLE_MAX_WIDTH = 160.dp
    const val MAX_SOURCE_MARKS = 3
    const val PHONE_MARK_RANK = 3

    // Matches the diameter of the design system's thumbnail SourceMark.
    val SOURCE_MARK_SIZE = 20.dp
    const val HEADER_ITEMS = 1
    const val HEADER_KEY = "feed-header"
    const val STATUS_KEY = "feed-status"
    const val DATE_TYPE = "date"
    const val MEDIA_TYPE = "media"
    const val PLACEHOLDERS = 8
}
