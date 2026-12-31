package app.pixroost.desktop.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.pixroost.app.ui.PaneFocus
import app.pixroost.app.ui.PixroostRoot
import app.pixroost.desktop.video.DesktopVideoController
import app.pixroost.feature.library.ui.closeIfOpen
import java.awt.Window

@Composable
internal fun DesktopLibraryContent(
    runtime: DesktopLibraryRuntime,
    video: DesktopVideoController,
    window: Window,
    paneFocus: PaneFocus,
) {
    val photo by runtime.photo.state.collectAsState()
    val videoState by video.state.collectAsState()
    PixroostRoot(
        paneFocus = paneFocus,
        feedImmersive = photo.selectedItem != null || videoState.selectedItem != null,
        feedContent = { DesktopLibraryFeed(runtime, video) { runtime.chooser.show(window) } },
        feedEscape = { runtime.details.closeIfOpen() || video.close() || runtime.photo.closeIfOpen() },
    )
}
