package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_item_count
import app.pixroost.feature.library.resources.feed_photos
import app.pixroost.feature.library.resources.feed_videos
import org.jetbrains.compose.resources.pluralStringResource

internal object LibraryCountText {
    @Composable
    fun items(count: Long): String = pluralStringResource(Res.plurals.feed_item_count, quantity(count), count)

    @Composable
    fun media(total: Long, videos: Long?): String {
        if (videos == null) return items(total)
        val photos = (total - videos).coerceAtLeast(0)
        val photoText = pluralStringResource(Res.plurals.feed_photos, quantity(photos), photos)
        val videoText = pluralStringResource(Res.plurals.feed_videos, quantity(videos), videos)
        return listOfNotNull(photoText.takeIf { photos > 0 }, videoText.takeIf { videos > 0 }).joinToString()
    }

    private fun quantity(count: Long): Int =
        if (count > Int.MAX_VALUE) PLURAL_PERIOD + (count % PLURAL_PERIOD).toInt() else count.toInt()

    private const val PLURAL_PERIOD = 100
}
