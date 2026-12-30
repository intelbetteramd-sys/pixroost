package app.pixroost.desktop.startup

import app.pixroost.core.dispatchers.DefaultDispatcherProvider
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.getOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

/** First-run intent belongs to this user profile. The OS remains authoritative after setup. */
internal class DesktopStartup(
    profile: Path,
    executable: Path?,
    private val entry: StartupEntry,
    val packaged: Boolean = false,
) {
    enum class Result { Enabled, Disabled, AlreadyHandled, Conflict, Unavailable, Failed }

    private val handled = profile.resolve(StartupConstants.HANDLED)
    private val command = executable?.takeIf { !packaged && it.isAbsolute && '"' !in it.toString() }
        ?.let { "\"$it\" " + StartupConstants.ARGUMENT }
        ?.takeIf { it.length <= StartupConstants.MAX_COMMAND }
    val available get() = command != null
    private val mutex = Mutex()

    /** Called only by the explicit confirmation of the checkbox on W-Done (#194). */
    suspend fun finishFirstRun(enabled: Boolean): Result = update(enabled, firstRun = true)

    suspend fun disable(): Result = update(enabled = false, firstRun = false)

    /** Called before Compose starts. A normal invocation does not even read the registry. */
    fun startInTray(args: Array<String>): Boolean = available && args.singleOrNull() == StartupConstants.ARGUMENT &&
        appCatching { Files.isRegularFile(handled, NOFOLLOW_LINKS) && entry.command == command }.getOrNull() == true

    private suspend fun update(enabled: Boolean, firstRun: Boolean): Result =
        withContext(DefaultDispatcherProvider.io) {
            mutex.withLock {
                val value = command ?: return@withLock Result.Unavailable
                appCatching {
                    if (firstRun && !claim()) Result.AlreadyHandled else applyChoice(value, enabled)
                }.getOrNull() ?: Result.Failed
            }
        }

    /** Claim before changing Windows. Never silently retry a write after a crash or an OS opt-out. */
    private fun claim(): Boolean = try {
        Files.createFile(handled)
        true
    } catch (_: FileAlreadyExistsException) {
        check(Files.isRegularFile(handled, NOFOLLOW_LINKS))
        false
    }

    private fun applyChoice(value: String, enabled: Boolean): Result {
        val current = entry.command
        if (current != null && current != value) return Result.Conflict
        val desired = value.takeIf { enabled }
        if (desired != current) entry.command = desired
        check(entry.command == desired)
        return if (enabled) Result.Enabled else Result.Disabled
    }
}
