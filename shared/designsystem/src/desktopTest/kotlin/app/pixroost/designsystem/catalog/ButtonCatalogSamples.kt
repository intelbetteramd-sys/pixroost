package app.pixroost.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.ui.component.DangerButton
import app.pixroost.designsystem.ui.component.LabeledIconButton
import app.pixroost.designsystem.ui.component.LampButton
import app.pixroost.designsystem.ui.component.LinkButton
import app.pixroost.designsystem.ui.component.PrimaryButton
import app.pixroost.designsystem.ui.component.SecondaryButton
import app.pixroost.designsystem.ui.component.SettingSwitch
import app.pixroost.designsystem.ui.component.TonalButton

@Composable
internal fun ButtonCatalogSamples(english: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8)) {
        PrimaryButton(
            text = if (english) "Search for photos in the library" else "Найти фотографии в медиатеке",
            onClick = {},
            enabled = enabled,
            icon = { ButtonCatalogSearchIcon() },
        )
        TonalButton(if (english) "Choose more photos" else "Выбрать ещё фото", {}, enabled = enabled)
        SecondaryButton(if (english) "Cancel" else "Отмена", {}, enabled = enabled)
        DangerButton(if (english) "Move to the recycle bin" else "Удалить в корзину", {}, enabled = enabled)
        LinkButton(if (english) "Open settings" else "Открыть настройки", {}, enabled = enabled)
        LampButton(if (english) "Review copies" else "Разобрать", {}, enabled = enabled)
        LabeledIconButton(if (english) "Search photos" else "Поиск по фото", {}, enabled = enabled) {
            ButtonCatalogSearchIcon()
        }
        SettingSwitch(true, {}, if (english) "Receive photos" else "Принимать фото", enabled = enabled)
        SettingSwitch(false, {}, if (english) "Start with Windows" else "Запускать вместе с Windows", enabled = enabled)
    }
}
