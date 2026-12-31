package app.pixroost.desktop.firstrun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.appCatching
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.desktop.firstrun.SetupActions
import app.pixroost.desktop.firstrun.SetupSelection
import app.pixroost.desktop.firstrun.SetupStep
import app.pixroost.desktop.firstrun.ui.component.SetupBody
import app.pixroost.desktop.firstrun.ui.component.SetupFooter
import app.pixroost.desktop.firstrun.ui.component.SetupUiConstants
import app.pixroost.desktop.firstrun.ui.model.SetupState
import java.util.ResourceBundle

@Composable
internal fun SetupScreen(
    state: SetupState,
    actions: SetupActions,
    tray: Boolean,
    picker: () -> SetupSelection?,
    modifier: Modifier = Modifier,
) {
    val strings = ResourceBundle.getBundle("setup")
    key(state.step) {
        val focus = remember { FocusRequester() }
        var picking by remember { mutableStateOf(false) }
        var restore by remember { mutableStateOf(false) }
        val openDialog by rememberUpdatedState(picker)
        LaunchedEffect(picking) {
            if (picking) {
                when (val result = appCatching { openDialog() }) {
                    is AppResult.Success -> actions.pick(result.value)
                    is AppResult.Failure -> actions.pickerFailed()
                }
                picking = false
                restore = true
            }
        }
        LaunchedEffect(restore, state.busy) {
            if (restore && !state.busy) {
                withFrameNanos { }
                focus.requestFocus()
                restore = false
            }
        }
        SetupViewport(
            modifier = modifier.onPreviewKeyEvent {
                val goBack = it.key == Key.Escape && it.type == KeyEventType.KeyUp && state.editable && !picking
                if (goBack) actions.back()
                goBack
            },
            footer = { SetupFooter(state, actions, strings) },
        ) {
            SetupBody(state, actions, strings, tray, { picking = true }, focus)
        }
    }
}
