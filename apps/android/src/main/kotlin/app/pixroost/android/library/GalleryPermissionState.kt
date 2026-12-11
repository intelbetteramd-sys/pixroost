package app.pixroost.android.library

internal data class GalleryPermissionState(
    val canShowPreviews: Boolean = false,
    val hasReadAccess: Boolean = false,
    val isLimited: Boolean = false,
    val deniedByUser: Boolean = false,
    val previewEpoch: Long = 0,
)
