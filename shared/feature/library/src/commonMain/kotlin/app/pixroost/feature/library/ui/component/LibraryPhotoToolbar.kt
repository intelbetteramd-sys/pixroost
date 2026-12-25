package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.ui.component.LabeledIconButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.photo_fit
import app.pixroost.feature.library.resources.photo_next
import app.pixroost.feature.library.resources.photo_previous
import app.pixroost.feature.library.resources.photo_zoom_in
import app.pixroost.feature.library.resources.photo_zoom_out
import app.pixroost.feature.library.ui.model.LibraryPhotoNavigation
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryPhotoToolbar(
    zoom: LibraryPhotoZoom?,
    navigation: LibraryPhotoNavigation,
    focus: LibraryPhotoFocus,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space8, Alignment.CenterHorizontally),
    ) {
        LabeledIconButton(
            stringResource(Res.string.photo_previous),
            { navigation.previous?.invoke() },
            focus.arrowButton(false).testTag("photo-previous"),
            enabled = navigation.previous != null,
        ) { LibraryPhotoChevron(false) }
        LabeledIconButton(
            stringResource(Res.string.photo_zoom_out),
            { zoom?.step(false) },
            Modifier.testTag("photo-minus"),
            enabled = zoom != null && zoom.scale > 1f,
        ) { LibraryZoomIcon(false) }
        LabeledIconButton(
            stringResource(Res.string.photo_fit),
            { zoom?.reset() },
            Modifier.testTag("photo-fit"),
            enabled = zoom != null && zoom.scale > 1f,
        ) {
            val ink = LocalContentColor.current
            Canvas(Modifier) {
                val stroke = LibraryDetailsConstants.ICON_STROKE.toPx()
                val unit = size.minDimension / LibraryPhotoConstants.ICON_DIVISOR
                for (x in listOf(-unit, unit)) {
                    for (y in listOf(-unit, unit)) {
                        val corner = center + Offset(x, y) * 2f
                        drawLine(ink, corner, corner - Offset(x, 0f), stroke, StrokeCap.Round)
                        drawLine(ink, corner, corner - Offset(0f, y), stroke, StrokeCap.Round)
                    }
                }
            }
        }
        LabeledIconButton(
            stringResource(Res.string.photo_zoom_in),
            { zoom?.step(true) },
            Modifier.testTag("photo-plus"),
            enabled = zoom != null && zoom.scale < LibraryPhotoConstants.MAX_ZOOM,
        ) { LibraryZoomIcon(true) }
        LabeledIconButton(
            stringResource(Res.string.photo_next),
            { navigation.next?.invoke() },
            focus.arrowButton(true).testTag("photo-next"),
            enabled = navigation.next != null,
        ) { LibraryPhotoChevron(true) }
    }
}
