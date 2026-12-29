package app.pixroost.app.ui.firstrun

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.toSize
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
internal object FirstRunLayoutAssertions {
    fun reveal(node: SemanticsNodeInteraction): SemanticsNodeInteraction {
        val scrollable = generateSequence(node.fetchSemanticsNode().parent) { it.parent }
            .any { it.config.contains(SemanticsActions.ScrollBy) }
        if (scrollable) node.performScrollTo()
        val semantics = node.assertIsDisplayed().fetchSemanticsNode()
        assertEquals(semantics.size.width.toFloat(), semantics.boundsInRoot.width, 1f, "Clipped width")
        assertEquals(semantics.size.height.toFloat(), semantics.boundsInRoot.height, 1f, "Clipped height")
        return node
    }

    fun button(test: DesktopComposeUiTest, tag: String): SemanticsNodeInteraction {
        val button = reveal(test.onNodeWithTag(tag))
        val size = button.fetchSemanticsNode().size
        assertTrue(size.width >= 48 && size.height >= 48, "$tag: touch target $size")
        return button
    }

    fun text(test: DesktopComposeUiTest) {
        val matcher = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and
            hasAnyAncestor(hasTestTag(FirstRunTestConstants.ROOT))
        val nodes = test.onAllNodes(matcher, useUnmergedTree = true)
        val count = nodes.fetchSemanticsNodes().size
        assertTrue(count >= 2, "Expected a title and action label")
        for (index in 0 until count) {
            val text = reveal(nodes[index])
            val results = mutableListOf<TextLayoutResult>()
            text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.single()
            val label = layout.layoutInput.text.text
            assertTrue(label.isNotBlank(), "Empty text")
            assertTrue(layout.getLineBottom(layout.lineCount - 1) <= layout.size.height + 1f, label)
            for (line in 0 until layout.lineCount) {
                assertFalse(layout.isLineEllipsized(line), label)
                assertTrue(layout.getLineRight(line) > layout.getLineLeft(line), label)
            }
            assertEquals(label.length, layout.getLineEnd(layout.lineCount - 1), label)
        }
        // Use unclipped layout coordinates: offscreen text must not hide an overlap.
        val bounds = nodes.fetchSemanticsNodes().map(::bounds)
        bounds.forEachIndexed { index, rect ->
            bounds.drop(index + 1).forEach { other ->
                assertFalse(rect.overlaps(other), "Text overlaps: $rect and $other")
            }
        }
    }

    fun firstLines(test: DesktopComposeUiTest) {
        val icons = test.onAllNodes(hasTestTag("first-run-line-icon"), useUnmergedTree = true)
        val texts = test.onAllNodes(hasTestTag("first-run-line-text"), useUnmergedTree = true)
        val count = icons.fetchSemanticsNodes().size
        assertTrue(count > 0)
        assertEquals(count, texts.fetchSemanticsNodes().size)
        for (index in 0 until count) {
            val layouts = mutableListOf<TextLayoutResult>()
            texts[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            val center = (layout.getLineTop(0) + layout.getLineBottom(0)) / 2
            val top = texts[index].fetchSemanticsNode().positionInRoot.y
            assertEquals(top + center, bounds(icons[index].fetchSemanticsNode()).center.y, 1f)
        }
    }

    fun actionsDoNotOverlap(test: DesktopComposeUiTest) {
        val primary = test.onNodeWithTag(FirstRunTestConstants.PRIMARY).fetchSemanticsNode()
        val secondary = test.onNodeWithTag(FirstRunTestConstants.SECONDARY).fetchSemanticsNode()
        assertFalse(bounds(primary).overlaps(bounds(secondary)), "Action targets overlap")
    }

    private fun bounds(node: SemanticsNode) = Rect(node.positionInRoot, node.size.toSize())
}
