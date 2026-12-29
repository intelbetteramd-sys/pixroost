package app.pixroost.desktop.shell

import app.pixroost.app.ui.PaneFocus
import java.awt.Component
import java.awt.EventQueue
import java.awt.Window
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

/** Keep keyboard input on the Compose surface when the same window is shown again. */
internal class DesktopWindowFocus(
    private val window: Window,
    private val shell: DesktopShell,
    private val focus: PaneFocus,
    private val onFocus: () -> Unit,
    private val onBlur: () -> Unit,
    restore: () -> Unit,
) : WindowAdapter(),
    AutoCloseable {
    private var previous: Component? = null
    private var pending: Component? = null
    private val transfer = object : FocusAdapter() {
        override fun focusGained(event: FocusEvent) {
            stopTransfer()
            EventQueue.invokeLater { restoreSelection(event.component) }
        }
    }

    private fun stopTransfer() {
        pending?.removeFocusListener(transfer)
        pending = null
    }

    private fun restoreSelection(component: Component) {
        if (component.isFocusOwner && shell.visible) focus.restore()
    }

    init {
        shell.beforeHide = {
            previous = window.mostRecentFocusOwner
            focus.save()
        }
        shell.bringToFront = {
            restore()
            if (window.isShowing) window.toFront()
        }
        window.addWindowFocusListener(this)
    }

    override fun windowGainedFocus(event: WindowEvent) {
        onFocus()
        val target = previous ?: return
        previous = null
        // AWT can put focus on the non-interactive host after a hide/show cycle.
        EventQueue.invokeLater {
            if (window.isFocused && target.isShowing) {
                if (target.isFocusOwner) {
                    restoreSelection(target)
                } else {
                    pending = target
                    target.addFocusListener(transfer)
                    if (!target.requestFocusInWindow()) stopTransfer()
                }
            }
        }
    }

    override fun windowLostFocus(event: WindowEvent) {
        stopTransfer()
        onBlur()
    }

    override fun close() {
        stopTransfer()
        window.removeWindowFocusListener(this)
        shell.beforeHide = {}
        shell.bringToFront = {}
    }
}
