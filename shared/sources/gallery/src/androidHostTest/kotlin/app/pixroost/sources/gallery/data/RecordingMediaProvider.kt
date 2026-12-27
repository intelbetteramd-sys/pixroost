package app.pixroost.sources.gallery.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore

internal open class RecordingMediaProvider : ContentProvider() {
    val queries = mutableListOf<Pair<String?, List<String>?>>()
    val cursors = mutableListOf<Cursor>()
    var returnNull = false
    var denied = false
    var generation = 5L
    var mimeType: String? = null
    var rowCount = 1
    var truncateAfter: Int? = null
    var onMove: (Int) -> Unit = {}
    val positions = mutableListOf<Int>()

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        if (denied) throw SecurityException()
        queries.add(selection to selectionArgs?.toList())
        if (returnNull) return null
        val columns = requireNotNull(projection)
        return object : MatrixCursor(columns) {
            override fun onMove(oldPosition: Int, newPosition: Int): Boolean {
                positions.add(newPosition)
                onMove(newPosition)
                return (truncateAfter == null || newPosition < requireNotNull(truncateAfter)) &&
                    super.onMove(oldPosition, newPosition)
            }
        }.apply {
            repeat(rowCount) { row ->
                addRow(
                    columns.map { column ->
                        when (column) {
                            MediaStore.MediaColumns._ID -> 42L + row
                            MediaStore.MediaColumns.GENERATION_MODIFIED -> generation
                            MediaStore.MediaColumns.MIME_TYPE -> mimeType
                            else -> null
                        }
                    },
                )
            }
            cursors.add(this)
        }
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri = error("Read-only fixture")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        error("Read-only fixture")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        error("Read-only fixture")
}
