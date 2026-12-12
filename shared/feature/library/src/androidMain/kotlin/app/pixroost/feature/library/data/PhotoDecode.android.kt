package app.pixroost.feature.library.data

import androidx.compose.ui.graphics.ImageBitmap

internal actual suspend fun decodeOriginalPhoto(reader: OriginalPhotoReader): ImageBitmap =
    AndroidPhotoDecoder.decode(reader)
