package app.pixroost.desktop.video

import app.pixroost.core.result.AppResult
import app.pixroost.database.model.SourceStatus
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import app.pixroost.desktop.video.DesktopVideo.State
import app.pixroost.desktop.video.mp4.Mp4Profile
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import com.sun.management.ThreadMXBean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Opt in with an isolated, generated fixture. Never point this at user data or a system installation. */
class VideoFixtureTest {
    @Test
    fun `real isolated decoder follows the checked Room selection`() = runBlocking {
        val directory = System.getProperty("pixroost.videoFixture") ?: return@runBlocking
        val root = Path.of(directory).toRealPath()
        val windows = System.getProperty("os.name").startsWith("Windows")
        val libraries = root.resolve("engine")
        val jar = root.resolve("worker/pixroost-decoder.jar")
        val runtime = root.resolve("jre")
        assertEquals(-1L, Files.mismatch(jar, Path.of(System.getProperty("pixroost.decoder.jar"))))
        val inventory = RuntimeInventory.digest(libraries, jar, runtime)
        println("Pinned synthetic runtime on " + (if (windows) "Windows" else "Linux") + " " + inventory)
        val installation = DecoderInstallation(runtime, jar, libraries, inventory)
        pauseDuringSeek(root, installation)
        previewAndReplay(root, installation)
        disableDuringUse(root, installation)
        for (name in listOf("clip.mp4", "silent.mp4", "hd.mp4")) {
            exercise(root, name, installation)
        }
    }

    private suspend fun pauseDuringSeek(root: Path, factory: DecoderFactory) {
        DesktopLibrarySourcesFixture().use { fixture ->
            Files.copy(root.resolve("repeated.mp4"), fixture.root.resolve("test.mp4"))
            fixture.withSession {
                folders.connect(fixture.root)
                refresh()
                val item = connections.repository.getPage(10, timeZone = TimeZone.UTC).groups.single().items.single()
                val owner = SupervisorJob()
                val seeking = CompletableDeferred<Unit>()
                val delayFirstSeek = AtomicBoolean(true)
                val release = CountDownLatch(1)
                val decoder = DecoderFactory { profile, size, offset ->
                    if (offset == 5000L && delayFirstSeek.compareAndSet(true, false)) {
                        seeking.complete(Unit)
                        check(release.await(10, TimeUnit.SECONDS))
                    }
                    factory.open(profile, size, offset)
                }
                val source = DesktopVideoSource(connections) { input ->
                    DesktopVideo(input, decoder) { error("Silent clip requested audio") }
                }
                val video = DesktopVideoController(CoroutineScope(owner + Dispatchers.IO), source)
                try {
                    withTimeout(45_000) {
                        video.open(item)
                        video.state.first { it.aspectRatio != null }
                        assertBlack(video)
                        video.toggle()
                        video.state.first { it.playing }
                        video.seek(5000L)
                        seeking.await()
                        video.state.first { it.loading && it.positionMs == 5000L }
                        video.pause()
                        video.state.first { !it.loading }
                        assertFalse(video.state.value.playing)
                        assertEquals(5000L, video.state.value.positionMs)
                        assertBlack(video)
                        video.toggle()
                        video.state.first { it.playing && it.positionMs in 5600L..7500L }
                        video.pause()
                        video.state.first { !it.playing }
                        video.seek(6000L)
                        video.state.first { !it.loading && it.positionMs == 6000L }
                        val pixel = IntArray(1)
                        assertNotNull(video.frame.value).withFrame { it.readPixels(pixel, width = 1, height = 1) }
                        assertTrue(pixel.single() and 255 > 200, "The scene after the repeated black frames is white")
                    }
                } finally {
                    release.countDown()
                    owner.cancelAndJoin()
                }
            }
        }
    }

    private fun assertBlack(video: DesktopVideoController) {
        val pixel = IntArray(1)
        assertNotNull(video.frame.value).withFrame { it.readPixels(pixel, width = 1, height = 1) }
        assertTrue(pixel.single() and 255 < 32, "A paused seek must not skip the black scene")
    }

