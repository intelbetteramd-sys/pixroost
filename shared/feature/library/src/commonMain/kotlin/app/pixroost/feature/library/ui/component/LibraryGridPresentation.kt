package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import app.pixroost.feature.library.ui.model.LibraryGridDensity

@Stable
internal class LibraryGridPresentation(
    val density: LibraryGridDensity,
    val phone: Boolean,
    val columns: GridCells,
    private val change: (LibraryGridDensity) -> Unit,
) {
    // Multiple gestures can reach this presentation before the next composition.
    private var requested = density

    fun zoom(inward: Boolean) {
        val step = if (inward) -1 else 1
        val next = LibraryGridDensity.entries.getOrNull(requested.ordinal + step) ?: return
        requested = next
        change(next)
    }

    companion object {
        @Composable
        fun rememberPresentation(
            phone: Boolean,
            desktop: Boolean,
            onBeforeChange: () -> Unit,
            externalColumns: Int?,
            onSelect: (Int) -> Unit,
        ): LibraryGridPresentation {
            var chosen by rememberSaveable { mutableIntStateOf(-1) }
            val default = if (LocalDensity.current.fontScale >= LibraryGridConstants.LARGE_FONT_SCALE) {
                LibraryGridDensity.Large
            } else {
                LibraryGridDensity.Standard
            }
            val density = LibraryGridDensity.entries.firstOrNull { it.columns == externalColumns }
                ?: LibraryGridDensity.entries.getOrNull(chosen) ?: default
            val columns = remember(phone, desktop, density) {
                when {
                    phone -> GridCells.Fixed(density.columns)
                    desktop -> GridCells.FixedSize(LibraryGridConstants.MIN_DESKTOP_TILE)
                    else -> GridCells.Adaptive(LibraryGridConstants.MIN_ADAPTIVE_TILE)
                }
            }
            return LibraryGridPresentation(density, phone, columns) { selected ->
                onBeforeChange()
                chosen = selected.ordinal
                onSelect(selected.columns)
            }
        }
    }
}
