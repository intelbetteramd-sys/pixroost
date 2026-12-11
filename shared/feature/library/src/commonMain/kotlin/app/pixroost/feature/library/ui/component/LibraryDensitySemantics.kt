package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_density_columns
import app.pixroost.feature.library.resources.feed_density_decrease
import app.pixroost.feature.library.resources.feed_density_increase
import app.pixroost.feature.library.ui.model.LibraryGridDensity
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun Modifier.libraryDensitySemantics(presentation: LibraryGridPresentation): Modifier {
    val label = stringResource(Res.string.feed_density_columns, presentation.density.columns)
    val increase = stringResource(Res.string.feed_density_increase)
    val decrease = stringResource(Res.string.feed_density_decrease)
    return if (!presentation.phone) {
        this
    } else {
        semantics {
            stateDescription = label
            customActions = buildList {
                if (presentation.density != LibraryGridDensity.Large) {
                    add(
                        CustomAccessibilityAction(increase) {
                            presentation.zoom(true)
                            true
                        },
                    )
                }
                if (presentation.density != LibraryGridDensity.Small) {
                    add(
                        CustomAccessibilityAction(decrease) {
                            presentation.zoom(false)
                            true
                        },
                    )
                }
            }
        }
    }
}
