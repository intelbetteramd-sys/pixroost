package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

@Composable
internal fun rememberFastScrollVisibility(
    desktop: Boolean,
    isScrolling: Boolean,
    interaction: LibraryFastScrollInteraction,
): Boolean {
    val interacting = interaction.draggedIndex != null || interaction.focused || interaction.expanded
    val engaged = isScrolling || interacting
    var lingering by remember { mutableStateOf(false) }
    LaunchedEffect(engaged) {
        if (engaged) {
            lingering = true
        } else {
            delay(LibraryGridConstants.SCROLLER_LINGER_MS)
            lingering = false
        }
    }
    return desktop || engaged || lingering
}
