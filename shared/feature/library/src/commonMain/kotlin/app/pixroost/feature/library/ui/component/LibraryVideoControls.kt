package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.PrimaryButton
import app.pixroost.designsystem.ui.component.controlFocusRing
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.video_pause
import app.pixroost.feature.library.resources.video_play
import app.pixroost.feature.library.resources.video_position
import app.pixroost.feature.library.resources.video_replay
import app.pixroost.feature.library.resources.video_resume
import app.pixroost.feature.library.resources.video_seek
import app.pixroost.feature.library.ui.model.LibraryVideoState
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

@Composable
internal fun LibraryVideoControls(state: LibraryVideoState, onToggle: () -> Unit, onSeek: (Long) -> Unit) {
    val duration = state.durationMs?.takeIf { it > 0 }
    val enabled = state.seekable && duration != null && !state.loading
    var pending by remember(duration, enabled) { mutableStateOf<Long?>(null) }
    val position = pending ?: state.positionMs.coerceIn(0, duration ?: Long.MAX_VALUE)
    val current = libraryVideoTime(position)
    val total = libraryVideoTime(duration)
    val label = when {
        state.playing -> Res.string.video_pause
        state.ended -> Res.string.video_replay
        state.positionMs > 0 -> Res.string.video_resume
        else -> Res.string.video_play
    }
    Column(
        Modifier.widthIn(max = LibraryVideoConstants.MAX_CONTROLS_WIDTH).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space8),
    ) {
        val seek = stringResource(Res.string.video_seek)
        val time = stringResource(Res.string.video_position, current, total)
        LibraryVideoTimeline(current, total) {
            val desktop = PixroostTokens.formFactor == PixroostFormFactor.Desktop
            var focused by remember { mutableStateOf(false) }
            val track = PixroostTokens.colors.primary.copy(alpha = LibraryVideoConstants.INACTIVE_TRACK_ALPHA)
            Slider(
                colors = if (desktop) SliderDefaults.colors(inactiveTrackColor = track) else SliderDefaults.colors(),
                value = if (duration == null) 0f else position.toFloat() / duration,
                onValueChange = { fraction ->
                    if (enabled && duration != null) pending = (duration.toDouble() * fraction).roundToLong()
                },
                modifier = Modifier.testTag("library-video-slider")
                    .controlFocusRing(PixroostTokens.shapes.small, desktop && focused)
                    .onFocusChanged { focused = it.hasFocus }.semantics {
                        contentDescription = seek
                        stateDescription = time
                    },
                enabled = enabled,
                onValueChangeFinished = {
                    pending?.let(onSeek)
                    pending = null
                },
            )
        }
        PrimaryButton(
            stringResource(label),
            onToggle,
            Modifier.testTag("library-video-toggle"),
            enabled = !state.loading,
        )
    }
}
