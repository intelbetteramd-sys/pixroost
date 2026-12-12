package app.pixroost.database.dao

import app.pixroost.database.model.InstanceQuality
import app.pixroost.database.model.InstanceState
import app.pixroost.database.model.SourceKind
import app.pixroost.database.model.SourceStatus

/** Display metadata and indexed availability of one physical copy. */
data class AssetCopyRow(
    val instanceId: Long,
    val sourceId: Long,
    val sourceKind: SourceKind,
    val sourceTitle: String,
    val sourceStatus: SourceStatus,
    val fileName: String?,
    val mimeType: String?,
    val sizeBytes: Long?,
    val quality: InstanceQuality,
    val state: InstanceState,
    val isAccessible: Boolean,
)
