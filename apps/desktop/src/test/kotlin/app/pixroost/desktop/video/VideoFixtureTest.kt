package app.pixroost.desktop.video

import app.pixroost.core.result.AppResult
import app.pixroost.database.model.SourceStatus
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import app.pixroost.desktop.video.DesktopVideo.State
import app.pixroost.desktop.video.mp4.Mp4Profile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import java.nio.file.Files
import java.nio.file.Path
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
        disableDuringUse(root, installation)
        for (name in listOf("clip.mp4", "silent.mp4", "hd.mp4")) {
            exercise(root, name, installation)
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
                    println("Opening $name")
                    session.play()
                    playing(session, 350)
                    assertEquals(if (name == "hd.mp4") 1920 else 640, assertNotNull(session.frame()).width())
                    session.pause()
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
                    assertFalse(session.snapshot().state() == State.PLAYING)
                }
                assertIs<AppResult.Success<*>>(result)
            }
        }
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
