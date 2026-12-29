package app.pixroost.app.ui.firstrun

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import app.pixroost.app.ui.FocusRingScrollSpec
import app.pixroost.designsystem.theme.PixroostSpacing

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FirstRunScreen(
    step: FirstRunStep,
    canSelect: Boolean,
    permissionGroup: GalleryPermissionGroup,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    busy: Boolean = false,
    partial: PartialGalleryAccess = PartialGalleryAccess.Selected,
) {
    Box(modifier.fillMaxSize().testTag("first-run-root"), contentAlignment = Alignment.TopCenter) {
        val inset = with(LocalDensity.current) { PixroostSpacing.space8.toPx() }
        val focusSpec = remember(inset) { FocusRingScrollSpec(inset) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides focusSpec) {
            key(step) {
                Column(
                    modifier = Modifier.widthIn(max = FirstRunConstants.MAX_WIDTH)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = PixroostSpacing.space24, vertical = PixroostSpacing.space16),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    FirstRunIntro(step, canSelect, permissionGroup, partial)
                    FirstRunActions(step, onPrimary, onSecondary, error, busy)
                }
            }
        }
    }
}
