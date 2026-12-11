package app.pixroost.sources.folder.data

import app.pixroost.core.result.AppError
import app.pixroost.core.result.InvalidCursorError
import app.pixroost.core.result.NotFoundError
import app.pixroost.core.result.PermissionDeniedError
import app.pixroost.core.result.StorageError
import app.pixroost.core.result.UnsupportedOperationError
import java.nio.file.AccessDeniedException
import java.nio.file.DirectoryIteratorException
import java.nio.file.NoSuchFileException
import kotlin.coroutines.cancellation.CancellationException

internal object FolderErrors {
    fun map(error: Exception): AppError = when (error) {
        is CancellationException -> throw error
        is InvalidFolderCursorException -> InvalidCursorError()
        is DirectoryIteratorException -> error.cause?.let(::map) ?: StorageError()
        is NoSuchFileException -> NotFoundError()
        is UnsupportedOperationException -> UnsupportedOperationError()
        is AccessDeniedException, is SecurityException -> PermissionDeniedError()
        else -> StorageError()
    }
}
