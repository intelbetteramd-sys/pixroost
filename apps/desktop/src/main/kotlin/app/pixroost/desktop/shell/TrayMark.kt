package app.pixroost.desktop.shell

import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Line2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BaseMultiResolutionImage
import java.awt.image.BufferedImage

/** AWT counterpart of LampMark. Keep its outlined panes legible on either taskbar. */
internal object TrayMark {
    private const val GRID = 16
    private const val INK = 0x172036
    private const val LAMP = 0xF2A93B
    private const val STROKE = 1.5f
    private const val DIAMETER = 8f
    private const val EDGE = 1.8f
    private const val MID = GRID / 2f
    private val sizes = intArrayOf(GRID, 20, 24, 32, 48, 64)
    val image by lazy { BaseMultiResolutionImage(*sizes.map(::render).toTypedArray()) }

    private fun render(side: Int): BufferedImage {
        val bitmap = BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB)
        val g = bitmap.createGraphics()
        try {
            val scale = side.toDouble() / GRID
            g.scale(scale, scale)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
            val rect = RoundRectangle2D.Float(1f, 1f, GRID - 2f, GRID - 2f, DIAMETER, DIAMETER)
            g.color = Color(LAMP)
            g.fill(rect)
            g.color = Color(INK)
            g.stroke = BasicStroke(STROKE)
            g.draw(rect)
            g.draw(Line2D.Float(MID, EDGE, MID, GRID - EDGE))
            g.draw(Line2D.Float(EDGE, MID, GRID - EDGE, MID))
        } finally {
            g.dispose()
        }
        return bitmap
    }
}
