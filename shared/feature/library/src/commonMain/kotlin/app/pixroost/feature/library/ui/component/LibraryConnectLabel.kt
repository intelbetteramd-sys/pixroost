package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_add_folder
import app.pixroost.feature.library.resources.feed_connect_gallery
import app.pixroost.feature.library.resources.feed_open_settings
import app.pixroost.feature.library.ui.model.LibraryConnectAction
import org.jetbrains.compose.resources.stringResource

internal object LibraryConnectLabel {
    @Composable
    fun text(action: LibraryConnectAction): String = stringResource(
        when (action) {
            LibraryConnectAction.Gallery -> Res.string.feed_connect_gallery
            LibraryConnectAction.Folder -> Res.string.feed_add_folder
            LibraryConnectAction.Settings -> Res.string.feed_open_settings
        },
    )
}
