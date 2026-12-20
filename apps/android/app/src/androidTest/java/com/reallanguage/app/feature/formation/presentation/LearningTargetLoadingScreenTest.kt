package com.reallanguage.app.feature.formation.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.presentation.TutorHost
import com.reallanguage.app.feature.learning.presentation.ExerciseHint
import com.reallanguage.app.feature.formation.domain.LearningTargetExtractionStage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Drive the production UI with controlled progress events. No chargeable requests are issued. */
class LearningTargetLoadingScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun currentStageControlsTheSpinnerProgressAndRecoveryAction() {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            configureFocusedLearningWindow(it.window)
        }
        compose.waitUntil(5_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        val state = mutableStateOf(LearningTargetLoadingUiState(processing = true))
        val actions = mutableListOf<LearningTargetLoadingAction>()
        compose.setContent { RlTheme { TutorHost(1, ExerciseHint("整理", quiet = true), integrated = true) { LearningTargetLoadingScreen(state.value, actions::add) } } }
        compose.onNodeWithText("已完成").assertDoesNotExist()
        compose.onNodeWithTag("target-loading-spinner").assertIsDisplayed()
        LearningTargetExtractionStage.entries.forEachIndexed { index, stage ->
            compose.runOnIdle { state.value = LearningTargetLoadingUiState(processing = true, stage = stage) }
            compose.onNodeWithText("${index + 1} / 3").assertIsDisplayed()
            compose.onNodeWithTag("target-loading-spinner").assertIsDisplayed()
            compose.onNodeWithText("正在整理").assertIsDisplayed()
            compose.onAllNodesWithText("已完成").assertCountEquals(index)
            compose.onAllNodesWithText("待处理").assertCountEquals(2 - index)
            compose.onNodeWithText("返回修改表达").assertDoesNotExist()
        }
        compose.runOnIdle { state.value = state.value.copy(processing = false, failed = true) }
        compose.onNodeWithTag("target-loading-spinner").assertDoesNotExist()
        compose.onNodeWithText("未完成").assertIsDisplayed()
        compose.onNodeWithText("未能完成整理").assertIsDisplayed()
        compose.onNodeWithText("重试").performClick()
        compose.runOnIdle { state.value = state.value.copy(stage = LearningTargetExtractionStage.EXTRACTING_TARGETS,
            reconciliationRequired = true) }
        compose.onNodeWithText("2 / 3").assertIsDisplayed()
        compose.onNodeWithText("已完成").assertIsDisplayed()
        compose.onNodeWithText("费用待核对").assertIsDisplayed()
        compose.onNodeWithText("重试").assertDoesNotExist()
        compose.onNodeWithText("检查恢复状态").performClick()
        compose.onNodeWithText("返回修改表达").performClick()
        assertEquals(listOf(LearningTargetLoadingAction.RetryRequested, LearningTargetLoadingAction.RetryRequested,
            LearningTargetLoadingAction.BackRequested), actions)
    }
}
