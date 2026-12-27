package app.pixroost.library.domain

internal object LibraryConstants {
    const val MAX_PAGE_SIZE = 200
    const val MAX_CACHED_DAYS = MAX_PAGE_SIZE * 3
    const val WRITE_BATCH_SIZE = 200
    const val SHA256_HEX_LENGTH = 64
    const val MD5_HEX_LENGTH = 32
}
