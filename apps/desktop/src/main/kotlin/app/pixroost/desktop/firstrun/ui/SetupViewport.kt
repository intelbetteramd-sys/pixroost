package app.pixroost.desktop.firstrun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import app.pixroost.app.ui.FocusRingScrollSpec
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.desktop.firstrun.ui.component.SetupUiConstants

/** Pin the footer where possible. In small windows the actions scroll together with the form. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SetupViewport(
    footer: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = PixroostTokens.colors
    val scroll = rememberScrollState()
    val style = LocalScrollbarStyle.current.copy(unhoverColor = colors.outline, hoverColor = colors.primary)
    val margin = with(LocalDensity.current) { space16.toPx() }
    val spec = remember(margin) { FocusRingScrollSpec(margin) }
    BoxWithConstraints(modifier.fillMaxSize().background(colors.background), contentAlignment = Alignment.TopCenter) {
        val short = maxHeight < SetupUiConstants.Short * LocalDensity.current.fontScale
        val frame = Modifier.widthIn(max = SetupUiConstants.Width).fillMaxSize().background(colors.surface)
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            Box(frame) {
                val bar: @Composable () -> Unit = {
                    VerticalScrollbar(
                        rememberScrollbarAdapter(scroll),
                        Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        style = style,
                    )
                }
                Column(
                    if (short) {
                        Modifier.keepSetupFocus(
                            scroll,
                            margin,
                        ).verticalScroll(scroll)
                    } else {
                        Modifier.fillMaxSize()
                    },
                ) {
                    Box(if (short) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth()) {
                        val body = if (short) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier.fillMaxSize().keepSetupFocus(
                                scroll,
                                margin,
                            ).verticalScroll(scroll)
                        }
                        Box(body) { content() }
                        if (!short) bar()
                    }
                    footer()
                }
                if (short) bar()
            }
        }
    }
}
