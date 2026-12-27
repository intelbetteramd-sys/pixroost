package app.pixroost.sources.gallery.data

import android.content.Context
import android.provider.MediaStore
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** Supply mounted volumes only. Metadata queries and both descriptor requests go through ContentResolver. */
@Suppress("UnusedParameter", "UtilityClassWithPublicConstructor") // Exact Robolectric shadow signatures.
@Implements(MediaStore::class)
internal class GalleryVolumesShadow {
    companion object {
        @JvmStatic
        @Implementation
        fun getExternalVolumeNames(context: Context): Set<String> = setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        @JvmStatic
        @Implementation
        fun getRecentExternalVolumeNames(context: Context): Set<String> = emptySet()
    }
}
