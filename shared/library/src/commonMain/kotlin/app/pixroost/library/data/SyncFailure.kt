package app.pixroost.library.data

import app.pixroost.core.result.AppError

/** Stops collection immediately when a provider or the index rejects a cycle. */
internal class SyncFailure(val error: AppError) : RuntimeException()
