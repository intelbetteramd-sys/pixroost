package app.pixroost.desktop

internal object DesktopConstants {
    /** JVM system property with the minimum log level, "debug" or "info". Unset means info. */
    const val LOG_LEVEL_PROPERTY: String = "pixroost.log.level"
    const val PROFILE_LOCK_FILE = "library.lock"
    const val PREVIEW_CACHE_DIRECTORY = "library-previews"
    const val WATCH_REGISTRATION_TIMEOUT_MILLIS = 10_000L
    const val REFRESH_DEBOUNCE_MILLIS = 300L
}
