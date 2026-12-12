package app.pixroost.feature.library.data

import app.pixroost.core.result.AppError

internal class OriginalPhotoFailure(val error: AppError) : Exception()
