package app.pixroost.feature.library.ui

import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_no_access
import app.pixroost.feature.library.ui.component.LibraryEmptyContent
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryFilter
import app.pixroost.library.domain.model.LibrarySourceSummary
import app.pixroost.sources.api.domain.model.SourceKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibraryEmptyContentTest {
    @Test
    fun `access and storage failures take priority over an empty filter`() {
        val state = LibraryFeedState(loading = false, filter = LibraryFilter.Videos)
        val denied = LibraryEmptyContent.resolve(state, PermissionDeniedError())
        assertEquals(Res.string.feed_no_access, denied.body)
        assertEquals(LibraryEmptyContent.Action.Connect, denied.action)
        assertEquals(
            LibraryEmptyContent.Action.Refresh,
            LibraryEmptyContent.resolve(state, StorageError()).action,
        )
    }

    @Test
    fun `connected empty source and empty filter have different explanations and actions`() {
        val state = LibraryFeedState(
            loading = false,
            sources = listOf(LibrarySourceSummary(1, SourceKind.DEVICE_GALLERY, "Phone", 0)),
        )
        assertTrue(LibraryEmptyContent.resolve(state, null).camera)
        assertEquals(LibraryEmptyContent.Action.Refresh, LibraryEmptyContent.resolve(state, null).action)
        val filtered = LibraryEmptyContent.resolve(state.copy(filter = LibraryFilter.Videos), null)
        assertFalse(filtered.camera)
        assertEquals(LibraryEmptyContent.Action.Reset, filtered.action)
    }
}
