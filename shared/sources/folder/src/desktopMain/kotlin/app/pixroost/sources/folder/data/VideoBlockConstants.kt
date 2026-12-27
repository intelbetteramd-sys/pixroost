package app.pixroost.sources.folder.data

internal object VideoBlockConstants {
    const val BYTES = 1024 * 1024
    const val DIGEST_BYTES = 32

    // Bound the digest table to 8 MiB even for very large sparse inputs.
    const val MAX_BYTES = 256L * 1024 * 1024 * 1024
}
