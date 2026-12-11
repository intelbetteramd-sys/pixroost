package app.pixroost.feature.library.ui

import app.pixroost.feature.library.ui.component.LibraryPlaceLayout
import app.pixroost.feature.library.ui.component.LibraryPlaceOrder
import app.pixroost.library.domain.model.LibraryLocation
import app.pixroost.sources.api.domain.model.SourceKind
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryPlaceMarksTest {
    @Test
    fun `copy marks deduplicate sources and keep computer clouds phone order`() {
        val phone = LibraryLocation(1, SourceKind.DEVICE_GALLERY, "Phone")
        val cloud = LibraryLocation(2, SourceKind.YANDEX_DISK, "Cloud")
        val folder = LibraryLocation(3, SourceKind.LOCAL_FOLDER, "Folder")
        val computer = LibraryLocation(4, SourceKind.PIXROOST_ARCHIVE, "Computer")
        assertEquals(
            listOf(computer, folder, cloud, phone),
            LibraryPlaceOrder.sorted(listOf(phone, cloud, folder, computer, cloud)),
        )
    }

    @Test
    fun `overflow counts as the third mark and uses fewer icons when text grows`() {
        assertEquals(3, LibraryPlaceLayout.icons(3, 100f, 20f, 2f) { 28f })
        assertEquals(2, LibraryPlaceLayout.icons(4, 100f, 20f, 2f) { 28f })
        assertEquals(1, LibraryPlaceLayout.icons(4, 64f, 20f, 2f) { 36f })
    }
}
