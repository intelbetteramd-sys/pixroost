package app.pixroost.android.library

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pixroost.app.ui.firstrun.FirstRunStep
import app.pixroost.app.ui.firstrun.PartialGalleryAccess

/** Persist navigation only. Permission decisions always come from Android. */
internal class GalleryFirstRun(private val preferences: SharedPreferences, private val connect: () -> Unit) {
    private val returningUser = !preferences.contains(AndroidLibraryConstants.FIRST_RUN_STARTED) &&
        preferences.getBoolean(AndroidLibraryConstants.PERMISSIONS_REQUESTED, false)

    var step by mutableStateOf(
        when {
            preferences.getBoolean(AndroidLibraryConstants.FIRST_RUN_FINISHED, false) || returningUser -> null
            preferences.getBoolean(AndroidLibraryConstants.FIRST_RUN_STARTED, false) -> FirstRunStep.Access
            else -> FirstRunStep.Welcome
        },
    )
        private set
    var partial by mutableStateOf(PartialGalleryAccess.Selected)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf(false)
        private set

    fun refresh(readable: Boolean, limited: PartialGalleryAccess?, canAsk: Boolean) {
        if (step == null) return
        busy = false
        val asked = preferences.getBoolean(AndroidLibraryConstants.PERMISSIONS_REQUESTED, false)
        when {
            limited != null -> {
                partial = limited
                preferences.edit().putBoolean(AndroidLibraryConstants.FIRST_RUN_STARTED, true).apply()
                step = FirstRunStep.Limited
            }

            readable -> finish(connectGallery = true)

            asked -> step = if (canAsk) FirstRunStep.Denied else FirstRunStep.Settings

            step != FirstRunStep.Welcome -> step = FirstRunStep.Access
        }
    }

    fun primary(request: () -> Unit, settings: () -> Unit) {
        if (busy) return
        error = false
        when (step) {
            FirstRunStep.Welcome -> {
                preferences.edit().putBoolean(AndroidLibraryConstants.FIRST_RUN_STARTED, true).apply()
                step = FirstRunStep.Access
            }

            FirstRunStep.Access, FirstRunStep.Denied -> launch(request)

            FirstRunStep.Settings -> launch(settings)

            FirstRunStep.Limited -> finish(connectGallery = true)

            null -> Unit
        }
    }

    fun secondary(settings: () -> Unit) {
        if (busy) return
        when (step) {
            FirstRunStep.Limited -> launch(settings)
            FirstRunStep.Welcome, null -> Unit
            else -> finish(connectGallery = false)
        }
    }

    fun back() {
        if (busy) return
        error = false
        when (step) {
            FirstRunStep.Access -> {
                preferences.edit().putBoolean(AndroidLibraryConstants.FIRST_RUN_STARTED, false).apply()
                step = FirstRunStep.Welcome
            }

            FirstRunStep.Denied, FirstRunStep.Settings -> finish(connectGallery = false)

            FirstRunStep.Limited -> finish(connectGallery = true)

            else -> Unit
        }
    }

    fun failed() {
        busy = false
        error = true
    }

    private fun launch(action: () -> Unit) {
        busy = true
        error = false
        action()
    }

    private fun finish(connectGallery: Boolean) {
        if (connectGallery) connect()
        preferences.edit().putBoolean(AndroidLibraryConstants.FIRST_RUN_FINISHED, true).apply()
        step = null
    }
}
