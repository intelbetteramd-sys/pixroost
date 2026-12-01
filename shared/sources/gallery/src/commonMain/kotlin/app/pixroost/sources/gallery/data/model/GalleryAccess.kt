package app.pixroost.sources.gallery.data.model

data class GalleryAccess(val images: Boolean, val videos: Boolean, val selected: Boolean) {
    val canRead: Boolean get() = images || videos || selected
    val isFull: Boolean get() = images && videos
}
