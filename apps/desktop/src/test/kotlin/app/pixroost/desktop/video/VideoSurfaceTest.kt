package app.pixroost.desktop.video

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.skia.Bitmap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class VideoSurfaceTest {
    @Test
    fun `present transfers ownership and closes only the replaced frame`() {
        val first = frame()
        val second = frame()
        val third = frame()
        VideoSurface(first).use { surface ->
            surface.withFrame { assertSame(first, it) }
            assertFalse(first.asSkiaBitmap().isClosed)

            surface.present(second)
            assertTrue(first.asSkiaBitmap().isClosed)
            assertFalse(second.asSkiaBitmap().isClosed)
            surface.withFrame { assertSame(second, it) }

            surface.present(third)
            assertTrue(second.asSkiaBitmap().isClosed)
            assertFalse(third.asSkiaBitmap().isClosed)
            surface.withFrame { assertSame(third, it) }
        }
        assertTrue(third.asSkiaBitmap().isClosed)
    }

    @Test
    fun `close releases the initial frame once and suppresses subsequent reads`() {
        val initial = frame()
        val surface = VideoSurface(initial)
        surface.close()
        surface.close()

        assertTrue(initial.asSkiaBitmap().isClosed)
        var calls = 0
        surface.withFrame { calls++ }
        assertEquals(0, calls)
    }

    @Test
    fun `different width or height is rejected without replacing the current frame`() {
        val initial = frame()
        VideoSurface(initial).use { surface ->
            for ((width, height) in listOf(3 to 2, 2 to 3)) {
                val wrongSize = frame(width, height)
                try {
                    assertFailsWith<IllegalArgumentException> { surface.present(wrongSize) }
                    assertFalse(initial.asSkiaBitmap().isClosed)
                    surface.withFrame { assertSame(initial, it) }
                } finally {
                    wrongSize.asSkiaBitmap().close()
                }
            }
        }
        assertTrue(initial.asSkiaBitmap().isClosed)
    }

    @Test
    fun `a throwing reader releases ownership protection for another thread`() {
        val initial = frame()
        val surface = VideoSurface(initial)
        val failure = IllegalStateException("reader failed")
        try {
            val caught = assertFailsWith<IllegalStateException> {
                surface.withFrame { throw failure }
            }
            assertSame(failure, caught)
            assertFalse(initial.asSkiaBitmap().isClosed)
        } finally {
            async { surface.close() }.first.get(5, TimeUnit.SECONDS)
        }
        assertTrue(initial.asSkiaBitmap().isClosed)
    }

    @Test
    fun `present cannot dispose a frame while another thread reads and draws it`() {
        overlap(replace = true)
    }

    @Test
    fun `close cannot dispose a frame while another thread reads and draws it`() {
        overlap(replace = false)
    }

    @Test
    fun `painter draws only the replacement pixels after present`() {
        val first = frame(color = 0xFFFF0000.toInt())
        val next = frame(color = 0xFF0000FF.toInt())
        VideoSurface(first).use { surface ->
            assertDrawn(surface, 0xFFFF0000.toInt())
            surface.present(next)
            assertTrue(first.asSkiaBitmap().isClosed)
            assertDrawn(surface, 0xFF0000FF.toInt())
        }
        assertTrue(next.asSkiaBitmap().isClosed)
    }

    private fun overlap(replace: Boolean) {
        val initial = frame()
        val next = if (replace) frame() else null
        val surface = VideoSurface(initial)
        try {
            lateinit var mutation: FutureTask<Unit>
            var reads = 0
            surface.withFrame { current ->
                reads++
                assertSame(initial, current)
                val entered = CountDownLatch(1)
                val (task, thread) = async {
                    entered.countDown()
                    if (next != null) surface.present(next) else surface.close()
                }
                mutation = task
                assertTrue(entered.await(5, TimeUnit.SECONDS), "Mutation did not start")
                awaitBlockedOrFinished(task, thread)
                assertFalse(current.asSkiaBitmap().isClosed, "Active reader lost its bitmap")
                assertPixels(current, 0xFF00FF00.toInt())
                // Actually draw the borrowed frame while the mutation is pending.
                val target = ImageBitmap(2, 2)
                try {
                    CanvasDrawScope().draw(
                        Density(1f),
                        LayoutDirection.Ltr,
                        Canvas(target),
                        Size(2f, 2f),
                    ) { drawImage(current) }
                    assertPixels(target, 0xFF00FF00.toInt())
                    assertFalse(current.asSkiaBitmap().isClosed)
                } finally {
                    target.asSkiaBitmap().close()
                }
            }
            assertEquals(1, reads)
            mutation.get(5, TimeUnit.SECONDS)
            assertTrue(initial.asSkiaBitmap().isClosed)
            if (next != null) {
                assertFalse(next.asSkiaBitmap().isClosed)
                surface.withFrame { assertSame(next, it) }
            } else {
                surface.withFrame { error("Closed surface invoked a reader") }
            }
        } finally {
            // Even a broken implementation must not leave the test runner stuck in close().
            async { surface.close() }.first.get(5, TimeUnit.SECONDS)
        }
        if (next != null) assertTrue(next.asSkiaBitmap().isClosed)
    }

    private fun awaitBlockedOrFinished(task: FutureTask<Unit>, thread: Thread) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!task.isDone) {
            when (thread.state) {
                Thread.State.BLOCKED, Thread.State.WAITING, Thread.State.TIMED_WAITING -> return

                else -> {
                    assertTrue(System.nanoTime() < deadline, "Mutation neither waited nor completed")
                    Thread.yield()
                }
            }
        }
        // Deferred disposal is also valid, but worker failures must reach the test thread.
        task.get(5, TimeUnit.SECONDS)
    }

    private fun async(block: () -> Unit): Pair<FutureTask<Unit>, Thread> {
        val task = FutureTask<Unit> { block() }
        val thread = Thread(task, "video-surface-test").apply {
            isDaemon = true
            start()
        }
        return task to thread
    }

    private fun assertDrawn(surface: VideoSurface, color: Int) {
        val target = ImageBitmap(2, 2)
        try {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(target), Size(2f, 2f)) {
                with(surface) { draw(size) }
            }
            assertPixels(target, color)
        } finally {
            target.asSkiaBitmap().close()
        }
    }

    private fun assertPixels(image: ImageBitmap, color: Int) {
        val pixels = IntArray(image.width * image.height)
        image.readPixels(pixels)
        assertContentEquals(IntArray(pixels.size) { color }, pixels)
    }

    private fun frame(width: Int = 2, height: Int = 2, color: Int = 0xFF00FF00.toInt()): ImageBitmap = Bitmap().apply {
        assertTrue(allocN32Pixels(width, height))
        erase(color)
        setImmutable()
    }.asComposeImageBitmap()
}
