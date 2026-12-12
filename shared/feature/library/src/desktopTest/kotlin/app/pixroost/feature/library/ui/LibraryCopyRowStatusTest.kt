package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.ui.component.LibraryCopyLabels
import app.pixroost.feature.library.ui.component.LibraryCopyRow
import app.pixroost.library.domain.model.LibraryCopyAvailability
import java.util.Locale
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class LibraryCopyRowStatusTest {
    @Test
    fun `every copy of the same source reports its own status in both languages`() {
        val previous = Locale.getDefault()
        try {
            listOf(Locale.forLanguageTag("ru-RU"), Locale.ENGLISH).forEach { locale ->
                Locale.setDefault(locale)
                verifyStatuses()
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun verifyStatuses() = runDesktopComposeUiTest(width = 360, height = 700) {
        val first = LibraryDetailsVisualFixtures.state.details!!.copies.first()
        var available = ""
        var unavailable = ""
        setContent {
            val label = LibraryCopyLabels.availability(LibraryCopyAvailability.Available)
            val hiddenLabel = LibraryCopyLabels.availability(LibraryCopyAvailability.Inaccessible)
            SideEffect {
                available = label
                unavailable = hiddenLabel
            }
            PixroostTheme {
                Column {
                    LibraryCopyRow(first.copy(availability = LibraryCopyAvailability.Available))
                    LibraryCopyRow(first.copy(instanceId = 99, availability = LibraryCopyAvailability.Inaccessible))
                }
            }
        }
        onAllNodesWithText(first.sourceTitle).assertCountEquals(2)
        onNodeWithText(runOnIdle { available }).assertIsDisplayed()
        onNodeWithText(runOnIdle { unavailable }).assertIsDisplayed()
    }
}
