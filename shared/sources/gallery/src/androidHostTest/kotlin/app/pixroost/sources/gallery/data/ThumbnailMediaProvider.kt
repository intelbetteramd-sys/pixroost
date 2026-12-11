package app.pixroost.sources.gallery.data

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.graphics.Point
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import java.io.File

internal class ThumbnailMediaProvider(private val file: File) : ContentProvider() {
    val descriptors = mutableListOf<ParcelFileDescriptor>()
    val typedSizes = mutableListOf<Point>()
    var fileRequests = 0
        private set
    var lastSignal: CancellationSignal? = null
        private set
    var onOpen: (ParcelFileDescriptor) -> Unit = {}

    override fun onCreate(): Boolean = true

    override fun openTypedAssetFile(
        uri: Uri,
        mimeTypeFilter: String,
        opts: Bundle?,
        signal: CancellationSignal?,
    ): AssetFileDescriptor {
        @Suppress("DEPRECATION") // The test also runs on API 29, before typed Bundle accessors.
        val size = opts?.getParcelable<Point>(ContentResolver.EXTRA_SIZE)
        lastSignal = signal
        val descriptor = if (size == null) {
            openFile(uri, "r")
        } else {
            typedSizes += size
            openDescriptor()
        }
        return AssetFileDescriptor(descriptor, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        fileRequests++
        return openDescriptor()
    }

    private fun openDescriptor(): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).also {
            descriptors += it
            onOpen(it)
        }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = error("Thumbnail fixture does not query metadata")

    override fun getType(uri: Uri): String = "image/png"

    override fun insert(uri: Uri, values: ContentValues?): Uri = error("Read-only fixture")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        error("Read-only fixture")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        error("Read-only fixture")
}
