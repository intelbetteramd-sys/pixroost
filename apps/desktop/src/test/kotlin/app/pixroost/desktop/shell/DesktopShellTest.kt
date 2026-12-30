package app.pixroost.desktop.shell

import java.awt.Color
import java.awt.image.BufferedImage
import java.util.Locale
import java.util.ResourceBundle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class DesktopShellTest {
    @Test
    fun `login stays hidden only with a working tray and can always be restored`() {
        for (tray in listOf(false, true)) {
            val shell = DesktopShell({}, { fail("Unexpected exit") }, startInTray = true)
            assertFalse(shell.visible)
            shell.onTrayChanged(tray)
            assertEquals(!tray, shell.visible)
            shell.show()
            assertTrue(shell.visible)
        }
    }

    @Test
    fun `a tray that disappeared during login cannot leave the user without a window`() {
        val shell = DesktopShell({}, { fail("Unexpected exit") }, startInTray = true)
        shell.trayReady = { false }
        shell.onTrayChanged(true)
        assertTrue(shell.visible)
    }

    @Test
    fun `close pauses video and hides only while the tray is available`() {
        val actions = mutableListOf<String>()
        val shell = DesktopShell({ actions.add("pause") }, { actions.add("quit") })
        shell.bringToFront = { actions.add("show") }
        shell.onTrayChanged(true)
        shell.closeWindow()
        assertFalse(shell.visible)
        assertEquals(listOf("pause"), actions)
        shell.show()
        assertTrue(shell.visible)
        shell.closeWindow()
        shell.onTrayChanged(false)
        assertTrue(shell.visible)
        shell.closeWindow()
        shell.show()
        shell.quit()
        assertEquals(listOf("pause", "show", "pause", "show", "pause", "quit"), actions)
    }

    @Test
    fun `missing taskbar at the moment of closing overrides an earlier registration`() {
        var exited = false
        val shell = DesktopShell({}, { exited = true })
        shell.onTrayChanged(true)
        shell.trayReady = { false }
        shell.closeWindow()
        assertTrue(exited)
        assertTrue(shell.visible)
    }

    @Test
    fun `failed registration keeps close as full exit`() {
        var exits = 0
        val shell = DesktopShell({}, { exits++ })
        shell.closeWindow()
        assertEquals(1, exits)
    }

    @Test
    fun `quit wins over a pending request to show a hidden window`() {
        var exits = 0
        val shell = DesktopShell({}, { exits++ })
        shell.bringToFront = { fail("Unexpected activation") }
        shell.onTrayChanged(true)
        shell.closeWindow()
        shell.quit()
        shell.onTrayChanged(false)
        shell.show()
        shell.closeWindow()
        assertFalse(shell.visible)
        assertEquals(1, exits)
    }

    @Test
    fun `tray uses the outlined window mark at each taskbar scale`() {
        for (variant in TrayMark.image.resolutionVariants) {
            val icon = variant as BufferedImage
            val side = icon.width
            assertEquals(side, icon.height)
            assertEquals(0, icon.getRGB(0, 0))
            assertEquals(0xFFF2A93B.toInt(), icon.getRGB(side / 4, side / 4))
            // The 1.5 px cross is antialiased at 16 px. At larger sizes its centre is solid ink.
            val centre = Color(icon.getRGB(side / 2, side / 2), true)
            assertEquals(255, centre.alpha)
            assertTrue(centre.red < 48 && centre.green < 48 && centre.blue < 64)
            if (side >= 24) assertEquals(0xFF172036.toInt(), centre.rgb)
        }
    }

    @Test
    fun `both tray commands name the application in English and Russian`() {
        val english = ResourceBundle.getBundle("library", Locale.ROOT)
        val russian = ResourceBundle.getBundle("library", Locale.forLanguageTag("ru"))
        for (key in listOf("tray_open", "tray_exit")) {
            assertTrue(english.getString(key).endsWith("Pixroost"))
            assertTrue(russian.getString(key).endsWith("Pixroost"))
            assertTrue(english.getString(key) != russian.getString(key))
        }
    }
}
