package app.pixroost.android.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class AndroidLibraryViewModel(private val application: Application) : AndroidViewModel(application) {
    val runtime = appCatching({ StorageError() }) { AndroidLibraryRuntime(application) }.getOrNull()
    private val observer = runtime?.let { GalleryMediaObserver(application.contentResolver, it::requestRefresh) }
    private val permissionState = MutableStateFlow(GalleryPermissionState())
    val permission = permissionState.asStateFlow()
    private var connectAfterSettings = false

    init {
        runtime?.start()
    }

    fun onResume() {
        if (updatePermission()) {
            registerObserver()
            if (connectAfterSettings) {
                connectAfterSettings = false
                runtime?.connect()
            } else {
                runtime?.requestRefresh()
            }
        } else {
            val result = observer?.unregister()
            if (result is AppResult.Failure) runtime?.connections?.reportError(result.error)
        }
    }

    fun onPause() {
        runtime?.photo?.pause()
        permissionState.update { it.copy(canShowPreviews = false) }
    }

    fun onOriginalPermissionResult() {
        updatePermission()
    }

    fun onPermissionResult() {
        if (updatePermission(deniedByUser = true)) {
            registerObserver()
            runtime?.connect()
        } else {
            runtime?.connections?.reportError(PermissionDeniedError())
        }
    }

    fun connect() {
        runtime?.connect()
    }

    fun openPermissionSettings() {
        connectAfterSettings = true
    }

    override fun onCleared() {
        try {
            observer?.unregister()
        } finally {
            runtime?.close()
            super.onCleared()
        }
    }

    private fun updatePermission(deniedByUser: Boolean = false): Boolean {
        val granted = GalleryPermissions.canRead(application)
        permissionState.update {
            it.copy(
                canShowPreviews = granted,
                hasReadAccess = granted,
                isLimited = GalleryPermissions.isLimited(application),
                deniedByUser = !granted && (deniedByUser || it.deniedByUser || it.hasReadAccess),
                previewEpoch = it.previewEpoch + 1,
            )
        }
        return granted
    }

    private fun registerObserver() {
        val result = observer?.register()
        if (result is AppResult.Failure) runtime?.connections?.reportError(result.error)
    }
}
