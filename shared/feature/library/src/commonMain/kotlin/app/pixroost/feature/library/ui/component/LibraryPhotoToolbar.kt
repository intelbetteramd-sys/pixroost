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
import app.pixroost.feature.library.resources.photo_zoom_in
import app.pixroost.feature.library.resources.photo_zoom_out
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryPhotoToolbar(zoom: LibraryPhotoZoom) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PixroostSpacing.space8, Alignment.CenterHorizontally),
    ) {
        LabeledIconButton(
            stringResource(Res.string.photo_zoom_out),
            { zoom.step(false) },
            Modifier.testTag("photo-minus"),
            enabled = zoom.scale > 1f,
        ) { LibraryZoomIcon(false) }
        LabeledIconButton(
            stringResource(Res.string.photo_fit),
            zoom::reset,
            Modifier.testTag("photo-fit"),
            enabled = zoom.scale > 1f,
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
            { zoom.step(true) },
            Modifier.testTag("photo-plus"),
            enabled = zoom.scale < LibraryPhotoConstants.MAX_ZOOM,
        ) { LibraryZoomIcon(true) }
    }
}
