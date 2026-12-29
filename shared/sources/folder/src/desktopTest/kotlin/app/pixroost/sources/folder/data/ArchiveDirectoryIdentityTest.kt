package app.pixroost.sources.folder.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArchiveDirectoryIdentityTest {
    @Test
    fun `only nonredirecting Cloud Files tags are admitted for the archive picker`() {
        for (index in 0..15) {
            assertTrue(ArchiveDirectoryIdentity.cloudTag(0x9000001Au or (index.toUInt() shl 12)))
        }
        // Mount point, symbolic link, other Microsoft tag and an unknown vendor tag.
        for (tag in listOf(0xA0000003u, 0xA000000Cu, 0x9000001Bu, 0xB000001Au)) {
            assertFalse(ArchiveDirectoryIdentity.cloudTag(tag))
        }
    }
}
