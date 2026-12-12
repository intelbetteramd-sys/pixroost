package app.pixroost.feature.library.ui

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.NotFoundError
import app.pixroost.sources.api.domain.OriginalSource
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.previews.domain.PreviewSource
import kotlinx.io.RawSource
import kotlinx.io.asSource
import java.util.concurrent.atomic.AtomicInteger

/** Treats an approved illustration's encoded file as the test original; thumbnail requests are forbidden. */
internal class LibraryPhotoVisualSource(private val delegate: PreviewSource) :
    PreviewSource by delegate,
    OriginalSource {
    val opened = AtomicInteger()
    val closed = AtomicInteger()

    override suspend fun validateOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RemoteRef> =
        delegate.validatePreview(ref)

    override suspend fun openOriginal(ref: RemoteRef, maxBytes: Long): AppResult<RawSource> {
        val resource = LibraryVisualFixtures.photosByReference[ref] ?: return AppResult.Failure(NotFoundError())
        val input = checkNotNull(javaClass.classLoader.getResourceAsStream(resource)).asSource()
        opened.incrementAndGet()
        return AppResult.Success(object : RawSource by input {
            override fun close() {
                try {
                    input.close()
                } finally {
                    closed.incrementAndGet()
                }
            }
        })
    }

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int): AppResult<ByteArray> =
        error("The original photo must never fall back to a thumbnail")

    override suspend fun open(ref: RemoteRef): AppResult<RawSource> =
        error("The viewer must use the bounded original contract")
}
