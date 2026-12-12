package app.pixroost.database.dao

import app.pixroost.database.model.MediaType

data class LibraryOriginalRow(
    val assetId: Long,
    val sourceId: Long,
    val remoteKey: String,
    val revision: String,
    val mediaType: MediaType,
    val fileName: String?,
)
