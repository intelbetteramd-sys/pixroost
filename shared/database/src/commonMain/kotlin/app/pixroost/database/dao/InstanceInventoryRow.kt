package app.pixroost.database.dao

import app.pixroost.database.model.InstanceState

/** Columns needed to reconcile a source inventory without reading revisions, hashes or proof metadata. */
data class InstanceInventoryRow(
    val id: Long,
    val assetId: Long,
    val remoteKey: String,
    val state: InstanceState,
    val isAccessible: Boolean,
)