    private suspend fun previewAndReplay(root: Path, factory: DecoderFactory) {
        DesktopLibrarySourcesFixture().use { fixture ->
            Files.copy(root.resolve("clip.mp4"), fixture.root.resolve("test.mp4"))
            fixture.withSession {
                folders.connect(fixture.root)
                refresh()
                val original = database.sourceDao().getAll().single()
                val item = connections.repository.getPage(10, timeZone = TimeZone.UTC).groups.single().items.single()
                val opened = AtomicInteger()
                val owner = SupervisorJob()
                val source = DesktopVideoSource(connections) { input ->
                    DesktopVideo(input, factory) {
                        opened.incrementAndGet()
                        CountingDevice(AtomicInteger())
                    }
                }
                val video = DesktopVideoController(CoroutineScope(owner + Dispatchers.IO), source)
                try {
                    video.open(item)
                    video.pause()
                    withTimeout(25_000) {
                        val paused = video.state.first { !it.loading }
                        assertNull(paused.failure)
                        assertEquals("test.mp4", paused.fileName)
                        assertFalse(paused.playing)
                        assertEquals(0L, paused.positionMs)
                        val preview = assertNotNull(video.frame.value)
                        video.seek(assertNotNull(paused.durationMs) - 2000)
                        video.state.first { !it.loading && it.positionMs > 0 }
                        assertTrue(assertNotNull(video.frame.value) !== preview)
                        assertEquals(0, opened.get())
                        video.toggle()
                        video.state.first { it.ended }
                        video.toggle()
                        video.state.first { it.playing && it.positionMs < 2000 }
                        assertEquals(2, opened.get())
                        video.open(item.copy(assetId = Long.MAX_VALUE))
                        assertNull(video.frame.value)
                        video.state.first { it.failure == LibraryVideoFailure.MISSING }
                        video.open(item)
                        video.state.first { it.aspectRatio != null }
                        database.sourceDao().update(original.copy(status = SourceStatus.DISABLED))
                        video.state.first { it.failure == LibraryVideoFailure.MISSING }
                        assertNull(video.frame.value)
                        video.retry()
                        video.state.first { it.failure == LibraryVideoFailure.MISSING }
                    }
                    assertTrue(video.close())
                    assertNull(video.state.value.selectedItem)
                } finally {
                    owner.cancelAndJoin()
                }
            }
        }
    }

    private suspend fun disableDuringUse(root: Path, factory: DecoderFactory) {
        DesktopLibrarySourcesFixture().use { fixture ->
            Files.copy(root.resolve("clip.mp4"), fixture.root.resolve("test.mp4"))
            fixture.withSession {
                folders.connect(fixture.root)
                refresh()
                val original = database.sourceDao().getAll().single()
                val item = connections.repository.getPage(10, timeZone = TimeZone.UTC).groups.single().items.single()
                val session = CompletableDeferred<DesktopVideo>()
                val owner = DesktopVideoSource(connections) { input ->
                    DesktopVideo(input, factory) { CountingDevice(AtomicInteger()) }
                }
                coroutineScope {
                    val playing = async {
                        owner.withVideo<Unit>(item.assetId) { active ->
                            active.play()
                            playing(active, 300)
                            session.complete(active)
                            awaitCancellation()
                        }
                    }
                    val active = withTimeout(25_000) { session.await() }
                    database.sourceDao().update(original.copy(status = SourceStatus.DISABLED))
                    assertIs<AppResult.Failure>(withTimeout(5000) { playing.await() })
                    assertEquals(State.CLOSED, active.snapshot().state())
                    assertNull(active.frame())
                }
            }
        }
    }

    private suspend fun exercise(root: Path, name: String, factory: DecoderFactory) {
        DesktopLibrarySourcesFixture().use { fixture ->
            val clip = Files.copy(root.resolve(name), fixture.root.resolve("test.mp4"))
            fixture.withSession {
                folders.connect(fixture.root)
                refresh()
                val item = connections.repository.getPage(10, timeZone = TimeZone.UTC).groups.single().items.single()
                val bytes = AtomicInteger()
                val video = DesktopVideoSource(connections) { input ->
                    val profile = Mp4Profile.inspect(input)
                    assertEquals(if (name == "hd.mp4") 1920 else 640, profile.width())
                    assertEquals(name != "silent.mp4", profile.audio())
                    DesktopVideo(input, factory) { CountingDevice(bytes) }
                }
                val result = video.withVideo(item.assetId) { session ->
                    assertEquals(State.PAUSED, session.snapshot().state())
                    assertNull(session.frame())
                    if (name == "silent.mp4") verifyPausedSeek(session)
                    println("Opening $name")
                    session.play()
                    playing(session, 350)
                    assertEquals(if (name == "hd.mp4") 1920 else 640, assertNotNull(session.frame()).width())
                    session.pause()
                    if (name == "hd.mp4") verifyFrameAllocations(session)
                    val paused = session.snapshot()
                    val count = bytes.get()
                    delay(200)
                    assertEquals(paused, session.snapshot())
                    assertEquals(count, bytes.get())
                    assertEquals(name == "silent.mp4", count == 0)
                    session.seek(8000)
                    assertNull(session.frame())
                    assertEquals(State.PAUSED, session.snapshot().state())
                    session.play()
                    playing(session, 8000)
                    assertSeekMarker(session)
                    playing(session, 8400)
                    Files.move(clip, fixture.privateDirectory.resolve("moved.mp4"))
                    withTimeout(5000) { while (session.snapshot().state() != State.FAILED) delay(10) }
                    assertNull(session.frame())
                    assertTrue(session.accessLost())
                    assertFalse(session.snapshot().state() == State.PLAYING)
                }
                assertIs<AppResult.Success<*>>(result)
            }
        }
    }

