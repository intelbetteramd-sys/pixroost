package app.pixroost.feature.library.ui.model

/** A changed source or permission epoch invalidates even a decoded, currently displayed image. */
data class LibraryPhotoAccess(val connectionEpoch: Long = 0, val permissionEpoch: Long = 0)
