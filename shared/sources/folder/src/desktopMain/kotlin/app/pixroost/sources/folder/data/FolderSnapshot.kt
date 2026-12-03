package app.pixroost.sources.folder.data

import app.pixroost.sources.api.domain.model.InventoryCoverage
import app.pixroost.sources.api.domain.model.SourceMedia

internal data class FolderSnapshot(
    val rootIdentity: String?,
    val items: List<SourceMedia>,
    val coverage: InventoryCoverage = InventoryCoverage.COMPLETE,
) {
    override fun toString(): String = "FolderSnapshot(itemCount=${items.size})"
}
