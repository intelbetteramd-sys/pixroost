package app.pixroost.desktop.video

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.pixroost.app.navigation.AppPlatform
import app.pixroost.app.navigation.AppSections
import app.pixroost.app.ui.PixroostApp
import app.pixroost.desktop.library.DesktopLibraryFeed
import app.pixroost.desktop.library.DesktopLibraryRuntime
import app.pixroost.desktop.library.DesktopLibrarySourcesFixture
import app.pixroost.feature.library.ui.model.LibraryVideoFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class DesktopVideoFlowTest {
    @Test
    fun distributionShowsDetailsWithoutPlayer() = checkVideo(null)

    @Test
    fun unsupportedClipHasNoPlaybackActions() = checkVideo(null, unsupported = true)

    @Test
    fun isolatedPlayerReturnsFocusAfterInspection() {
        val root = System.getProperty("pixroost.videoFixture")?.let(Path::of) ?: return
        checkVideo(root.toRealPath())
    }

    private fun checkVideo(root: Path?, unsupported: Boolean = false) {
        DesktopLibrarySourcesFixture().use { files ->
            val clip = files.root.resolve("Clip.mp4")
            if (root == null) Files.write(clip, ByteArray(64)) else Files.copy(root.resolve("silent.mp4"), clip)
            assertNotNull(DesktopLibraryRuntime.open(files.privateDirectory)).use { runtime ->
                runtime.chooser.approve(files.root)
                val job = SupervisorJob()
                try {
                    val scope = CoroutineScope(job + Dispatchers.IO)
                    val video = when {
                        root != null -> controller(runtime, root, scope)

                        unsupported -> {
                            val decoder = DecoderFactory { _, _, _ -> error("Invalid MP4 reached decoder") }
                            val source = DesktopVideoSource(runtime.connections) { input ->
                                DesktopVideo(input, decoder) { error("Invalid MP4 reached audio output") }
                            }
                            DesktopVideoController(scope, source)
                        }

                        else -> runtime.video
                    }
                    exercise(runtime, video, unsupported)
                } finally {
                    runBlocking { job.cancelAndJoin() }
                }
            }
        }
    }

    private fun controller(runtime: DesktopLibraryRuntime, root: Path, scope: CoroutineScope): DesktopVideoController {
        val engine = root.resolve("engine")
        val jar = root.resolve("worker/pixroost-decoder.jar")
        val jre = root.resolve("jre")
        assertEquals(-1L, Files.mismatch(jar, Path.of(System.getProperty("pixroost.decoder.jar"))))
        val installation = DecoderInstallation(jre, jar, engine, RuntimeInventory.digest(engine, jar, jre))
        return DesktopVideoController(
            scope,
            DesktopVideoSource(runtime.connections) { input ->
                DesktopVideo(input, installation) { error("Unexpected audio for silent fixture") }
            },
        )
    }

    private fun exercise(runtime: DesktopLibraryRuntime, video: DesktopVideoController, unsupported: Boolean) {
        runDesktopComposeUiTest(width = 1280, height = 820) {
            val platform = AppPlatform.Desktop
            val sections = AppSections.forPlatform(platform)
            setContent {
                PixroostApp(
                    sections,
                    platform,
                    immersiveFeed = video.state.collectAsState().value.selectedItem != null,
                ) { DesktopLibraryFeed(runtime, video) {} }
            }
            waitUntil(timeoutMillis = 15_000) { runtime.controller.state.value.groups.isNotEmpty() }
            val item = runtime.controller.state.value.groups.single().items.single()
            val tile = onNodeWithTag("library-tile-${item.assetId}")
            tile.assertIsDisplayed().performClick()
            if (video.available) assertEquals(item, runOnIdle { video.state.value.selectedItem })
            val panel = onNodeWithTag("where-details-panel")
            val close = onNodeWithTag("library-video-close")
            when {
                !video.available -> {
                    onNodeWithTag("library-video-unavailable").assertIsDisplayed()
                    onNodeWithTag("library-video-toggle").assertDoesNotExist()
                    waitUntil(timeoutMillis = 5000) { runtime.details.state.value.details != null }
                    onNodeWithTag("where-preview-pending").assertDoesNotExist()
                    onNodeWithTag("where-preview-ready").assertDoesNotExist()
                    panel.performKeyInput { pressKey(Key.Escape) }
                }

                unsupported -> {
                    waitUntil(timeoutMillis = 5000) { video.state.value.failure != null }
                    assertEquals(LibraryVideoFailure.UNSUPPORTED, video.state.value.failure)
                    onNodeWithTag("library-video-toggle").assertDoesNotExist()
                    onNodeWithTag("library-video-retry").assertDoesNotExist()
                    close.performClick()
                }

                else -> {
                    waitUntil(timeoutMillis = 20_000) { !video.state.value.loading }
                    assertNull(video.state.value.failure)
                    onNodeWithTag("desktop-video-frame").assertIsDisplayed()
                    assertFalse(video.state.value.playing)
                    close.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
                    waitUntil(timeoutMillis = 15_000) { video.state.value.run { positionMs == 5000L && !loading } }
                    close.performKeyInput { pressKey(Key.Spacebar) }
                    waitUntil(timeoutMillis = 15_000) { video.state.value.playing }
                    onNodeWithTag("library-video-where").performClick()
                    waitUntil(timeoutMillis = 5000) { !video.state.value.playing }
                    panel.assertIsDisplayed().performKeyInput { pressKey(Key.Escape) }
                    onNodeWithTag("library-video-where").assertIsFocused().performKeyInput { pressKey(Key.Escape) }
                }
            }
            panel.assertDoesNotExist()
            tile.assertIsDisplayed().assertIsFocused()
            assertNull(video.state.value.selectedItem)
            assertNull(video.frame.value)
        }
    }
}
