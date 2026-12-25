package app.pixroost.desktop.library

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import java.awt.Component
import java.nio.file.Path
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

/** The modal chooser belongs to the Swing event dispatch thread and the current application window. */
internal class DesktopFolderChooser(
    private val capture: (Path) -> DesktopFolderSources.Selection,
    private val onSelected: (DesktopFolderSources.Selection) -> Unit,
    private val onFailure: (StorageError) -> Unit,
) {
    private var open = false

    fun approve(path: Path) {
        val choice = appCatching({ StorageError() }) { capture(path) }
        when (choice) {
            is AppResult.Success -> onSelected(choice.value)
            is AppResult.Failure -> onFailure(StorageError())
        }
    }

    fun show(parent: Component) = SwingUtilities.invokeLater {
        if (!open && parent.isDisplayable) {
            open = true
            try {
                val result = appCatching({ StorageError() }) {
                    val chooser = JFileChooser().apply {
                        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                        isMultiSelectionEnabled = false
                        addActionListener { event ->
                            if (event.actionCommand == JFileChooser.APPROVE_SELECTION) approve(selectedFile.toPath())
                        }
                    }
                    chooser.showOpenDialog(parent)
                }
                if (result is AppResult.Failure) onFailure(StorageError())
            } finally {
                open = false
            }
        }
    }
}