    private fun verifyFrameAllocations(session: DesktopVideo) {
        val counter = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        if (!counter.isThreadAllocatedMemoryEnabled) return
        val buffer = VideoFrameBuffer()
        VideoSurface(checkNotNull(buffer.capture(session))).use { surface ->
            // Isolate upload cost from decoding and scheduling by resubmitting the paused HD frame.
            repeat(3) { surface.present(checkNotNull(buffer.capture(session))) }
            val before = counter.currentThreadAllocatedBytes
            repeat(12) { surface.present(checkNotNull(buffer.capture(session))) }
            val allocated = counter.currentThreadAllocatedBytes - before
            println("Video metrics 12 HD uploads: $allocated JVM bytes")
            val fullFrame = 1920L * 1080 * Int.SIZE_BYTES
            assertTrue(allocated in 0 until fullFrame, "A full-frame array was allocated during steady playback")
        }
    }

    private suspend fun verifyPausedSeek(session: DesktopVideo) {
        suspend fun preview(): DesktopVideo.Frame {
            session.preview()
            withTimeout(12_000) { while (session.snapshot().state() == State.STARTING) delay(10) }
            assertEquals(State.PAUSED, session.snapshot().state())
            return assertNotNull(session.frame())
        }
        val first = preview()
        session.seek(5000)
        assertFalse(preview().bgra().contentEquals(first.bgra()), "Five second seek returned the opening frame")
        session.seek(8640)
        val marker = preview()
        val row = marker.height() / 2 * marker.pitch()
        fun white(tenths: Int) = marker.bgra()[row + (marker.width() * tenths / 10) * 4].toUByte().toInt() > 160
        assertTrue(white(5) && white(9) && !white(1) && !white(3) && !white(7), "Paused seek missed marker 8")
        session.seek(session.snapshot().durationMs() - 1)
        assertFalse(preview().bgra().contentEquals(first.bgra()), "End seek returned the opening frame")
        session.seek(0)
    }

    private suspend fun assertSeekMarker(session: DesktopVideo) = withTimeout(4500) {
        var last = -1L
        while (true) {
            while (session.snapshot().frames() == last) delay(5)
            last = session.snapshot().frames()
            val frame = assertNotNull(session.frame())
            val data = frame.bgra()
            val row = frame.height() / 2 * frame.pitch()
            fun white(tenths: Int) = data[row + (frame.width() * tenths / 10) * 4].toUByte().toInt() > 160
            if (white(5)) {
                assertTrue(
                    white(9) && !white(1) && !white(3) && !white(7),
                    "Expected marker 8, got " + listOf(white(1), white(3), white(7), white(9)) + session.snapshot(),
                )
                break
            }
            delay(10)
        }
    }

    private suspend fun playing(video: DesktopVideo, target: Long) = withTimeout(25_000) {
        var polls = 0
        while (true) {
            val state = video.snapshot()
            if (polls++ % 100 == 0) println("Waiting for $target at $state")
            assertTrue(state.state() in setOf(State.STARTING, State.PLAYING), "Decoder stopped at $state")
            if (state.state() == State.PLAYING && state.positionMs() >= target) break
            delay(10)
        }
    }

    private class CountingDevice(private val bytes: AtomicInteger) : AudioDevice {
        private var closed = false
        private var frames = 0L
        override fun availableFrames() = 9600
        override fun position() = frames
        override fun capacity() = 9600
        override fun open() = !closed
        override fun start() = Unit
        override fun write(pcm: ByteArray, offset: Int, count: Int) {
            check(offset >= 0 && (offset + count) * 4 <= pcm.size)
            frames += count
            bytes.addAndGet(count * 4)
        }
        override fun close() {
            closed = true
        }
    }
}
