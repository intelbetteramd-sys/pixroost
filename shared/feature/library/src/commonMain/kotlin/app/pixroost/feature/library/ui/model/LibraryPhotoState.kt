package app.pixroost.feature.library.ui.model

import androidx.compose.ui.graphics.ImageBitmap
import app.pixroost.core.result.AppError
import app.pixroost.library.domain.model.LibraryItem
import app.pixroost.library.domain.model.LibraryOriginal

data class LibraryPhotoState(
    val selectedItem: LibraryItem? = null,
    val original: LibraryOriginal? = null,
    val image: ImageBitmap? = null,
    val loading: Boolean = false,
    val error: AppError? = null,
    val access: LibraryPhotoAccess = LibraryPhotoAccess(),
)
