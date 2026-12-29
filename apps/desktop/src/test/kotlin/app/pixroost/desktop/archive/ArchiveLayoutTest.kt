package app.pixroost.desktop.archive

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ArchiveLayoutTest {
    @Test
    fun `the three presets match the first run examples`() {
        assertEquals("2026/2026-05/IMG_2041.HEIC", ArchiveLayout.default.sample())
        assertEquals("2026/IMG_2041.HEIC", ArchiveLayout.preset(ArchiveLayout.Kind.YEAR).sample())
        assertEquals("Pixel 8/2026-05/IMG_2041.HEIC", ArchiveLayout.preset(ArchiveLayout.Kind.DEVICE).sample())
    }

    @Test
    fun `localised variables share a portable template`() {
        val input = """Фото\{устройство}\{источник}\{год}-{месяц}-{день}\{имя файла}"""
        val custom = assertNotNull(ArchiveLayout.custom(input))
        assertEquals("Фото/Pixel 8/Camera/2026-05-12/IMG_2041.HEIC", custom.sample())
        assertEquals(custom.sample(), assertNotNull(ArchiveLayout.custom(custom.template)).sample())
        assertEquals("2026/05/IMG_2041.HEIC", assertNotNull(ArchiveLayout.custom("{год}/{месяц}/{имя}")).sample())
    }

    @Test
    fun `a custom template cannot escape or discard the original name`() {
        val cases = listOf(
            "{год}/".repeat(73) + "{имя}",
            "", "  ", "../{name}", "x/../{name}", "x\\..\\{имя}", "./{name}", "/{name}", "C:\\{name}",
            "x//{name}", "x./{name}", "\\\\server\\{name}", "NUL.png/{name}", " {name}", "x\n/{name}",
            "{missing}/{name}", "{year}", "{name}/old", "{name}/{name}", "{name}.jpg", "x".repeat(513) + "/{name}",
        )
        for (invalid in cases) assertNull(ArchiveLayout.custom(invalid), invalid)
    }

    private fun ArchiveLayout.sample() = example().replace(File.separatorChar, '/')
}
