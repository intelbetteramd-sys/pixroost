package app.pixroost.android.library

import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import app.pixroost.sources.gallery.data.MediaStoreGateway
import app.pixroost.sources.gallery.data.model.GalleryAccess
import app.pixroost.sources.gallery.data.model.GallerySnapshot
import app.pixroost.sources.gallery.data.model.GalleryVolume
import kotlinx.io.RawSource

/** Android 10 has no generation watermarks or recent-unmounted-volume receipt. */
internal class LegacyGalleryGateway : MediaStoreGateway {
    var sourceId = 0L
    var cardMounted = true

    override suspend fun snapshot(): GallerySnapshot = GallerySnapshot(
        GalleryAccess(images = true, videos = true, selected = false),
        if (cardMounted) listOf(PRIMARY, CARD) else listOf(PRIMARY),
    )

    override suspend fun read(volume: GalleryVolume, sinceGeneration: Long?): List<SourceMedia> =
        if (volume.name == CARD.name) listOf(media()) else emptyList()

    override suspend fun readKeys(volume: GalleryVolume): Set<String> = read(volume, null).map { it.ref.key }.toSet()

    override suspend fun find(ref: RemoteRef): SourceMedia? = media().takeIf { cardMounted && it.ref == ref }

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): ByteArray = error("No thumbnail requested")

    override suspend fun open(ref: RemoteRef): RawSource = error("No original requested")

    private fun media() = SourceMedia(RemoteRef(sourceId, CARD_KEY, "r1"), MediaType.PHOTO)

    companion object {
        const val CARD_KEY = "card/images/17"
        val PRIMARY = GalleryVolume("external_primary", "primary-v1", generation = null)
        val CARD = GalleryVolume("card", "card-v1", generation = null)
    }
}
