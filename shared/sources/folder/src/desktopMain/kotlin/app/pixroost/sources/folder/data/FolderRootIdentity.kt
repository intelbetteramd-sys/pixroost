package app.pixroost.sources.folder.data

/** Attached root state. The source mutex serializes verification and attachment with its checkpoints. */
internal class FolderRootIdentity(expectedIdentity: String?) {
    @Volatile
    var value: String? = expectedIdentity
        private set

    fun verify(identity: String?) {
        check(value == null || value == identity) { "The configured folder identity changed" }
    }

    fun attach(identity: String?) {
        verify(identity)
        value = identity
    }
}
