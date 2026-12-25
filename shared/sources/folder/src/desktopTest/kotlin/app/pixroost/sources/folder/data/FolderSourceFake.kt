package app.pixroost.sources.folder.data

import app.pixroost.core.dispatchers.DispatcherProvider
import app.pixroost.sources.api.domain.model.MediaType
import app.pixroost.sources.api.domain.model.RemoteRef
import app.pixroost.sources.api.domain.model.SourceMedia
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.io.Buffer
import kotlinx.io.RawSource

internal class FolderSourceFake : FolderFiles {
    var snapshot = FolderSnapshot("root-1", emptyList())
    var beforeScan: suspend () -> Unit = {}
    var beforeOpen: suspend () -> Unit = {}
    val streams = mutableListOf<Stream>()

    class Stream : RawSource by Buffer() {
        var closed = false
        override fun close() {
            closed = true
        }
    }

    override suspend fun scan(verifyRoot: (String?) -> Unit): FolderSnapshot {
        verifyRoot(snapshot.rootIdentity)
        beforeScan()
        return snapshot
    }

    override suspend fun rootIdentity(): String? = snapshot.rootIdentity

    override suspend fun validatePreview(ref: RemoteRef, rootIdentity: String): RemoteRef =
        throw UnsupportedOperationException()

    override suspend fun thumbnail(ref: RemoteRef, sizePx: Int, rootIdentity: String): ByteArray =
        throw UnsupportedOperationException()

    override suspend fun open(ref: RemoteRef, expectedRoot: String?): RawSource {
        beforeOpen()
        return Stream().also(streams::add)
    }

    fun source(scheduler: TestCoroutineScheduler, expectedRoot: String? = null): FolderMediaSource {
        val dispatchers = object : DispatcherProvider {
            override val io = StandardTestDispatcher(scheduler)
            override val main = io
            override val default = io
        }
        return FolderMediaSource(1, this, dispatchers, null, expectedRoot)
    }

    fun media(key: String, revision: String = "r1"): SourceMedia =
        SourceMedia(RemoteRef(1, key, revision), MediaType.PHOTO)
}
