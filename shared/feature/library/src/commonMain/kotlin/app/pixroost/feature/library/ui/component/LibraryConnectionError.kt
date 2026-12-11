package app.pixroost.feature.library.ui.component

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.pixroost.core.result.AppError
import app.pixroost.core.result.NetworkError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.UnauthorizedError
import app.pixroost.designsystem.theme.PixroostTokens
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_connection_error
import app.pixroost.feature.library.resources.feed_network_error
import app.pixroost.feature.library.resources.feed_permission_error
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibraryConnectionError(error: AppError) {
    val message = when (error) {
        is NetworkError -> Res.string.feed_network_error
        is PermissionDeniedError, is UnauthorizedError -> Res.string.feed_permission_error
        else -> Res.string.feed_connection_error
    }
    Text(stringResource(message), style = PixroostTokens.typography.body, color = PixroostTokens.colors.text)
}
