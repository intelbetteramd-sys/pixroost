package app.pixroost.feature.library.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import app.pixroost.core.result.AppError
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.ui.component.LibraryDetailsConstants
import app.pixroost.feature.library.ui.component.LibraryDetailsContent
import app.pixroost.feature.library.ui.model.LibraryDetailsState
import app.pixroost.library.domain.model.LibraryItem

/** Keeps the real feed composed behind a modal sheet or beside a readable, fixed-width inspector. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryDetailsLayout(
    state: LibraryDetailsState,
    onOpen: (LibraryItem) -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    preview: @Composable (LibraryItem, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    accessError: AppError? = null,
    content: @Composable ((LibraryItem) -> Unit, Long?) -> Unit,
) {
    val colors = PixroostTokens.colors
    val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
    val paneWidth = if (desktop) LibraryDetailsConstants.DESKTOP_WIDTH else LibraryDetailsConstants.TABLET_WIDTH
    val breakpoint = if (desktop) {
        LibraryDetailsConstants.DESKTOP_BREAKPOINT
    } else {
        LibraryDetailsConstants.TABLET_BREAKPOINT
    }
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val opened = state.selectedItem != null
    BoxWithConstraints(
        modifier.fillMaxSize().onPreviewKeyEvent {
            if (opened && it.key == Key.Escape && it.type == KeyEventType.KeyUp) {
                onClose()
                true
            } else {
                false
            }
        },
    ) {
        val remaining = maxWidth - paneWidth - LibraryDetailsConstants.DIVIDER_WIDTH
        val pane = windowWidth > breakpoint && remaining >= LibraryDetailsConstants.MIN_FEED_WIDTH
        val detailsContent: @Composable () -> Unit = {
            LibraryDetailsContent(state, onClose, onRetry, preview, accessError = accessError)
        }
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) { content(onOpen, state.selectedItem?.assetId) }
            if (opened && pane) {
                VerticalDivider(thickness = LibraryDetailsConstants.DIVIDER_WIDTH, color = colors.line)
                Box(
                    Modifier.width(paneWidth).fillMaxHeight().background(colors.surface).testTag("where-details-panel"),
                ) { detailsContent() }
            }
        }
        if (opened && !pane) {
            ModalBottomSheet(
                onDismissRequest = onClose,
                modifier = Modifier.testTag("where-details-modal"),
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                shape = PixroostTokens.shapes.sheet,
                containerColor = colors.surface,
            ) {
                Box(
                    Modifier.align(
                        Alignment.CenterHorizontally,
                    ).widthIn(max = LibraryDetailsConstants.SHEET_CONTENT_WIDTH)
                        .heightIn(
                            max =
                            this@BoxWithConstraints.maxHeight * LibraryDetailsConstants.SHEET_HEIGHT_FRACTION,
                        )
                        .testTag("where-details-sheet"),
                ) { detailsContent() }
            }
        }
    }
}
