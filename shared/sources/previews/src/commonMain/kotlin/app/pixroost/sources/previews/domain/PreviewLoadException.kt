package app.pixroost.sources.previews.domain

import app.pixroost.core.result.AppError

/** A preview request failed with a source or access error. */
class PreviewLoadException(val error: AppError) : Exception(error::class.simpleName)
