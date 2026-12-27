package app.pixroost.android.library.video

import android.content.Context
import android.os.ParcelFileDescriptor
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.FileDescriptorDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import app.pixroost.feature.library.ui.model.LibraryVideoState

/** No URI resolver or remote fallback. The owner keeps the descriptor open until release. */
@OptIn(UnstableApi::class)
internal class Media3VideoEngine(context: Context, descriptor: ParcelFileDescriptor, preferSoftware: Boolean) :
    VideoEngine {
    private val renderers = DefaultRenderersFactory(context.applicationContext)
        .setEnableDecoderFallback(true)
        .setMediaCodecSelector(if (preferSoftware) MediaCodecSelector.PREFER_SOFTWARE else MediaCodecSelector.DEFAULT)
    private val player = ExoPlayer.Builder(context.applicationContext, renderers)
        .setUsePlatformDiagnostics(false)
        .setAudioAttributes(AudioAttributes.DEFAULT, true)
        .setHandleAudioBecomingNoisy(true)
        .build()
    private var released = false

    init {
        var prepared = false
        try {
            val source = ProgressiveMediaSource.Factory {
                FileDescriptorDataSource(descriptor.fileDescriptor, 0L, C.LENGTH_UNSET.toLong())
            }.createMediaSource(MediaItem.fromUri(VideoConstants.LOCAL_ITEM))
            player.setMediaSource(source)
            player.prepare()
            prepared = true
        } finally {
            if (!prepared) player.release()
        }
    }

    override val decoderFailed: Boolean
        get() = when (player.playerError?.errorCode) {
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODING_FAILED -> true
            else -> false
        }

    override fun attach(view: TextureView) {
        if (!released) player.setVideoTextureView(view)
    }

    override fun detach(view: TextureView) {
        if (!released) player.clearVideoTextureView(view)
    }

    override fun snapshot(previous: LibraryVideoState): LibraryVideoState {
        val ended = player.playbackState == Player.STATE_ENDED
        val ready = ended || player.playbackState == Player.STATE_READY
        val failure = when {
            player.playerError != null -> classify(checkNotNull(player.playerError).errorCode)
            ready && !player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO) -> LibraryVideoFailure.UNSUPPORTED
            else -> null
        }
        val duration = player.duration.takeIf { it > 0 }
        return previous.copy(
            loading = !ready && previous.loading && failure == null,
            playing = player.playWhenReady && !ended && failure == null,
            ended = ended,
            positionMs = if (ended && duration != null) duration else player.currentPosition.coerceAtLeast(0),
            durationMs = duration,
            seekable = duration != null && player.isCurrentMediaItemSeekable,
            aspectRatio = displayRatio(),
            failure = failure,
        )
    }

    private fun displayRatio(): Float? {
        val size = player.videoSize
        if (size.width <= 0 || size.height <= 0) return null
        return (size.width * size.pixelWidthHeightRatio / size.height).takeIf { it.isFinite() && it > 0 }
    }

    override fun toggle() {
        when {
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(0)
                player.play()
            }

            player.playWhenReady -> player.pause()

            else -> player.play()
        }
    }

    override fun pause() = player.pause()

    override fun seek(positionMs: Long) {
        if (player.isCurrentMediaItemSeekable && player.duration > 0) {
            if (player.playbackState == Player.STATE_ENDED) player.pause()
            player.seekTo(positionMs.coerceIn(0, player.duration))
        }
    }

    override fun close() {
        if (released) return
        released = true
        player.release()
    }

    private fun classify(code: Int): LibraryVideoFailure = when (code) {
        PlaybackException.ERROR_CODE_PERMISSION_DENIED,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        -> LibraryVideoFailure.ACCESS

        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> LibraryVideoFailure.MISSING

        PlaybackException.ERROR_CODE_NOT_SUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        -> LibraryVideoFailure.UNSUPPORTED

        else -> LibraryVideoFailure.PLAYBACK
    }
}
