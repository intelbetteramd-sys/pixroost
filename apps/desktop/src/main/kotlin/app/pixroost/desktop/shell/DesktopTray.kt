package app.pixroost.desktop.shell

import app.pixroost.core.AppInfo
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import java.awt.EventQueue
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.beans.PropertyChangeListener
import java.util.ResourceBundle
import javax.swing.Timer

/** Registration must succeed before the close button may hide the only window. */
internal class DesktopTray private constructor(private val tray: SystemTray, private val shell: DesktopShell) :
    AutoCloseable {
    private val icon = TrayIcon(TrayMark.image, AppInfo.NAME, menu(shell)).apply {
        isImageAutoSize = true
        addActionListener { shell.show() }
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(event: MouseEvent) {
                if (event.button == MouseEvent.BUTTON1 && event.clickCount == 1) shell.show()
            }
        })
    }
    private val windows = System.getProperty("os.name").startsWith("Windows")
    private val taskbar = if (windows) WindowsTaskbar.current() else null
    private val monitor = Timer(CHECK_MILLIS) { if (!shell.visible) checkRegistration() }
    private var disposed = false
    private val changes = PropertyChangeListener { EventQueue.invokeLater(::checkRegistration) }

    private fun registered(): Boolean = !disposed && SystemTray.isSupported() &&
        icon in tray.trayIcons && (taskbar == null || taskbar == WindowsTaskbar.current())

    private fun checkRegistration() {
        if (!disposed && !registered()) {
            shell.onTrayChanged(false)
            close()
        }
    }

    private fun register() {
        check(taskbar != 0L)
        tray.addPropertyChangeListener(ICONS, changes)
        tray.addPropertyChangeListener(SUPPORT, changes)
        tray.add(icon)
        check(registered())
        shell.trayReady = ::registered
        shell.onTrayChanged(true)
        monitor.start()
    }

    override fun close() {
        if (disposed) return
        disposed = true
        monitor.stop()
        shell.trayReady = { false }
        tray.removePropertyChangeListener(ICONS, changes)
        tray.removePropertyChangeListener(SUPPORT, changes)
        tray.remove(icon)
    }

    companion object {
        private const val CHECK_MILLIS = 1_000
        private const val ICONS = "trayIcons"
        private const val SUPPORT = "systemTray"

        fun install(shell: DesktopShell): DesktopTray? {
            val registration = appCatching {
                if (SystemTray.isSupported() && !System.getProperty("os.name").startsWith("Mac")) {
                    DesktopTray(SystemTray.getSystemTray(), shell)
                } else {
                    null
                }
            }.getOrNull() ?: return null
            return appCatching { registration.apply { register() } }.getOrNull()
                .also { if (it == null) registration.close() }
        }

        private fun menu(shell: DesktopShell): PopupMenu {
            val labels = ResourceBundle.getBundle("library")
            return PopupMenu().apply {
                add(MenuItem(labels.getString("tray_open")).apply { addActionListener { shell.show() } })
                addSeparator()
                add(MenuItem(labels.getString("tray_exit")).apply { addActionListener { shell.quit() } })
            }
        }
    }
}
