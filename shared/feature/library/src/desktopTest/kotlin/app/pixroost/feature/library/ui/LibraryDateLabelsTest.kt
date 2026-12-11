package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import app.pixroost.feature.library.ui.component.LibraryCountText
import app.pixroost.feature.library.ui.component.LibraryDateText
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class LibraryDateLabelsTest {
    @Test
    fun `Russian dates and full photo video counts follow the feed labels`() = assertLabels(
        Locale.forLanguageTag("ru-RU"),
        listOf(
            "Сегодня",
            "Вчера, 10 декабря",
            "8 декабря, вторник",
            "14 июля 2025",
            "Дата неизвестна",
            "21 фото, 1 видео",
        ),
    )

    @Test
    fun `English dates and full photo video counts follow the feed labels`() = assertLabels(
        Locale.ENGLISH,
        listOf(
            "Today",
            "Yesterday, December 10",
            "December 8, Tuesday",
            "July 14, 2025",
            "Date unknown",
            "21 photos, 1 video",
        ),
    )

    private fun assertLabels(locale: Locale, expected: List<String>) {
        val previous = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            runComposeUiTest {
                val today = LocalDate(2026, 12, 11)
                setContent {
                    Column {
                        Text(LibraryDateText.day(today, today))
                        Text(LibraryDateText.day(LocalDate(2026, 12, 10), today))
                        Text(LibraryDateText.day(LocalDate(2026, 12, 8), today))
                        Text(LibraryDateText.day(LocalDate(2025, 7, 14), today))
                        Text(LibraryDateText.day(null, today))
                        Text(LibraryCountText.media(total = 22, videos = 1))
                    }
                }
                expected.forEach { onNodeWithText(it).assertExists() }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}
