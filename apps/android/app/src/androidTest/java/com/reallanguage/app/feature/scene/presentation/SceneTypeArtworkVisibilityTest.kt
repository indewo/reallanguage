package com.reallanguage.app.feature.scene.presentation

import androidx.compose.ui.test.*
import com.reallanguage.app.feature.scene.domain.SceneContentType
import com.reallanguage.app.feature.scene.domain.SceneStart
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneTypeArtworkVisibilityTest : SceneSheetTest() {
    @Test fun copyAndSelectionFitBesideTheGuideAndLongTopicsCanBeReopened() {
        val topic = "向同事解释项目延期，商量下周的上线计划。".repeat(8)
        show {
            SceneTypeScreen(SceneTypeUiState(SceneStart.DirectDescription(topic), SceneContentType.DIALOGUE), {})
        }
        compose.onNodeWithTag("scene-type-dialogue").assertIsSelected()
        compose.onNodeWithTag("scene-type-article").assertIsNotSelected()
        val portrait = compose.onNodeWithTag("tutor-portrait").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        for (type in listOf("dialogue", "article")) {
            compose.onNodeWithTag("scene-type-$type").performScrollTo()
            fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val card = bounds("scene-type-$type")
            val title = bounds("scene-type-$type-title")
            val summary = bounds("scene-type-$type-summary")
            assertTrue(card.left >= portrait.right && title.bottom <= summary.top)
            assertTrue(title.top >= card.top && summary.bottom <= card.bottom)
        }
        compose.onNodeWithContentDescription("展开场景").performScrollTo().performClick()
        compose.onNodeWithText(topic, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("收起场景").performScrollTo().performClick()
        compose.onNodeWithTag("scene-type-dialogue").assertIsSelected()
    }
}
