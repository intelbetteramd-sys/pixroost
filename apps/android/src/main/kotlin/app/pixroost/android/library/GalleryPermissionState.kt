package app.pixroost.android.library

import app.pixroost.core.result.AppError

internal data class GalleryPermissionState(
    val canShowPreviews: Boolean = false,
    val hasReadAccess: Boolean = false,
    val isLimited: Boolean = false,
    val deniedByUser: Boolean = false,
    val error: AppError? = null,
    val previewEpoch: Long = 0,
)
