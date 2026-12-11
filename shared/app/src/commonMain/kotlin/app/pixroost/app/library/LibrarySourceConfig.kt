package app.pixroost.app.library

/** Private device configuration. Paths and volume identities must never become log messages. */
data class LibrarySourceConfig(
    val path: String? = null,
    val rootIdentity: String? = null,
    val knownVolumes: Set<String> = emptySet(),
) {
    override fun toString(): String = "LibrarySourceConfig(volumeCount=${knownVolumes.size})"
}
