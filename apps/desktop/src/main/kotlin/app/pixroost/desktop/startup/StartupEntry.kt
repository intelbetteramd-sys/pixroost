package app.pixroost.desktop.startup

/** Current user's Pixroost entry only. Null means absent. */
internal interface StartupEntry {
    var command: String?
}
