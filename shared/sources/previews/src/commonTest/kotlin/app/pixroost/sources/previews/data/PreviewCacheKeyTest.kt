package app.pixroost.sources.previews.data

import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.previews.domain.PreviewConstants
import app.pixroost.sources.previews.domain.PreviewRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class PreviewCacheKeyTest {
    @Test
    fun `cache identity distinguishes every field and canonicalizes the preview bound`() {
        val ref = RemoteRef(1, "a:1:b", "r1")
        val input = PreviewRequest(ref, 64)
        val variants = listOf(
            input,
            input.copy(ref = ref.copy(sourceId = 2)),
            input.copy(ref = ref.copy(key = "a")),
            input.copy(ref = ref.copy(revision = "r2")),
            input.copy(sizePx = 65),
        )
        assertEquals(variants.size, variants.map(PreviewCacheKey::of).toSet().size)
        val max = input.copy(sizePx = PreviewConstants.MAX_SIDE_PX)
        assertEquals(PreviewCacheKey.of(max), PreviewCacheKey.of(input.copy(sizePx = Int.MAX_VALUE)))
    }

    @Test
    fun `unknown revisions are uncached and request logging hides item identifiers`() {
        val ref = RemoteRef(1, "private-key", "private-revision")
        val request = PreviewRequest(ref, 64)
        assertFalse("private" in request.toString())
        assertNull(PreviewCacheKey.of(request.copy(ref = ref.copy(revision = null))))
        assertFailsWith<IllegalArgumentException> { PreviewRequest(ref, 0) }
    }
}
