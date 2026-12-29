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
    private var disposed = false
    private val changes = PropertyChangeListener {
        EventQueue.invokeLater {
            if (!disposed) shell.onTrayChanged(SystemTray.isSupported() && icon in tray.trayIcons)
        }
    }

    private fun register() {
        tray.addPropertyChangeListener(ICONS, changes)
        tray.addPropertyChangeListener(SUPPORT, changes)
        tray.add(icon)
        shell.onTrayChanged(icon in tray.trayIcons)
    }

    override fun close() {
        disposed = true
        tray.removePropertyChangeListener(ICONS, changes)
        tray.removePropertyChangeListener(SUPPORT, changes)
        tray.remove(icon)
    }

    companion object {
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
