package app.pixroost.android

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import app.pixroost.android.library.AndroidLibraryConstants
import app.pixroost.android.library.AndroidLibraryFeed
import app.pixroost.android.library.AndroidLibraryFeedActions
import app.pixroost.android.library.AndroidLibraryViewModel
import app.pixroost.android.library.GalleryOriginalPermission
import app.pixroost.android.library.GalleryPermissions
import app.pixroost.app.ui.PixroostRoot
import app.pixroost.core.result.AppResult
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.appCatching
import app.pixroost.feature.library.ui.closeIfOpen

class MainActivity : ComponentActivity() {
    private val library by viewModels<AndroidLibraryViewModel>()
    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        getSharedPreferences(AndroidLibraryConstants.PERMISSIONS_PREFERENCES, MODE_PRIVATE).edit()
            .putBoolean(AndroidLibraryConstants.PERMISSIONS_REQUESTED, true)
            .apply()
        library.onPermissionResult()
    }
    private val originalPermissionRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        getSharedPreferences(AndroidLibraryConstants.PERMISSIONS_PREFERENCES, MODE_PRIVATE).edit()
            .putBoolean(AndroidLibraryConstants.ORIGINAL_PERMISSION_REQUESTED, true).apply()
        library.onOriginalPermissionResult()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val photo = library.runtime?.photo?.state?.collectAsState()
            val video = library.video?.state?.collectAsState()
            PixroostRoot(
                feedImmersive = photo?.value?.selectedItem != null || video?.value?.selectedItem != null,
                feedContent = {
                    AndroidLibraryFeed(library, ::connectGallery, ::openGallerySettings, ::readOriginal)
                },
                feedActions = { AndroidLibraryFeedActions(library, ::connectGallery, ::openGallerySettings) },
                feedEscape = {
                    when {
                        library.runtime?.details?.closeIfOpen() == true -> true

                        library.video?.state?.value?.selectedItem != null -> {
                            library.video?.close()
                            true
                        }

                        else -> library.runtime?.photo?.closeIfOpen() == true
                    }
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        library.onResume()
    }

    override fun onPause() {
        library.onPause()
        super.onPause()
    }

    private fun connectGallery() {
        val requested = GalleryPermissions.requested()
        val asked = getSharedPreferences(AndroidLibraryConstants.PERMISSIONS_PREFERENCES, MODE_PRIVATE)
            .getBoolean(AndroidLibraryConstants.PERMISSIONS_REQUESTED, false)
        when {
            GalleryPermissions.isLimited(this) -> launchGalleryPermissionRequest(requested)
            GalleryPermissions.canRead(this) -> library.connect()
            asked && requested.none { shouldShowRequestPermissionRationale(it) } -> openGallerySettings()
            else -> launchGalleryPermissionRequest(requested)
        }
    }

    private fun readOriginal() {
        if (GalleryOriginalPermission.granted(this)) {
            library.onOriginalPermissionResult()
            return
        }
        val asked = getSharedPreferences(AndroidLibraryConstants.PERMISSIONS_PREFERENCES, MODE_PRIVATE)
            .getBoolean(AndroidLibraryConstants.ORIGINAL_PERMISSION_REQUESTED, false)
        if (asked && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_MEDIA_LOCATION)) {
            openGallerySettings()
            return
        }
        val result = appCatching({ PermissionDeniedError() }) {
            originalPermissionRequest.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
        }
        if (result is AppResult.Failure) library.reportPermissionError(result.error)
    }

    private fun launchGalleryPermissionRequest(requested: Array<String>) {
        val result = appCatching({ PermissionDeniedError() }) { permissionRequest.launch(requested) }
        if (result is AppResult.Failure) library.reportPermissionError(result.error)
    }

    private fun openGallerySettings() {
        val result = appCatching({ StorageError() }) {
            val packageUri = Uri.fromParts("package", packageName, null)
            val target = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
            startActivity(target)
            library.openPermissionSettings()
        }
        if (result is AppResult.Failure) library.reportPermissionError(result.error)
    }
}
