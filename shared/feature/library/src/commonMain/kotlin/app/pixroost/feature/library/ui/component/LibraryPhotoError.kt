package app.pixroost.feature.library.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.pixroost.core.result.AppError
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.UnauthorizedError
import app.pixroost.core.result.UnsupportedOperationError
import app.pixroost.designsystem.theme.PixroostSpacing
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.designsystem.ui.component.TonalButton
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_retry
import app.pixroost.feature.library.resources.photo_access
import app.pixroost.feature.library.resources.photo_error
import app.pixroost.feature.library.resources.photo_grant
import app.pixroost.feature.library.resources.photo_location
import app.pixroost.feature.library.resources.photo_missing
import app.pixroost.feature.library.resources.photo_unsupported
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryPhotoError(error: AppError, needsOriginalPermission: Boolean, onRetry: () -> Unit) {
    val message = when {
        needsOriginalPermission -> Res.string.photo_location
        error is PermissionDeniedError || error is UnauthorizedError -> Res.string.photo_access
        error is NotFoundError -> Res.string.photo_missing
        error is UnsupportedOperationError -> Res.string.photo_unsupported
        else -> Res.string.photo_error
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space12),
    ) {
        Text(stringResource(message), style = PixroostTokens.typography.body, color = PixroostTokens.colors.text)
        if (error !is UnsupportedOperationError || needsOriginalPermission) {
            TonalButton(
                stringResource(if (needsOriginalPermission) Res.string.photo_grant else Res.string.feed_retry),
                onRetry,
            )
        }
    }
}
