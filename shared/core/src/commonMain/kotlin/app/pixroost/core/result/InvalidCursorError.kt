package app.pixroost.core.result

/** A synchronization checkpoint is expired, unknown or belongs to a different source. Restart a full scan. */
data class InvalidCursorError(override val cause: Throwable? = null) : AppError {
    override fun toString(): String = "InvalidCursorError"
}
