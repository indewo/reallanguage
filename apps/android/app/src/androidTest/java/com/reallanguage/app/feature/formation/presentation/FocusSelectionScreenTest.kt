package com.reallanguage.app.feature.formation.presentation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.formation.domain.SemanticUnit
import com.reallanguage.app.feature.learning.presentation.ExerciseHint
import com.reallanguage.app.feature.learning.presentation.TutorHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FocusSelectionScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun selectionInstructionsStayBesideTheListAndOutsideTheFooter() {
        val hint = "挑一到三句你最想学会说的话。"
        composeRule.setContent {
            RlTheme {
                TutorHost("focus", ExerciseHint(hint), integrated = true) {
                    FocusSelectionScreen(FocusSelectionUiState(listOf(SemanticUnit("u1", 0, "我今天很忙。"))), {})
                }
            }
        }
        composeRule.onNodeWithText(hint).assertIsDisplayed()
        val tutor = composeRule.onNodeWithTag("tutor-pane").fetchSemanticsNode().boundsInRoot
        val list = composeRule.onNodeWithTag("focus_sentence_list").fetchSemanticsNode().boundsInRoot
        val footer = composeRule.onNodeWithTag("focus_confirm").fetchSemanticsNode().boundsInRoot
        assertTrue(tutor.right <= list.left)
        assertTrue(list.bottom <= footer.top && tutor.bottom <= footer.top)
    }

    @Test
    fun showsEveryUnitAndMarksRecommendationWithoutPreselection() {
        val state = FocusSelectionUiState(
            units = listOf(
                SemanticUnit("u1", 0, "推荐句。", "表达自然"),
                SemanticUnit("u2", 1, "普通句。"),
            ),
        )
        composeRule.setContent { RlTheme { FocusSelectionScreen(state, {}) } }

        composeRule.onNodeWithText("推荐句。").assertIsDisplayed()
        composeRule.onNodeWithText("普通句。").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("AI 推荐").assertIsDisplayed()
        composeRule.onNodeWithText("已选 0/3").assertIsDisplayed()
        composeRule.onNodeWithText("确定选择内容").assertIsNotEnabled()
        composeRule.onNodeWithTag("learning-heading-title").assertIsDisplayed()
        composeRule.onNodeWithTag("focus_sentence_list").assertIsDisplayed()
        composeRule.onNodeWithTag("focus_counter").assertIsDisplayed()
        composeRule.onNodeWithTag("focus_confirm").assertIsDisplayed()
    }

    @Test
    fun sentenceAndBackRegionsKeepTheirActions() {
        val actions = mutableListOf<FocusSelectionAction>()
        val state = FocusSelectionUiState(
            units = listOf(SemanticUnit("u1", 0, "推荐句。", "表达自然")),
        )
        composeRule.setContent { RlTheme { FocusSelectionScreen(state, actions::add) } }

        composeRule.onNodeWithTag("focus_sentence_u1").performClick()
        composeRule.onNodeWithTag("editorial-page-back").performClick()

        assertEquals(listOf(FocusSelectionAction.UnitToggled("u1"), FocusSelectionAction.BackRequested), actions)
    }

    @Test
    fun longFullContentRemainsReachable() {
        val state = FocusSelectionUiState(
            units = (1..9).map { SemanticUnit("u$it", it - 1, "第${it}句。") },
        )
        composeRule.setContent { RlTheme { FocusSelectionScreen(state, {}) } }
        composeRule.onNodeWithText("第9句。").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("focus_confirm").assertIsDisplayed()
    }

    @Test
    fun compactViewportKeepsCountContentAndConfirmReachable() {
        val state = FocusSelectionUiState(
            units = (1..6).map { SemanticUnit("u$it", it - 1, "第${it}句需要完整显示。") },
        )
        composeRule.setContent {
            RlTheme {
                Box(Modifier.size(width = 600.dp, height = 360.dp)) {
                    FocusSelectionScreen(state, {})
                }
            }
        }

        composeRule.onNodeWithTag("focus_counter").assertIsDisplayed()
        composeRule.onNodeWithTag("focus_confirm").assertIsDisplayed()
        composeRule.onNodeWithText("第6句需要完整显示。").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("focus_confirm").assertIsDisplayed()
    }

    @Test
    fun multilineSentenceGrowsInsteadOfClippingText() {
        val state = FocusSelectionUiState(units = listOf(
            SemanticUnit("long", 0, "这是需要完整显示、不能裁切的长句。".repeat(20)),
        ))
        composeRule.setContent { RlTheme { FocusSelectionScreen(state, {}) } }
        composeRule.onNodeWithTag("focus_sentence_long").assertHeightIsAtLeast(100.dp)
    }
}
