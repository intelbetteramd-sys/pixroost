package app.pixroost.android.library

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore

internal class GalleryPhotoProvider : ContentProvider() {
    var generation = 5L

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val columns = requireNotNull(projection)
        return MatrixCursor(columns).apply {
            if ("images" in uri.pathSegments) {
                addRow(
                    columns.map { column ->
                        when (column) {
                            MediaStore.MediaColumns._ID -> 42L
                            MediaStore.MediaColumns.GENERATION_MODIFIED -> generation
                            MediaStore.MediaColumns.SIZE -> 1024L
                            MediaStore.MediaColumns.DISPLAY_NAME -> "gallery.jpg"
                            MediaStore.MediaColumns.MIME_TYPE -> "image/jpeg"
                            else -> null
                        }
                    },
                )
            }
        }
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri = error("Read only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = error("Read only")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        error("Read only")
}
