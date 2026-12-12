package app.pixroost.feature.library.ui

/** Window-level Escape closes the inspector first, then the original photo. */
fun LibraryPhotoController.closeIfOpen(): Boolean {
    if (state.value.selectedItem == null) return false
    close()
    return true
}
