package app.pixroost.android.library.video

import android.os.ParcelFileDescriptor
import app.pixroost.core.result.appCatching

/** Media3 borrows the descriptor. Release its threads before closing the original handle. */
internal class VideoLease(val engine: VideoEngine, private val descriptor: ParcelFileDescriptor) : AutoCloseable {
    override fun close() {
        try {
            engine.close()
        } finally {
            appCatching { descriptor.close() }
        }
    }
}
