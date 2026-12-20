package com.reallanguage.app.feature.scene.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextLayoutResult
import com.reallanguage.app.feature.scene.domain.PublicSceneTemplates
import com.reallanguage.app.feature.scene.domain.RecentSceneRecommendation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneHomeContentVisibilityTest : SceneSheetTest() {
    @Test fun referenceHeaderAndTemplateRowsHaveCompleteGlyphsAndSelectExactTemplate() = verifyTemplates(false)
    @Test fun shortDoubleFontHeaderAndTemplateRowsRemainReadableAndSelectable() = verifyTemplates(true)
    @Test fun referenceDirectEntryOpensDedicatedDescriptionPage() = verifyDirectEntry(false)
    @Test fun shortDoubleFontDirectEntryRemainsReadableAndActionable() = verifyDirectEntry(true)

    @Test fun loadingOrEmptyRecommendationsNeverFlashAFalseEmptyRecommendation() {
        val state = mutableStateOf(SceneHomeUiState())
        show { SceneHomeScreen(state.value, {}) }
        for (loading in listOf(true, false)) {
            compose.runOnIdle { state.value = state.value.copy(loadingRecommendations = loading) }
            compose.onNodeWithTag("scene-home-recommendations").assertDoesNotExist()
            compose.onNodeWithTag("scene-home-recommendation-empty").assertDoesNotExist()
            compose.onNodeWithTag("scene-home-templates").assertIsDisplayed()
            compose.onNodeWithTag("scene-home-template-work").assertIsDisplayed().assertHasClickAction()
        }
    }

    @Test fun recentRecommendationsOpenDirectlyWithoutSelectionState() {
        val actions = render(short = false)
        compose.onNodeWithTag("scene-home-recommendation-0").assertHasClickAction().performClick()
        compose.waitForIdle()
        assertEquals(listOf(SceneHomeAction.RecommendationSelected("recent-app")), actions)
        compose.onNodeWithTag("scene-home-recommendation-selected").assertDoesNotExist()
    }

    private fun verifyTemplates(short: Boolean) {
        val actions = render(short)
        assertFullText("AI 设定场景")
        val guide = compose.onNodeWithTag("tutor-pane").fetchSemanticsNode().boundsInRoot
        val direct = compose.onNodeWithTag("scene-home-direct-panel").fetchSemanticsNode().boundsInRoot
        PublicSceneTemplates.forEach { template ->
            val button = compose.onNodeWithTag("scene-home-template-${template.templateId}")
                .performScrollTo().assertIsDisplayed().assertHasClickAction()
            val target = button.fetchSemanticsNode()
            assertTrue("Keep a real 48dp template target", target.layoutInfo.height >= 48 * target.layoutInfo.density.density - 1)
            assertTrue("No overlap with guide or footer", target.boundsInRoot.left >= guide.right && target.boundsInRoot.bottom <= direct.top)
            assertFullText(template.titleZh)
            button.performTouchInput { click() }
            compose.waitForIdle()
            assertEquals(PublicSceneTemplates.take(actions.size).map { SceneHomeAction.TemplateSelected(it.templateId) }, actions)
        }
        assertEquals(PublicSceneTemplates.map { SceneHomeAction.TemplateSelected(it.templateId) }, actions)
        assertEquals("Guide must stay anchored", guide, compose.onNodeWithTag("tutor-pane").fetchSemanticsNode().boundsInRoot)
        assertEquals("Action must stay anchored", direct, compose.onNodeWithTag("scene-home-direct-panel").fetchSemanticsNode().boundsInRoot)
    }

    private fun assertFullText(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        val node = compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val result = layouts.single()
        val semantics = node.fetchSemanticsNode()
        val origin = semantics.layoutInfo.coordinates.localToRoot(Offset.Zero)
        val visible = semantics.boundsInRoot
        // A wrap-content Text can have a paragraph wider than its actual glyphs.
        // Verify every line against both the measured text and its clipped viewport.
        val details = "[$text] size=${result.size}, visible=$visible, origin=$origin"
        assertEquals(details, text, result.layoutInput.text.text)
        assertEquals(details, text.length, result.getLineEnd(result.lineCount - 1))
        assertTrue(details, !result.multiParagraph.didExceedMaxLines)
        repeat(result.lineCount) { line ->
            val left = result.getLineLeft(line)
            val right = result.getLineRight(line)
            val top = result.getLineTop(line)
            val bottom = result.getLineBottom(line)
            val diagnostic = "$details line=$line edges=$left,$top,$right,$bottom"
            assertTrue(diagnostic, !result.isLineEllipsized(line))
            assertTrue(diagnostic, left >= -1f && right <= result.size.width + 1f &&
                top >= -1f && bottom <= result.size.height + 1f)
            assertTrue(diagnostic, origin.x + left >= visible.left - 1f &&
                origin.x + right <= visible.right + 1f && origin.y + top >= visible.top - 1f &&
                origin.y + bottom <= visible.bottom + 1f)
        }
    }

    private fun verifyDirectEntry(short: Boolean) {
        val actions = render(short)
        assertFullText("直接描述你的场景")
        compose.onNodeWithTag("scene-home-direct-panel").assertHasClickAction().performClick()
        compose.waitForIdle()
        assertEquals(listOf(SceneHomeAction.DirectDescriptionRequested), actions)
    }

    private fun render(short: Boolean): MutableList<SceneHomeAction> {
        val actions = mutableListOf<SceneHomeAction>()
        val state = SceneHomeUiState(loadingRecommendations = false, recommendations = listOf(
            RecentSceneRecommendation("recent-app", "确认通话是否正常", "近期内容", listOf("source")),
        ))
        show(short) { SceneHomeScreen(state, actions::add) }
        return actions
    }
}
