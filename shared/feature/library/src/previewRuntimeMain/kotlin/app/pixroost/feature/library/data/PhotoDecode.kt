package app.pixroost.feature.library.data

import androidx.compose.ui.graphics.ImageBitmap

internal expect suspend fun decodeOriginalPhoto(reader: OriginalPhotoReader): ImageBitmap
