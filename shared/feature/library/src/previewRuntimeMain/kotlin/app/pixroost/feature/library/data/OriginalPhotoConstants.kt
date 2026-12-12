package app.pixroost.feature.library.data

internal object OriginalPhotoConstants {
    const val MAX_SIDE_PX = 2048
    const val MAX_PIXELS = MAX_SIDE_PX * MAX_SIDE_PX
    const val MAX_ENCODED_BYTES = 64L * 1024 * 1024
    const val EOF_PROBE_BYTES = 1L
    const val DRAIN_CHUNK_BYTES = 8L * 1024
    const val MAX_ANDROID_HEADER_BYTES = 4 * 1024 * 1024
    const val MAX_DECODED_PNG_BYTES = MAX_PIXELS * 4 + 1024 * 1024
    private const val MAX_SOURCE_SIDE_PX = 16_384
    private const val MAX_SOURCE_PIXELS = 64L * 1024 * 1024

    fun validateSourceDimensions(width: Int, height: Int) {
        check(width > 0 && height > 0) { "Invalid image dimensions" }
        if (maxOf(width, height) > MAX_SOURCE_SIDE_PX || width.toLong() * height > MAX_SOURCE_PIXELS) {
            throw UnsupportedOperationException("Original image dimensions exceed the decoder limits")
        }
    }

    fun validateOutputDimensions(width: Int, height: Int) {
        check(width in 1..MAX_SIDE_PX && height in 1..MAX_SIDE_PX && width.toLong() * height <= MAX_PIXELS) {
            "Image decoder exceeded the output limits"
        }
    }
}
