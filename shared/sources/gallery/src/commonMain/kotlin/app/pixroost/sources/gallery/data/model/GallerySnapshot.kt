package app.pixroost.sources.gallery.data.model

data class GallerySnapshot(
    val access: GalleryAccess,
    val volumes: List<GalleryVolume>,
    val unavailableVolumes: Set<String> = emptySet(),
) {
    override fun toString(): String = "GallerySnapshot(access=$access, volumeCount=${volumes.size})"
}
