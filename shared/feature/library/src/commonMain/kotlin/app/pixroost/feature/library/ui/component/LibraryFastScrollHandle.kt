package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

@Composable
internal fun LibraryFastScrollHandle(
    interaction: LibraryFastScrollInteraction,
    description: String,
    monthLabel: String,
    active: Boolean,
    offset: Float,
    trackHeight: Float,
    lastIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val select by rememberUpdatedState(onSelect)
    val currentOffset by rememberUpdatedState(offset)
    val pointer = if (!active) {
        Modifier
    } else {
        Modifier
            .clickable { interaction.expanded = true }
            .pointerInput(interaction, trackHeight, lastIndex) {
                detectVerticalDragGestures(
                    onDragStart = { interaction.begin(currentOffset, it.y, trackHeight, lastIndex) },
                    onVerticalDrag = { change, _ -> interaction.move(change.position.y, trackHeight, lastIndex) },
                    onDragCancel = interaction::cancel,
                    onDragEnd = { interaction.finish(select) },
                )
            }
    }
    Box(
        modifier.semantics {
            contentDescription = description
            stateDescription = monthLabel
            role = Role.Button
            onClick {
                interaction.expanded = true
                true
            }
        }.onFocusChanged { interaction.focused = it.isFocused }
            .onKeyEvent {
                val activate = it.type == KeyEventType.KeyUp && (it.key == Key.Enter || it.key == Key.Spacebar)
                if (activate) interaction.expanded = true
                activate
            }
            .focusable()
            .then(pointer),
    ) { content() }
}
