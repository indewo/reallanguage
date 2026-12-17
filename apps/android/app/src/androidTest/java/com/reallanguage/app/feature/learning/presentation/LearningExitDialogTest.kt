package com.reallanguage.app.feature.learning.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.domain.OrdinaryLearningCheckpoint
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Exercise the actual dialog in isolation. The host handles confirmation and checkpoint writes. */
class LearningExitDialogTest {
    @get:Rule val composeRule = createComposeRule()
    private val choices = linkedMapOf(
        "learning-exit-continue" to LearningExitAction.ContinueLearningRequested,
        "learning-exit-pause" to LearningExitAction.PauseLearningRequested,
        "learning-exit-abandon" to LearningExitAction.AbandonChapterRequested,
    )

    @Test fun eachChoiceDispatchesOnlyItsOwnIntent() {
        val actions = mutableListOf<LearningExitAction>()
        composeRule.setContent {
            RlTheme {
                LearningExitDialog(LearningExitUiState(OrdinaryLearningCheckpoint("c1", "LR-09", "round-2")),
                    actions::add)
            }
        }
        choices.forEach { (tag, action) ->
            reachable(tag).assertIsEnabled().performTouchInput { click(center) }
            composeRule.runOnIdle {
                assertEquals(listOf(action), actions)
                actions.clear()
            }
        }
    }

    @Test fun pendingCheckpointBlocksAllActionsAndFailureMakesEveryChoiceReachableAgain() {
        val actions = mutableListOf<LearningExitAction>()
        val state = mutableStateOf(LearningExitUiState(OrdinaryLearningCheckpoint("c1", "LR-09", "round-2"),
            saving = true))
        composeRule.setContent { RlTheme { LearningExitDialog(state.value, actions::add) } }
        choices.keys.forEach { tag ->
            reachable(tag).assertIsNotEnabled().performTouchInput { click(center) }
        }
        composeRule.runOnIdle {
            assertEquals(emptyList<LearningExitAction>(), actions)
            state.value = state.value.copy(saving = false, saveFailed = true)
        }
        val error = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.learning_exit_save_failed)
        scrollIfNeeded(composeRule.onNodeWithText(error)).assertIsDisplayed()
        choices.keys.forEach { tag -> reachable(tag).assertIsEnabled().performClick() }
        composeRule.runOnIdle { assertEquals(choices.values.toList(), actions) }
    }

    private fun reachable(tag: String) = scrollIfNeeded(composeRule.onNodeWithTag(tag))
        .assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)

    private fun scrollIfNeeded(node: SemanticsNodeInteraction): SemanticsNodeInteraction {
        if (hasAnyAncestor(hasScrollAction()).matches(node.fetchSemanticsNode())) node.performScrollTo()
        return node
    }
}
