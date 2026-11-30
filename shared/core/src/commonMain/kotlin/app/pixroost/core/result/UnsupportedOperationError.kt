package app.pixroost.core.result

/** The service does not implement the requested optional capability. */
data class UnsupportedOperationError(override val cause: Throwable? = null) : AppError {
    override fun toString(): String = "UnsupportedOperationError"
}
