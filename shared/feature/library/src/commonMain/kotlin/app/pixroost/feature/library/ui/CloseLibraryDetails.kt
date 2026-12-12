package app.pixroost.feature.library.ui

/** Lets the platform's window-level Escape handler dismiss the active inspector. */
fun LibraryDetailsController.closeIfOpen(): Boolean {
    if (state.value.selectedItem == null) return false
    close()
    return true
}
