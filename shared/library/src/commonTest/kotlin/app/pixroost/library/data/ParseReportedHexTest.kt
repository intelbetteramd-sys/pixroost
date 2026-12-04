package app.pixroost.library.data

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

class ParseReportedHexTest {
    @Test
    fun `only complete ASCII SHA-256 digests are parsed`() {
        assertContentEquals(ByteArray(32) { 0xab.toByte() }, parseReportedHex("Ab".repeat(32), 64))
        for (invalid in listOf(null, "a".repeat(63), "g".repeat(64), "１".repeat(64))) {
            assertNull(parseReportedHex(invalid, 64))
        }
    }
}
