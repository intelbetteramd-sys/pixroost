package app.pixroost.sources.previews.data

import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult

internal fun ImageResult.withRequest(request: ImageRequest): ImageResult = when (this) {
    is SuccessResult -> copy(request = request)
    is ErrorResult -> copy(request = request)
}
