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
    private var inFlight: LibraryFeedLoad? = null
    private var cursor: LibraryCursor? = null
    private var window = LibraryFeedWindow()
    private var version: LibraryFeedVersion? = null
    private var failed: LibraryFeedLoad? = null
    private var refreshPending = false
    private var observing = true
    private var afterSubscribe: LibraryFeedLoad? = null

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
                    failed = afterSubscribe ?: inFlight ?: failed
                    inFlight = null
                    afterSubscribe = null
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

    /** Accept only reports from the grid window that produced them, including a scroll back to the top. */
    fun updateViewport(anchor: LibraryFeedAnchor?, windowVersion: Long) = submit {
        val current = state.value
        if (windowVersion != current.windowVersion) return@submit null
        mutableState.value = current.copy(anchor = anchor)
        if (LibraryFeedPaging.approachingHead(
                current,
                anchor,
            )
        ) {
            LibraryFeedLoad.Extend(true, cursor, anchor?.cursor)
        } else {
            null
        }
    }

    fun selectDensity(columns: Int) {
        require(LibraryGridDensity.entries.any { it.columns == columns }) { "Unsupported grid density" }
        submit {
            val current = state.value
            if (columns != current.selectedColumns) {
                mutableState.value = current.copy(selectedColumns = columns, windowVersion = current.windowVersion + 1)
            }
            null
        }
    }

    fun loadMore(newer: Boolean = false) = submit {
        val current = state.value
        val available = if (newer) current.canReturnToLatest else cursor != null
        if (available && !current.loading &&
            current.error == null
        ) {
            LibraryFeedLoad.Extend(newer, cursor, current.anchor?.cursor)
        } else {
            null
        }
    }

    fun retry() = submit {
        val pending = failed
        when {
            pending != null && (refreshPending || !observing) -> pending.revalidate(state.value, window)
            pending != null -> pending
            !observing -> LibraryFeedLoad.Refresh(state.value.filter, window)
            else -> null
        }
    }

    // Enter the FIFO mutex in call order. A state-only command returns null instead of scheduling a read.
    private fun submit(command: () -> LibraryFeedLoad?) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { mutex.withLock { command()?.let(::start) } }
    }

    private fun invalidate() {
        val queued = afterSubscribe
        when {
            queued != null -> {
                afterSubscribe = null
                start(queued)
            }

            work != null || failed != null -> refreshPending = true

            else -> start(LibraryFeedLoad.Refresh(state.value.filter, window))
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
        mutableState.value = base.copy(
            loading = true,
            error = null,
            anchor = if (reset) null else base.anchor,
            windowVersion = if (reset) base.windowVersion + 1 else base.windowVersion,
        )
        // The first event of a replacement subscription performs the pending read exactly once.
        if (!observing || afterSubscribe != null) {
            afterSubscribe = load
            if (!observing) {
                observing = true
                observe()
            }
            return
        }
        if (load !is LibraryFeedLoad.Extend) refreshPending = false
        val published = version
        val previous = window
        inFlight = load
        work = scope.launch {
            // The request and its anchor are one snapshot. Compare with the live viewport only at publication.
            val result = appCatching {
                LibraryFeedVersion.read(data, published, load, timeZone, base, previous)
            }
            mutex.withLock {
                if (generation == token) finish(load, result)
            }
        }
    }

    private fun finish(load: LibraryFeedLoad, result: AppResult<LibraryFeedRead>) {
        work = null
        inFlight = null
        mutableState.value = when (result) {
            is AppResult.Success -> {
                // Never publish a superseded snapshot, even for one frame.
                if (refreshPending) return start(load.revalidate(state.value, window))
                result.value.followUp(load, state.value, window)?.let { return start(it) }
                val (loaded, next, loadedWindow) = result.value
                version = result.value.version
                cursor = next
                window = loadedWindow
                val current = state.value
                val reset = loaded.positionVersion != current.positionVersion
                val latest = current.anchor?.takeIf { anchor ->
                    loaded.groups.any { group -> group.items.any { it.assetId == anchor.cursor.assetId } }
                }
                loaded.copy(
                    loading = false,
                    error = null,
                    hasMore = next != null,
                    selectedColumns = current.selectedColumns,
                    today = clock.now().toLocalDateTime(timeZone).date,
                    anchor = if (reset) null else latest,
                    windowVersion = current.windowVersion + 1,
                )
            }

            is AppResult.Failure -> {
                failed = load
                state.value.copy(loading = false, error = result.error)
            }
        }
    }
}
