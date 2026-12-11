package app.pixroost.feature.library.ui.component

import androidx.compose.ui.unit.dp

/** Photos and camera paths from the approved feed.html symbols i-photos and i-camera. */
internal object LibraryEmptyIconConstants {
    val ART = 72.dp
    val ICON = 32.dp
    val CONTENT_WIDTH = 340.dp
    const val VIEWBOX = 24f
    const val STROKE = 1.8f
    const val PHOTOS = "M6 3H18A3 3 0 0 1 21 6V18A3 3 0 0 1 18 21H6A3 3 0 0 1 3 18V6A3 3 0 0 1 6 3Z " +
        "M21 15.5L16 10.5L5 21 M10.75 9A1.75 1.75 0 1 1 7.25 9A1.75 1.75 0 1 1 10.75 9Z"
    const val CAMERA = "M4 8.5A1.5 1.5 0 0 1 5.5 7H7.8L9.5 4.5H14.5L16.2 7H18.5A1.5 1.5 0 0 1 20 8.5V17.5" +
        "A1.5 1.5 0 0 1 18.5 19H5.5A1.5 1.5 0 0 1 4 17.5Z M15.5 13A3.5 3.5 0 1 1 8.5 13A3.5 3.5 0 1 1 15.5 13Z"
}
