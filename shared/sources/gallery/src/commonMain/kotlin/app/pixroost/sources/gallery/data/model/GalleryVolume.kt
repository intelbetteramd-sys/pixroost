package app.pixroost.sources.gallery.data.model

/** One concrete volume. A null generation indicates that incremental metadata queries are unavailable. */
data class GalleryVolume(val name: String, val version: String, val generation: Long?) {
    override fun toString(): String = "GalleryVolume(hasGeneration=${generation != null})"
}
