package com.reallanguage.app.feature.formation.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextLayoutResult
import com.reallanguage.app.feature.scene.presentation.SceneSheetTest
import org.junit.Assert.*
import org.junit.Test

class FormationProcessReferenceFitTest : SceneSheetTest() {
    private fun bounds(tag: String) = compose.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    @Test fun englishWaitBecomesRetryWithoutMovingTheGuideOrReadingOutTheDraft() {
        val state = mutableStateOf(EnglishGenerationUiState(processing = true))
        val actions = mutableListOf<EnglishGenerationAction>()
        show { EnglishGenerationScreen(state.value, actions::add) }
        val guide = bounds("tutor-pane")
        assertTrue(guide.right <= bounds("preparation-progress").left)
        compose.onNodeWithTag("tutor-voice").assertDoesNotExist()
        compose.runOnIdle { state.value = EnglishGenerationUiState(failed = true) }
        compose.onNodeWithTag("preparation-progress").assertDoesNotExist()
        assertEquals(guide, bounds("tutor-pane"))
        compose.onNodeWithText("重试").assertIsDisplayed().performClick()
        compose.onNodeWithText("返回重点句选择").assertIsDisplayed().performClick()
        assertEquals(listOf(EnglishGenerationAction.RetryRequested, EnglishGenerationAction.ReturnToSelectionRequested), actions)
    }

    @Test fun targetProgressAndRecoveryActionsFitOnTheSheet() {
        show { LearningTargetLoadingScreen(LearningTargetLoadingUiState(failed = true), {}) }
        val guide = bounds("tutor-pane")
        val paper = bounds("learning-context-paper")
        val retry = compose.onNodeWithText("重试").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(retry.top >= paper.bottom)
        assertTrue(guide.left >= paper.left && guide.top >= paper.top && guide.bottom <= paper.bottom)
        var last = paper.top
        for (label in listOf("未能完成整理", "分析重点句", "提取词汇与句式", "整理学习目标")) {
            val node = compose.onNodeWithText(label).assertIsDisplayed()
            val rect = node.fetchSemanticsNode().boundsInRoot
            assertTrue("$label must be in its own row", rect.left >= guide.right && rect.top >= last && rect.bottom <= paper.bottom)
            last = rect.bottom
            val layouts = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            // Intrinsic measurement may reserve more width than the painted text.
            val layout = layouts.single()
            assertEquals(label, layout.layoutInput.text.text)
            assertFalse("$label truncated", layout.multiParagraph.didExceedMaxLines)
            repeat(layout.lineCount) { line ->
                assertFalse("$label ellipsized", layout.isLineEllipsized(line))
                assertTrue("$label clipped", layout.getLineLeft(line) >= -1f &&
                    layout.getLineRight(line) <= rect.width + 1f &&
                    layout.getLineBottom(line) <= rect.height + 1f)
            }
        }
        compose.onNodeWithTag("learning-round-hole-strip", useUnmergedTree = true).assertIsDisplayed()
    }
}
