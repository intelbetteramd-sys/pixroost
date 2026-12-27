package app.pixroost.sources.gallery.data

import android.content.Intent
import android.content.res.AssetFileDescriptor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.File

internal class VideoMediaProvider(private val file: File) : RecordingMediaProvider() {
    val descriptors = mutableListOf<ParcelFileDescriptor>()
    var onOriginal: () -> Unit = {}

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle = Bundle().apply {
        when (method) {
            "get_version" -> putString(Intent.EXTRA_TEXT, "v1")
            "get_generation" -> putLong(Intent.EXTRA_INDEX, generation)
            else -> error("Unexpected MediaStore call")
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        check(mode == "r" && MediaStore.getRequireOriginal(uri))
        check(uri.buildUpon().clearQuery().build() == Uri.parse("content://media/external_primary/video/media/42"))
        return descriptor()
    }

    override fun openTypedAssetFile(
        uri: Uri,
        mimeTypeFilter: String,
        opts: Bundle?,
        signal: CancellationSignal?,
    ): AssetFileDescriptor? {
        check(opts?.getBoolean(MediaStore.EXTRA_ACCEPT_ORIGINAL_MEDIA_FORMAT) == true)
        check(MediaStore.getRequireOriginal(uri))
        check(uri.buildUpon().clearQuery().build() == Uri.parse("content://media/external_primary/video/media/42"))
        onOriginal()
        return AssetFileDescriptor(descriptor(), 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    private fun descriptor(): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).also { descriptors += it }
}
