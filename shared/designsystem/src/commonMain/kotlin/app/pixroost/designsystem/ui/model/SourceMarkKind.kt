package app.pixroost.designsystem.ui.model

/** The place represented by a decorative [app.pixroost.designsystem.ui.component.SourceMark]. */
enum class SourceMarkKind {
    Yandex,
    Dropbox,
    OneDrive,
    WebDav,
    GooglePhotos,
    Phone,
    Laptop,
    Archive,

    /** A local folder, offered by callers in desktop UI. */
    Folder,
}
