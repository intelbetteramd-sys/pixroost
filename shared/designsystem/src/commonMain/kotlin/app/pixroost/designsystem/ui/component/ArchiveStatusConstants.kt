package app.pixroost.designsystem.ui.component

import androidx.compose.ui.unit.dp

internal object ArchiveStatusConstants {
    val BORDER = 1.dp
    val ICON_SIZE = 24.dp
    val MIN_TEXT_WIDTH = 180.dp
    const val PROGRESS_TRACK_ALPHA = 0.22f
    const val SENDING_PATH = "M12 3.5v10 M8 9.5l4 4 4-4 M5 15.5h14a1.5 1.5 0 0 1 1.5 1.5v2" +
        "a1.5 1.5 0 0 1-1.5 1.5H5a1.5 1.5 0 0 1-1.5-1.5v-2A1.5 1.5 0 0 1 5 15.5z"
    const val WAITING_PATH = "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0 M12 7v5l3.2 2"
    const val PAUSED_PATH = "M3 3l18 18 M8.6 16.2a5 5 0 0 1 6.8 0 M5.2 12.6a10 10 0 0 1 4.2-2.3 " +
        "M18.8 12.6a10 10 0 0 0-2.2-1.6 M2 9a15 15 0 0 1 4.3-2.7 M22 9a15 15 0 0 0-10.5-4 M12 19.8v.01"
    const val OFF_PATH = "M9 5.5v13 M15 5.5v13"
    const val CHEVRON_PATH = "M9.5 6l6 6-6 6"
}
