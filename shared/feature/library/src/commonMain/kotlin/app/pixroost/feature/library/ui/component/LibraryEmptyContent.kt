package app.pixroost.feature.library.ui.component

import app.pixroost.core.result.AppError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.UnauthorizedError
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_both_unavailable
import app.pixroost.feature.library.resources.feed_empty_connected
import app.pixroost.feature.library.resources.feed_empty_filter
import app.pixroost.feature.library.resources.feed_empty_filter_title
import app.pixroost.feature.library.resources.feed_empty_sources
import app.pixroost.feature.library.resources.feed_empty_title
import app.pixroost.feature.library.resources.feed_no_access
import app.pixroost.feature.library.resources.feed_no_photos_title
import app.pixroost.feature.library.resources.feed_read_error
import app.pixroost.feature.library.resources.feed_read_error_title
import app.pixroost.feature.library.resources.feed_restart_after_error
import app.pixroost.feature.library.resources.feed_source_unavailable
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryFilter
import org.jetbrains.compose.resources.StringResource

internal object LibraryEmptyContent {
    enum class Action { Connect, Reset, Retry, Refresh }

    data class Content(
        val title: StringResource,
        val body: StringResource,
        val action: Action,
        val camera: Boolean = false,
        val retryRead: Boolean = false,
    ) {
        fun message(canRetry: Boolean): StringResource =
            if (action == Action.Retry && !canRetry) Res.string.feed_restart_after_error else body
    }

    fun resolve(state: LibraryFeedState, connectionError: AppError?): Content = when {
        connectionError is PermissionDeniedError || connectionError is UnauthorizedError ->
            Content(
                Res.string.feed_empty_title,
                Res.string.feed_no_access,
                Action.Connect,
                retryRead = state.error != null,
            )

        connectionError != null && state.error != null ->
            Content(
                Res.string.feed_read_error_title,
                Res.string.feed_both_unavailable,
                Action.Refresh,
                retryRead = true,
            )

        connectionError != null ->
            Content(Res.string.feed_read_error_title, Res.string.feed_source_unavailable, Action.Refresh)

        state.error is PermissionDeniedError || state.error is UnauthorizedError ->
            Content(Res.string.feed_empty_title, Res.string.feed_no_access, Action.Connect)

        state.error != null ->
            Content(Res.string.feed_read_error_title, Res.string.feed_read_error, Action.Retry)

        state.filter != LibraryFilter.All ->
            Content(Res.string.feed_empty_filter_title, Res.string.feed_empty_filter, Action.Reset)

        state.sources.isEmpty() ->
            Content(Res.string.feed_empty_title, Res.string.feed_empty_sources, Action.Connect)

        else ->
            Content(Res.string.feed_no_photos_title, Res.string.feed_empty_connected, Action.Refresh, camera = true)
    }
}
