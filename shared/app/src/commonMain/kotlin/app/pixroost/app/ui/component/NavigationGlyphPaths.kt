package app.pixroost.app.ui.component

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import app.pixroost.app.navigation.AppDestination

/** Vector paths from the approved feed.html navigation symbols, in a 24-unit view box. */
internal object NavigationGlyphPaths {
    class Glyph(
        val outlines: List<Path>,
        val fills: List<Path> = emptyList(),
        val cutoutLines: List<Path> = emptyList(),
        val cutoutShapes: List<Path> = emptyList(),
    )

    private fun path(data: String): Path = PathParser().parsePathString(data).toPath()
    private val photoFrame = path("M6 3H18Q21 3 21 6V18Q21 21 18 21H6Q3 21 3 18V6Q3 3 6 3Z")
    private val photoLine = path("M21 15.5L16 10.5L5 21")
    private val photoSun = path("M10.75 9A1.75 1.75 0 1 1 7.25 9A1.75 1.75 0 1 1 10.75 9Z")
    private val cloud = path("M7 19H17.5A4.5 4.5 0 0 0 18.1 10.04A6.5 6.5 0 0 0 5.6 9.2A5 5 0 0 0 7 19Z")
    private val brush = path("M9.6 9.4L14.6 14.4L13.2 15.8C11 18 7.5 20 3.5 20.5C4 16.5 6 13 8.2 10.8Z")
    private val brushHandle = path("M20 4L13.5 10.5")
    private val brushCut = path("M7 16.5L9 18.5")
    private val phone = path("M4 8H8Q9.5 8 9.5 9.5V18.5Q9.5 20 8 20H4Q2.5 20 2.5 18.5V9.5Q2.5 8 4 8Z")
    private val monitor = path("M13 14V6Q13 5 14 5H20Q21 5 21 6V14Z")
    private val monitorFoot = path("M12.5 17H21.5")
    private val archive = path("M3 4H21V8.5H3ZM5 8.5V19Q5 20 6 20H18Q19 20 19 19V8.5M10 12.5H14")
    private val gear = path(
        "M19.4 15A1.65 1.65 0 0 0 19.73 16.82L19.79 16.88A2 2 0 0 1 16.96 19.71" +
            "L16.9 19.65A1.65 1.65 0 0 0 15.08 19.32A1.65 1.65 0 0 0 14.08 20.83V21" +
            "A2 2 0 0 1 10.08 21V20.91A1.65 1.65 0 0 0 9 19.4" +
            "A1.65 1.65 0 0 0 7.18 19.73L7.12 19.79A2 2 0 0 1 4.29 16.96L4.35 16.9" +
            "A1.65 1.65 0 0 0 4.68 15.08A1.65 1.65 0 0 0 3.17 14.08H3" +
            "A2 2 0 0 1 3 10.08H3.09A1.65 1.65 0 0 0 4.6 9A1.65 1.65 0 0 0 4.27 7.18" +
            "L4.21 7.12A2 2 0 0 1 7.04 4.29L7.1 4.35A1.65 1.65 0 0 0 8.92 4.68" +
            "A1.65 1.65 0 0 0 9.92 3.17V3A2 2 0 0 1 13.92 3V3.09" +
            "A1.65 1.65 0 0 0 15 4.6A1.65 1.65 0 0 0 16.82 4.27L16.88 4.21" +
            "A2 2 0 0 1 19.71 7.04L19.65 7.1A1.65 1.65 0 0 0 19.32 8.92" +
            "A1.65 1.65 0 0 0 20.83 9.92H21A2 2 0 0 1 21 13.92H20.91A1.65 1.65 0 0 0 19.4 15Z",
    )
    private val gearCenter = path("M15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12Z")
    private val glyphs = mapOf(
        AppDestination.Feed to
            Glyph(listOf(photoFrame, photoLine, photoSun), listOf(photoFrame), listOf(photoLine), listOf(photoSun)),
        AppDestination.Storages to Glyph(listOf(cloud), listOf(cloud)),
        AppDestination.Cleanup to Glyph(listOf(brush, brushHandle, brushCut), listOf(brush), listOf(brushCut)),
        AppDestination.Devices to Glyph(listOf(phone, monitor, monitorFoot), listOf(phone, monitor)),
        AppDestination.Archive to Glyph(listOf(archive)),
        AppDestination.Settings to Glyph(listOf(gear, gearCenter)),
    )

    fun forDestination(destination: AppDestination): Glyph = glyphs.getValue(destination)
}
