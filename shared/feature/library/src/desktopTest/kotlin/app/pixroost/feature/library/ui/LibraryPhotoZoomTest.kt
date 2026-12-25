package app.pixroost.feature.library.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import app.pixroost.feature.library.ui.component.LibraryPhotoZoom
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryPhotoZoomTest {
    @Test
    fun buttonsReachExactStepsAfterContinuousZoom() {
        val zoom = LibraryPhotoZoom(IntSize(400, 400))
        zoom.resize(IntSize(400, 400))
        zoom.transform(1.21f, Offset.Zero)
        zoom.step(true)
        assertEquals(1.5f, zoom.scale)
        zoom.step(true)
        assertEquals(2f, zoom.scale)
        zoom.reset()
        zoom.transform(3.08f, Offset.Zero)
        zoom.step(true)
        assertEquals(4f, zoom.scale)
        zoom.step(false)
        assertEquals(3f, zoom.scale)
    }

    @Test
    fun landscapeKeepsShortAxisCentredAndScalesAroundPointer() {
        val zoom = LibraryPhotoZoom(IntSize(800, 400))
        zoom.resize(IntSize(400, 400))
        zoom.toggle(Offset(300f, 130f))
        assertEquals(Offset(-100f, 0f), zoom.offset)
        zoom.resize(IntSize(200, 200))
        assertEquals(Offset(-50f, 0f), zoom.offset)
        zoom.transform(10f, Offset.Zero, Offset(999f, -999f))
        assertEquals(4f, zoom.scale)
        assertEquals(Offset(300f, -100f), zoom.offset)
        zoom.toggle(Offset.Zero)
        assertEquals(1f, zoom.scale)
        assertEquals(Offset.Zero, zoom.offset)
    }

    @Test
    fun pinchClampsPortraitAndFitRecentresBothAxes() {
        val zoom = LibraryPhotoZoom(IntSize(100, 800))
        zoom.resize(IntSize(400, 400))
        zoom.transform(3f, Offset(200f, 200f), Offset(-999f, 999f))
        assertEquals(Offset(0f, 400f), zoom.offset)
        zoom.transform(0.1f, Offset.Zero)
        assertEquals(Offset.Zero, zoom.offset)
        assertEquals(1f, zoom.scale)
    }
}
