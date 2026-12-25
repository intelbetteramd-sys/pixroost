package app.pixroost.android.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pixroost.android.PixroostApplication
import app.pixroost.core.result.AppError
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class AndroidLibraryViewModel(private val application: Application, storage: Lazy<AndroidLibraryStorage>) :
    AndroidViewModel(application) {
    constructor(application: Application) : this(application, (application as PixroostApplication).libraryStorage)

    val runtime = appCatching({ StorageError() }) { AndroidLibraryRuntime(storage.value, viewModelScope) }.getOrNull()
    private val observer = runtime?.let {
        GalleryMediaObserver(application.contentResolver, storage.value::requestRefresh)
    }
    private val permissionState = MutableStateFlow(GalleryPermissionState())
    val permission = permissionState.asStateFlow()
    private var connectAfterSettings = false

    fun onResume() {
        if (!updatePermission()) return
        if (connectAfterSettings) {
            connectAfterSettings = false
            runtime?.connect()
        } else {
            runtime?.requestRefresh()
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
            runtime?.connect()
        }
    }

    fun reportPermissionError(error: AppError) {
        permissionState.update { it.copy(error = error) }
    }

    fun requestRefresh() {
        permissionState.update { it.copy(error = null) }
        runtime?.requestRefresh()
    }

    fun connect() {
        permissionState.update { it.copy(error = null) }
        runtime?.connect()
    }

    fun openPermissionSettings() {
        connectAfterSettings = true
    }

    override fun onCleared() {
        try {
            observer?.unregister()
        } finally {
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
                error = null,
                previewEpoch = it.previewEpoch + 1,
            )
        }
        val result = if (granted) observer?.register() else observer?.unregister()
        if (result is AppResult.Failure) reportPermissionError(result.error)
        return granted
    }
}
