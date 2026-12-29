package app.pixroost.app.ui.firstrun

/** What is visible, independent of whether the OS offers a picker. */
enum class PartialGalleryAccess {
    Selected,
    Photos,
    Videos,
    PhotosAndSelectedVideos,
    VideosAndSelectedPhotos,
}
