package app.pixroost.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.ui.component.ArchiveStatus
import app.pixroost.designsystem.ui.component.LibraryFilters
import app.pixroost.designsystem.ui.model.ArchiveStatusState
import app.pixroost.designsystem.ui.model.LibraryFilter
import app.pixroost.designsystem.ui.model.LibrarySourceOption

@Composable
internal fun LibraryCatalog(modifier: Modifier = Modifier) {
    Column(
        modifier.padding(PixroostSpacing.space16),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space16),
    ) {
        LibraryFilters(
            LibraryFilter.All,
            {},
            listOf(LibrarySourceOption("yandex", "Яндекс Диск", 20412)),
            totalCount = 30000,
        )
        LibraryFilters(
            LibraryFilter.AtSource("yandex"),
            {},
            listOf(LibrarySourceOption("yandex", "Яндекс Диск", 20412)),
            totalCount = 30000,
            videosEnabled = false,
        )
        ArchiveStatus(
            ArchiveStatusState.Verified("Фото с телефона — на ПК «Дом»", "Проверено в 14:20"),
            {},
            {},
            Modifier.fillMaxWidth(),
        )
        ArchiveStatus(
            ArchiveStatusState.Waiting("Ждёт ПК «Дом»: 34 фото", "Отправятся сами, когда ПК будет в сети"),
            {},
            {},
            Modifier.fillMaxWidth(),
        )
        ArchiveStatus(
            ArchiveStatusState.Waiting("Отправляем на ПК «Дом»: 128 из 212", "", progress = 0.6f),
            {},
            {},
            Modifier.fillMaxWidth(),
        )
        ArchiveStatus(
            ArchiveStatusState.Paused("Пауза: нет Wi-Fi", "212 фото отправятся дома"),
            {},
            {},
            Modifier.fillMaxWidth(),
        )
        ArchiveStatus(
            ArchiveStatusState.Off("Автоархив выключен", "20 412 фото ещё не на ПК «Дом»", "Включить"),
            {},
            {},
            Modifier.fillMaxWidth(),
        )
        ArchiveStatus(
            ArchiveStatusState.Off("Auto-archive off", "Phone photos are not yet on PC Home", "Enable"),
            {},
            {},
            Modifier.fillMaxWidth(),
        )
    }
}
