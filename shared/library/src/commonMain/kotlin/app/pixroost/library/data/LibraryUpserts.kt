package app.pixroost.library.data

import app.pixroost.database.dao.AssetDao
import app.pixroost.database.dao.InstanceDao
import app.pixroost.database.dao.InstanceIndexDao
import app.pixroost.database.entity.AssetEntity
import app.pixroost.database.entity.InstanceEntity
import app.pixroost.database.model.InstanceState
import app.pixroost.library.domain.LibraryConstants
import app.pixroost.sources.api.domain.model.SourceMedia

internal class LibraryUpserts(
    private val assets: AssetDao,
    private val instances: InstanceDao,
    private val instanceIndex: InstanceIndexDao,
) {
    suspend fun apply(
        media: SourceMedia,
        seenAt: Long,
        affectedAssets: MutableSet<Long>,
        full: LibraryFullScan? = null,
    ) {
        val previous = instances.findBySourceAndKey(media.ref.sourceId, media.ref.key)
        val oldAsset = previous?.let { checkNotNull(assets.getById(it.assetId)) }
        val reportedSha = parseReportedHex(media.sha256, LibraryConstants.SHA256_HEX_LENGTH)
        val changed = previous != null && contentChanged(previous, checkNotNull(oldAsset), media, reportedSha)
        val published = previous?.state == InstanceState.PRESENT && previous.isAccessible
        if (published && full?.defer(media, checkNotNull(previous), changed, reportedSha) == true) return
        val assetId = resolveAsset(media, previous, oldAsset, reportedSha, changed)

        val verified = verifiedCopy(previous, changed)
        val copy = InstanceEntity(
            id = previous?.id ?: 0,
            assetId = assetId,
            sourceId = media.ref.sourceId,
            remoteKey = media.ref.key,
            fileId = media.fileId,
            fileName = media.fileName,
            mimeType = media.mimeType,
            sizeBytes = media.sizeBytes,
            md5 = parseReportedHex(media.md5, LibraryConstants.MD5_HEX_LENGTH),
            sha256 = verified?.sha256 ?: reportedSha,
            providerHash = media.providerHash,
            quality = LibraryMappings.quality(media.quality),
            modifiedAt = media.modifiedAt?.toEpochMilliseconds(),
            revision = media.ref.revision,
            hashedRevision = verified?.hashedRevision,
            inSharedFolder = media.inSharedFolder,
            state = InstanceState.PRESENT,
            verifiedAt = verified?.verifiedAt,
            lastSeenAt = seenAt,
            // A replayed FULL page preserves the published mask until the full stream succeeds.
            isAccessible = full == null || published,
        )
        if (previous == null) instances.insert(copy) else instances.update(copy)
        affectedAssets.add(assetId)
        if (oldAsset != null) affectedAssets.add(oldAsset.id)
    }

    private fun verifiedCopy(previous: InstanceEntity?, changed: Boolean) = previous?.takeIf {
        !changed && it.revision != null && it.hashedRevision == it.revision && it.verifiedAt != null &&
            it.sha256?.size == LibraryConstants.SHA256_HEX_LENGTH / 2
    }

    private suspend fun resolveAsset(
        media: SourceMedia,
        previous: InstanceEntity?,
        oldAsset: AssetEntity?,
        reportedSha: ByteArray?,
        changed: Boolean,
    ): Long {
        val metadata = AssetEntity(
            mediaType = LibraryMappings.mediaType(media.type),
            takenAt = media.takenAt?.toEpochMilliseconds(),
            width = media.width,
            height = media.height,
            durationMs = media.durationMillis,
        )
        val exact = if (reportedSha != null && (previous?.sha256 == null || changed)) {
            instanceIndex.findExactAsset(reportedSha, metadata.mediaType, previous?.id)
        } else {
            null
        }
        return if (exact != null) {
            exact
        } else if (
            previous != null && oldAsset != null && canRetainAsset(previous, oldAsset, metadata, reportedSha, changed)
        ) {
            if (!instanceIndex.hasOtherCopies(oldAsset.id, previous.id)) {
                val updated = oldAsset.copy(
                    takenAt = metadata.takenAt,
                    width = metadata.width,
                    height = metadata.height,
                    durationMs = metadata.durationMs,
                )
                if (updated != oldAsset) assets.update(updated)
            }
            oldAsset.id
        } else {
            assets.insert(metadata)
        }
    }

    private fun canRetainAsset(
        previous: InstanceEntity,
        oldAsset: AssetEntity,
        metadata: AssetEntity,
        reportedSha: ByteArray?,
        changed: Boolean,
    ): Boolean = !changed || (
        oldAsset.mediaType == metadata.mediaType && reportedSha != null && reportedSha.contentEquals(previous.sha256)
        )

    private fun contentChanged(
        previous: InstanceEntity,
        asset: AssetEntity,
        media: SourceMedia,
        sha: ByteArray?,
    ): Boolean {
        val conflictingSha = sha != null && previous.sha256 != null && !sha.contentEquals(previous.sha256)
        val modifiedAt = media.modifiedAt?.toEpochMilliseconds()
        val unversionedChange = previous.revision == null && (
            conflicts(previous.modifiedAt, modifiedAt) || conflicts(previous.sizeBytes, media.sizeBytes) ||
                conflicts(previous.fileId, media.fileId)
            )
        return previous.revision != media.ref.revision || asset.mediaType != LibraryMappings.mediaType(media.type) ||
            conflictingSha || unversionedChange
    }

    private fun <T> conflicts(old: T?, new: T?): Boolean = old != null && new != null && old != new
}
