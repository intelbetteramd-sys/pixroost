package app.pixroost.sources.gallery.data

import android.database.Cursor
import kotlinx.coroutines.ensureActive
import java.io.IOException
import kotlin.coroutines.CoroutineContext

/** False from moveToNext may also indicate a failed cursor window, so EOF alone is not completeness. */
internal object MediaStoreRows {
    fun <T> read(cursor: Cursor, context: CoroutineContext, map: (Cursor) -> T): List<T> {
        val expected = cursor.count
        val rows = buildList {
            while (true) {
                context.ensureActive()
                if (!cursor.moveToNext()) break
                context.ensureActive()
                add(map(cursor))
            }
        }
        if (rows.size != expected || cursor.count != expected) throw IOException()
        return rows
    }
}
