package app.pixroost.feature.library.ui.model

import app.pixroost.core.result.AppError
import app.pixroost.library.domain.model.LibraryAssetDetails
import app.pixroost.library.domain.model.LibraryItem

/** The selection and its live details. Use the details' preview item for rendering the preview. */
data class LibraryDetailsState(
    val selectedItem: LibraryItem? = null,
    val details: LibraryAssetDetails? = null,
    val loading: Boolean = false,
    val error: AppError? = null,
)
