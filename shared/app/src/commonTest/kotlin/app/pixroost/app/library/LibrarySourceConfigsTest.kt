package app.pixroost.app.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class LibrarySourceConfigsTest {
    @Test
    fun `private paths and volume identities survive escaped JSON without leaking in diagnostics`() {
        val config = LibrarySourceConfig(
            path = "C:\\Фото\\семья \"лето\"",
            rootIdentity = "private-root-identity",
            knownVolumes = setOf("external_primary", "1234-ABCD"),
        )
        assertEquals(config, LibrarySourceConfigs.decode(LibrarySourceConfigs.encode(config)))
        assertFalse(config.toString().contains("private-root"))
        assertFalse(config.toString().contains("Фото"))
    }

    @Test
    fun `missing optional configuration is allowed and malformed JSON is not silently discarded`() {
        assertEquals(LibrarySourceConfig(), LibrarySourceConfigs.decode("{}"))
        assertFailsWith<IllegalArgumentException> { LibrarySourceConfigs.decode("[") }
        assertFailsWith<IllegalArgumentException> { LibrarySourceConfigs.decode("{\"knownVolumes\":{}}") }
        assertFailsWith<IllegalArgumentException> { LibrarySourceConfigs.decode("{\"path\":123}") }
        assertFailsWith<IllegalArgumentException> { LibrarySourceConfigs.decode("{\"knownVolumes\":[true]}") }
    }
}
