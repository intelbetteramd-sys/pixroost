package app.pixroost.feature.library.ui

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.sources.api.domain.model.Capability
import app.pixroost.sources.api.domain.model.ChangeBatch
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceKind
import app.pixroost.sources.api.domain.model.SourceQuota
import app.pixroost.sources.api.domain.model.SyncCursor
import app.pixroost.sources.previews.domain.PreviewSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.RawSource
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO

/** Reads encoded preview fixtures from the test classpath. Full references must match a fixture. */
internal class LibraryVisualPreviewSource(
    override val id: Long,
    override val kind: SourceKind,
    private val resources: Map<RemoteRef, String>,
) : PreviewSource {
    val generated = ConcurrentHashMap.newKeySet<RemoteRef>()

    override val capabilities = setOf(Capability.READ, Capability.THUMBNAILS)

    override fun changes(cursor: SyncCursor?): Flow<AppResult<ChangeBatch>> =
        flowOf(AppResult.Failure(UnsupportedOperationError()))

    override suspend fun quota(): AppResult<SourceQuota?> = AppResult.Success(null)

    override suspend fun validatePreview(ref: RemoteRef): AppResult<RemoteRef> =
        if (ref.sourceId == id && ref in resources) AppResult.Success(ref) else AppResult.Failure(NotFoundError())

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray> {
        val resource = resources[ref]?.takeIf { ref.sourceId == id } ?: return AppResult.Failure(NotFoundError())
        require(sizePx > 0)
        val bytes = checkNotNull(javaClass.classLoader.getResourceAsStream(resource)) {
            "Missing feed illustration: $resource"
        }.use { it.readBytes() }
        val bounded = boundedPng(bytes, sizePx)
        generated.add(ref)
        return AppResult.Success(bounded)
    }

    override suspend fun open(ref: RemoteRef): AppResult<RawSource> =
        error("The screenshot test must only request thumbnails")

    private fun boundedPng(bytes: ByteArray, sizePx: Int): ByteArray {
        val image = checkNotNull(ImageIO.read(bytes.inputStream())) { "Invalid feed illustration" }
        check(image.width == image.height) { "Expected a square feed illustration" }
        if (image.width <= sizePx) return bytes

        val scaled = BufferedImage(sizePx, sizePx, BufferedImage.TYPE_INT_ARGB)
        val graphics = scaled.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            graphics.drawImage(image, 0, 0, sizePx, sizePx, null)
        } finally {
            graphics.dispose()
        }
        return ByteArrayOutputStream().use { output ->
            check(ImageIO.write(scaled, "png", output))
            output.toByteArray()
        }
    }
}
