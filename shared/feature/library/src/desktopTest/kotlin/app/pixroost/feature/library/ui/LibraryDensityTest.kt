package app.pixroost.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pixroost.designsystem.theme.PixroostFormFactor
import app.pixroost.designsystem.theme.PixroostTheme
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.feed_density_columns
import app.pixroost.feature.library.ui.component.LibraryGridPresentation
import app.pixroost.feature.library.ui.model.LibraryFeedState
import app.pixroost.library.domain.model.LibraryDateGroup
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@OptIn(ExperimentalTestApi::class)
class LibraryDensityTest {
    @Test
    fun rapidZoomStepsUseTheLastChoiceBeforeRecomposition() = runComposeUiTest {
        val choices = mutableListOf<Int>()
        lateinit var grid: LibraryGridPresentation
        setContent {
            val presentation = LibraryGridPresentation.rememberPresentation(
                phone = true,
                desktop = false,
                onBeforeChange = {},
                externalColumns = 3,
                onSelect = { choices.add(it) },
            )
            SideEffect { grid = presentation }
        }
        runOnIdle {
            grid.zoom(inward = false)
            grid.zoom(inward = false)
            grid.zoom(inward = true)
            assertEquals(listOf(4, 6, 4), choices)
        }
    }

    @Test
    fun `large text starts with three columns and pinch choice restores with the viewport`() = runComposeUiTest {
        var state by mutableStateOf(initialState())
        var visible by mutableStateOf(true)
        var label3 = ""
        var label4 = ""
        var label6 = ""
        val choices = mutableListOf<Int>()
        setContent {
            val savedSections = rememberSaveableStateHolder()
            val three = stringResource(Res.string.feed_density_columns, 3)
            val four = stringResource(Res.string.feed_density_columns, 4)
            val six = stringResource(Res.string.feed_density_columns, 6)
            SideEffect {
                label3 = three
                label4 = four
                label6 = six
            }
            val density = Density(LocalDensity.current.density, fontScale = 2f)
            CompositionLocalProvider(LocalDensity provides density) {
                PixroostTheme(formFactor = PixroostFormFactor.Mobile) {
                    if (visible) {
                        savedSections.SaveableStateProvider("feed") {
                            Box(Modifier.size(360.dp, 600.dp)) {
                                LibraryScreen(
                                    state, {}, {}, {}, {},
                                    thumbnail = { item, modifier -> Spacer(modifier.testTag("media-${item.assetId}")) },
                                    onViewport = { anchor, _ -> state = state.copy(anchor = anchor) },
                                    onSelectDensity = { choices.add(it) },
                                    windowWidthDp = 360.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
        val grid = onNode(hasScrollToIndexAction())
        grid.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, runOnIdle { label3 }))
        val first = onNodeWithTag("media-1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val third = onNodeWithTag("media-3", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, third.top)
        grid.performScrollToIndex(44)
        val anchor = runOnIdle { assertNotNull(state.anchor) }
        val tag = "media-${anchor.cursor.assetId}"
        val before = onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        grid.pinchToSmallerTiles()
        grid.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, runOnIdle { label4 }))
        val after = onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        assertEquals(before, after, absoluteTolerance = 1f)
        runOnIdle { visible = false }
        onNodeWithTag(tag, useUnmergedTree = true).assertDoesNotExist()
        runOnIdle { visible = true }
        grid.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, runOnIdle { label4 }))
        val restored = onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        assertEquals(after, restored, absoluteTolerance = 1f)
        grid.pinchToSmallerTiles()
        grid.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, runOnIdle { label6 }))
        runOnIdle { assertEquals(listOf(4, 6), choices) }
    }

    private fun initialState() = LibraryFeedState(
        groups = listOf(LibraryDateGroup(FeedTestData.february, List(300) { FeedTestData.item(it + 1L) })),
        loading = false,
    )

    private fun SemanticsNodeInteraction.pinchToSmallerTiles() = performTouchInput {
        pinch(
            Offset(width * .2f, height * .6f),
            Offset(width * .4f, height * .6f),
            Offset(width * .8f, height * .6f),
            Offset(width * .6f, height * .6f),
        )
    }
}
