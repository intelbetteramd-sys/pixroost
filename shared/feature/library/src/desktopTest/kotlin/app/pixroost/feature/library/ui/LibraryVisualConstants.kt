package app.pixroost.feature.library.ui

internal object LibraryVisualConstants {
    const val PHONE_WIDTH = 400
    const val PHONE_HEIGHT = 850
    const val DESKTOP_WIDTH = 1280
    const val DESKTOP_HEIGHT = 820
    const val FONT_SCALE_NORMAL = 1f
    const val FONT_SCALE_LARGE = 2f
    const val ROOT_TAG = "library-visual-screen"
    const val TILE_TAG_PREFIX = "library-visual-tile-"
    const val PREVIEW_TIMEOUT_MILLIS = 20_000L
    const val CACHE_DELETE_ATTEMPTS = 100
    const val CACHE_DELETE_DELAY_MILLIS = 50L
    const val LOCK_RELEASE_DELAY_MILLIS = 100L
    const val OUTPUT_PROPERTY = "pixroost.feed.screenshot.dir"
    const val DEFAULT_OUTPUT_DIRECTORY = "build/reports/feed-screenshots"
}
