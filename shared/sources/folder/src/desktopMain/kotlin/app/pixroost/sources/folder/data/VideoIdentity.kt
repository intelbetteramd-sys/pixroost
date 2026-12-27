package app.pixroost.sources.folder.data

/** Identity of the actual descriptor and the directory handles used to reach it, starting at the volume root. */
internal data class VideoIdentity(
    val directories: List<String>,
    val fileId: String,
    val size: Long,
    val lastModified: Long,
)
