package app.pixroost.feature.library.ui

import app.pixroost.core.result.AppResult
import app.pixroost.core.result.appCatching
import app.pixroost.core.result.errorOrNull
import app.pixroost.feature.library.data.LibraryFeedDataSource
import app.pixroost.feature.library.ui.model.LibraryFeedAnchor
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.feature.library.ui.model.LibraryGridDensity
import app.pixroost.library.domain.model.LibraryCursor
import app.pixroost.library.domain.model.LibraryFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** The caller owns [scope]. Cancel it when permanently disposing of this feed. */
class LibraryFeedController(
    private val data: LibraryFeedDataSource,
    private val scope: CoroutineScope,
    private val timeZone: TimeZone,
    private val clock: Clock = Clock.System,
) {
    private val mutableState = MutableStateFlow(LibraryFeedState())
    val state: StateFlow<LibraryFeedState> = mutableState.asStateFlow()

    private val mutex = Mutex()
    private var generation = 0L
    private var work: Job? = null
    private var cursor: LibraryCursor? = null
    private var window = LibraryFeedWindow()
    private var failed: LibraryFeedLoad? = null
    private var refreshPending = false
    private var observing = true

    internal val photos = LibraryFeedPhotos(data) { item ->
        submit {
            val current = state.value
            val loaded = current.groups.any { group -> group.items.any { it.assetId == item.assetId } }
            val cursor = LibraryCursor(item.takenAt, item.assetId)
            val target = LibraryFeedWindow(LibraryFeedWindow.Start.AtAsset(cursor))
            when {
                !loaded || current.loading -> LibraryFeedLoad.Refresh(current.filter, target, resetPosition = true)
                failed != null -> LibraryFeedLoad.Refresh(current.filter, window)
                else -> null
            }
        }
    }

    init {
        observe()
    }

    private fun observe() {
        scope.launch {
            val result = appCatching {
                data.observeInvalidation().collect { mutex.withLock { invalidate() } }
            }
            result.errorOrNull()?.let { error ->
                mutex.withLock {
                    generation++
                    work?.cancel()
                    work = null
                    failed = null
                    observing = false
                    mutableState.value = state.value.copy(loading = false, error = error)
                }
            }
        }
    }

    fun selectFilter(filter: LibraryFilter) = submit {
        LibraryFeedLoad.Refresh(filter, LibraryFeedWindow(), resetPosition = true)
            .takeIf { filter != state.value.filter || window.start is LibraryFeedWindow.Start.AtAsset }
    }

    fun jumpToMonth(monthStart: LocalDate?) = submit { LibraryFeedLoad.Seek(monthStart) }

    fun updateViewport(anchor: LibraryFeedAnchor?) {
        scope.launch { mutex.withLock { mutableState.value = state.value.copy(anchor = anchor) } }
    }

    fun selectDensity(columns: Int) {
        require(LibraryGridDensity.entries.any { it.columns == columns }) { "Unsupported grid density" }
        scope.launch { mutex.withLock { mutableState.value = state.value.copy(selectedColumns = columns) } }
    }

    fun loadMore() = submit {
        cursor?.takeIf { !state.value.loading && state.value.error == null }?.let { LibraryFeedLoad.Append(it) }
    }

    fun retry() = submit {
        if (observing) {
            failed
        } else {
            observing = true
            observe()
            null
        }
    }

    private fun submit(load: () -> LibraryFeedLoad?) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { mutex.withLock { load()?.let(::start) } }
    }

    private fun invalidate() {
        if (work != null || failed != null) {
            refreshPending = true
        } else {
            refreshPending = false
            start(LibraryFeedLoad.Refresh(state.value.filter, window))
        }
    }

    private fun start(load: LibraryFeedLoad) {
        val token = ++generation
        work?.cancel()
        failed = null
        val current = state.value
        val filter = (load as? LibraryFeedLoad.Refresh)?.filter ?: current.filter
        val base = if (filter == current.filter) {
            current
        } else {
            current.copy(
                groups = emptyList(),
                timeline = emptyList(),
                filter = filter,
                canReturnToLatest = false,
                hasMore = false,
            )
        }
        val reset = load is LibraryFeedLoad.Seek || (load is LibraryFeedLoad.Refresh && load.resetPosition)
        mutableState.value = base.copy(loading = true, error = null, anchor = if (reset) null else base.anchor)
        work = scope.launch {
            val result = appCatching { load.read(data, timeZone, base, window) { state.value.anchor } }
            mutex.withLock {
                if (generation == token) finish(load, result)
            }
        }
    }

    private fun finish(load: LibraryFeedLoad, result: AppResult<LibraryFeedRead>) {
        work = null
        mutableState.value = when (result) {
            is AppResult.Success -> {
                val (loaded, next, loadedWindow) = result.value
                cursor = next
                window = loadedWindow
                val latest = state.value.anchor?.takeIf { anchor ->
                    loaded.groups.any { group -> group.items.any { it.assetId == anchor.cursor.assetId } }
                }
                loaded.copy(
                    loading = false,
                    error = null,
                    hasMore = next != null,
                    selectedColumns = state.value.selectedColumns,
                    today = clock.now().toLocalDateTime(timeZone).date,
                    anchor = if (loaded.positionVersion == state.value.positionVersion) {
                        latest ?: loaded.anchor
                    } else {
                        null
                    },
                )
            }

            is AppResult.Failure -> {
                failed = load
                state.value.copy(loading = false, error = result.error)
            }
        }
        if (refreshPending && result is AppResult.Success) invalidate()
    }
}
