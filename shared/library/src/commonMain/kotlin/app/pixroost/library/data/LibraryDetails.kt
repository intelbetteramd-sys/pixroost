package app.pixroost.library.data

import androidx.room3.withReadTransaction
import app.pixroost.database.PixroostDatabase
import app.pixroost.library.domain.model.LibraryAssetDetails
import kotlin.time.Instant

internal class LibraryDetails(private val database: PixroostDatabase) {
    suspend fun read(assetId: Long): LibraryAssetDetails? = database.withReadTransaction {
        val asset = database.assetDao().getById(assetId) ?: return@withReadTransaction null
        val index = database.instanceIndexDao()
        val copies = index.getAssetCopies(assetId).map(LibraryMappings::copyDetails)
        val assetIds = listOf(assetId)
        val preview = index.getBestAccessibleCopies(assetIds, sourceId = null).singleOrNull()?.let { copy ->
            val locations = index.getPresentLocations(assetIds).map(LibraryMappings::location)
            LibraryMappings.item(asset, copy, locations)
        }
        LibraryAssetDetails(
            assetId = asset.id,
            type = LibraryMappings.mediaType(asset.mediaType),
            takenAt = asset.takenAt?.let(Instant::fromEpochMilliseconds),
            width = asset.width,
            height = asset.height,
            durationMillis = asset.durationMs,
            copies = copies,
            previewItem = preview,
        )
    }
}
