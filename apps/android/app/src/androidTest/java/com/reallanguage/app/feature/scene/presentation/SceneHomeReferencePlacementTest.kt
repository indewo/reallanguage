package com.reallanguage.app.feature.scene.presentation

import androidx.compose.ui.test.*
import com.reallanguage.app.feature.scene.domain.RecentSceneRecommendation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneHomeReferencePlacementTest : SceneSheetTest() {
    @Test fun teacherAndChoicesShareThePaperAndLeaveTheFooterClear() {
        show { SceneHomeScreen(SceneHomeUiState(), {}) }
        fun bounds(tag: String) = compose.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val paper = bounds("learning-context-paper")
        val guide = bounds("tutor-pane")
        val choices = bounds("scene-home-choices")
        val direct = bounds("scene-home-direct-panel")
        val title = bounds("learning-heading-title")
        assertTrue(guide.width / paper.width in 0.22f..0.36f)
        assertTrue(guide.left >= paper.left && guide.right <= choices.left && choices.right <= paper.right)
        assertTrue(guide.top >= paper.top && choices.bottom <= paper.bottom)
        assertTrue(title.bottom <= paper.top && direct.top >= paper.bottom)
        assertEquals("Title remains centred on the full page", paper.center.x, title.center.x, 3f)
    }

    @Test fun oneRecommendationKeepsTheSameGridSlotAsTemplates() {
        show { SceneHomeScreen(state(1), {}) }
        val first = compose.onNodeWithTag("scene-home-recommendation-0").assertIsDisplayed().fetchSemanticsNode()
        val template = compose.onNodeWithTag("scene-home-template-work").fetchSemanticsNode()
        assertEquals(template.layoutInfo.width.toFloat(), first.layoutInfo.width.toFloat(), 1f)
        compose.onNodeWithTag("scene-home-recommendation-1").assertDoesNotExist()
    }

    @Test fun fourRecommendationsHaveMatchingWidthsAndOpenTheRightItem() {
        val actions = mutableListOf<SceneHomeAction>()
        show { SceneHomeScreen(state(4), actions::add) }
        val template = compose.onNodeWithTag("scene-home-template-work").fetchSemanticsNode()
        repeat(4) { i ->
            val ticket = compose.onNodeWithTag("scene-home-recommendation-$i").performScrollTo().assertIsDisplayed()
            assertEquals(template.layoutInfo.width.toFloat(), ticket.fetchSemanticsNode().layoutInfo.width.toFloat(), 1f)
            ticket.performClick()
        }
        assertEquals((0..3).map { SceneHomeAction.RecommendationSelected("recent-$it") }, actions)
    }

    private fun state(count: Int) = SceneHomeUiState(
        loadingRecommendations = false,
        recommendations = listOf("面试结束后的复盘", "和新同事第一次见面", "餐厅提出特殊需求", "机场行李出现问题")
            .take(count).mapIndexed { index, title ->
                RecentSceneRecommendation("recent-$index", title, "近期内容", listOf("source-$index"))
            },
    )
}
