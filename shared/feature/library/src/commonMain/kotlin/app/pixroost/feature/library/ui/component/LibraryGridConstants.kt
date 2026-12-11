package app.pixroost.feature.library.ui.component

import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostSpacing

internal object LibraryGridConstants {
    const val PHONE_COLUMNS = 4
    val ADAPTIVE_WIDTH = 600.dp
    val MIN_ADAPTIVE_TILE = 104.dp
    val TILE_GAP = 2.dp
    val SCROLLER_HIT = PixroostSpacing.space48
    val SCROLLER_TRACK = 4.dp
    val SCROLLER_THUMB = 8.dp
    val SCROLLER_BUBBLE_MAX_WIDTH = 160.dp
    const val MAX_SOURCE_MARKS = 3

    // Matches the diameter of the design system's thumbnail SourceMark.
    val SOURCE_MARK_SIZE = 20.dp
    const val HEADER_ITEMS = 1
    const val HEADER_KEY = "feed-header"
    const val STATUS_KEY = "feed-status"
    const val DATE_TYPE = "date"
    const val MEDIA_TYPE = "media"
    const val PLACEHOLDERS = 8
}
