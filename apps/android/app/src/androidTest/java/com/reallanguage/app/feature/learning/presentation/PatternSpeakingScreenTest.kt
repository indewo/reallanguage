package com.reallanguage.app.feature.learning.presentation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.feature.learning.domain.LockedSpeakingPattern
import com.reallanguage.app.feature.learning.domain.PatternPracticeExample
import org.junit.Rule
import org.junit.Test
import org.junit.Before

class PatternSpeakingScreenTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test fun unavailableExampleUsesRemainingPatternThenTheSelectedStudyPlan() {
        val actions = mutableListOf<PatternSpeakingAction>()
        val pattern = LockedSpeakingPattern("p1", "s1", "structure", "说明")
        val state = androidx.compose.runtime.mutableStateOf(PatternSpeakingUiState(
            FixedLearningChapter("c1", 1, listOf(FixedLearningSentence("s1", "Original sentence.", "原句。", true))),
            "s1", listOf(pattern, pattern.copy(patternId = "p2")), stage = PatternSpeakingStage.UNAVAILABLE,
        ))
        composeRule.setContent {
            RlTheme {
                androidx.compose.runtime.CompositionLocalProvider(LocalStudyNextLabel provides "进入场景回应") {
                    PatternSpeakingScreen(state.value, actions::add)
                }
            }
        }
        composeRule.onNodeWithText("进入完整书写").assertDoesNotExist()
        composeRule.onNodeWithText("下一句式").assertIsEnabled().performClick()
        composeRule.runOnIdle { state.value = state.value.copy(patternIndex = 1, processedPatternIds = setOf("p1")) }
        composeRule.onNodeWithText("进入场景回应").assertIsEnabled().performClick()
        assertEquals(List(2) { PatternSpeakingAction.ContinueWithoutPatternRequested }, actions)
    }

    @Test fun readingAnExampleEndsItsRecordingWithoutSubmittingASceneResponse() {
        val actions = mutableListOf<PatternSpeakingAction>()
        val state = PatternSpeakingUiState(
            FixedLearningChapter("c1", 1, listOf(FixedLearningSentence("s1", "Original sentence.", "原句。", true))),
            "s1", listOf(LockedSpeakingPattern("p1", "s1", "structure", "说明")),
            stage = PatternSpeakingStage.READING,
            examples = listOf(PatternPracticeExample("e1", "具体场景", "Question?", "Answer.", "回答。")),
            readingExampleId = "e1",
            recording = true,
        )
        composeRule.setContent { RlTheme { PatternSpeakingScreen(state, actions::add) } }
        composeRule.onNodeWithText("回应完毕").assertDoesNotExist()
        composeRule.onNodeWithText("录完了").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf(PatternSpeakingAction.ReadingFinished("e1")), actions)
    }

    @Test
    fun failedResponseRevealsItsErrorWithoutManualScrolling() {
        val state = androidx.compose.runtime.mutableStateOf(PatternSpeakingUiState(
            FixedLearningChapter("c1", 1, listOf(FixedLearningSentence("s1", "Original sentence.", "原句。", true))),
            "s1", listOf(LockedSpeakingPattern("p1", "s1", "without [noun]", "不加……")),
            stage = PatternSpeakingStage.RESPONDING,
            examples = listOf(PatternPracticeExample("e1", "在咖啡馆点单。", "You want to order an iced Americano without sugar.", "Can I get an iced Americano without sugar?", "我可以要一杯不加糖的冰美式咖啡吗？")),
            recording = true,
        ))
        composeRule.setContent { RlTheme { PatternSpeakingScreen(state.value, {}) } }
        composeRule.runOnIdle { state.value = state.value.copy(recording = false, failureMessageVisible = true) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("本次无法可靠反馈，请重读。").assertIsDisplayed()
        composeRule.onNodeWithText("重新回应").assertIsDisplayed().assertIsEnabled()
    }

    @Before fun useProductionLandscapeOrientation() {
        composeRule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        composeRule.waitUntil(5_000) {
            composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
    }

    @Test fun savedPracticeFailureShowsTargetsAndOffersOnlyProgressRetry() {
        val actions = mutableListOf<PatternSpeakingAction>()
        val state = PatternSpeakingUiState(
            FixedLearningChapter("c1", 1, listOf(FixedLearningSentence("s1", "Original sentence.", "原句。", true))),
            "s1", listOf(LockedSpeakingPattern("p1", "s1", "structure", "说明")),
            stage = PatternSpeakingStage.RESPONDING,
            examples = listOf(PatternPracticeExample("e1", "具体场景", "Question?", "Visible target answer.", "固定回答中文。")),
            progressFailed = true,
        )
        composeRule.setContent { RlTheme { PatternSpeakingScreen(state, actions::add) } }
        composeRule.onNodeWithTag("pattern-exercise-paper").assertIsDisplayed()
        composeRule.onNodeWithText("Visible target answer.").assertIsDisplayed()
        composeRule.onNodeWithText("固定回答中文。").assertIsDisplayed()
        composeRule.onNodeWithText("重试保存").assertIsDisplayed().performClick()
        assertEquals(listOf(PatternSpeakingAction.RetryProgressRequested), actions)
    }

    @Test fun generationFailureShowsRetryAndExplicitSkipWithoutAnEmptyScene() {
        val actions = mutableListOf<PatternSpeakingAction>()
        val state = PatternSpeakingUiState(
            FixedLearningChapter("c1", 1, listOf(FixedLearningSentence("s1", "The project is nearing completion.", "项目即将完成。", true))),
            "s1", listOf(LockedSpeakingPattern("p1", "s1", "is nearing completion", "即将完成")),
            failureMessageVisible = true,
        )
        composeRule.setContent {
            RlTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalStudySkipAction provides {},
                    LocalStudyPartialSkip provides { it() },
                ) {
                    PatternSpeakingScreen(state, actions::add)
                }
            }
        }
        composeRule.onNodeWithTag("pattern-speaking-scene-progress").assertDoesNotExist()
        composeRule.onNodeWithText("具体回应").assertDoesNotExist()
        composeRule.onNodeWithText("静音").assertDoesNotExist()
        composeRule.onNodeWithText("重试生成").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("跳过本步").assertIsDisplayed().performClick()
        assertEquals(listOf(PatternSpeakingAction.RetryLoadingRequested, PatternSpeakingAction.ContinueWithoutPatternRequested), actions)
    }

    @Test
    fun lastSceneKeepsPartialSkipAndDisablesItUntilRecordingStops() {
        val actions = mutableListOf<PatternSpeakingAction>()
        val state = PatternSpeakingUiState(
            FixedLearningChapter("c1", 1, listOf(FixedLearningSentence("s1", "Original sentence.", "原句。", true))),
            "s1", listOf(LockedSpeakingPattern("p1", "s1", "structure", "说明")),
            stage = PatternSpeakingStage.RESPONDING,
            examples = listOf(PatternPracticeExample("e1", "最后一个场景", "Question?", "Visible target answer.", "固定回答中文。")),
            recording = true,
        )
        val live = androidx.compose.runtime.mutableStateOf(state)
        composeRule.setContent {
            RlTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalStudySkipAction provides { error("Only the current scene may be skipped") },
                    LocalStudyPartialSkip provides { it() },
                ) {
                    PatternSpeakingScreen(live.value, actions::add)
                }
            }
        }
        composeRule.onNodeWithText("正在收音").assertIsDisplayed()
        composeRule.onNodeWithText("跳过本步").assertIsDisplayed().assertIsNotEnabled()
        composeRule.runOnIdle { live.value = state.copy(recording = false) }
        composeRule.onNodeWithText("跳过本步").assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(listOf(PatternSpeakingAction.SkipSceneRequested), actions)
    }

    @Test
    fun showsSceneResponseWorkspaceAndDispatchesFinish() {
        val actions = mutableListOf<PatternSpeakingAction>()
        val examples = listOf(
            PatternPracticeExample("e1", "场景一", "Question one?", "Answer one.", "回答一。"),
            PatternPracticeExample(
                "e2",
                "你一直想向主管提出一个建议，今天终于准备开口。",
                "What did you finally decide to do?",
                "I worked up the courage to share my suggestion.",
                "我鼓起勇气分享了自己的建议。",
            ),
            PatternPracticeExample("e3", "场景三", "Question three?", "Answer three.", "回答三。"),
        )
        val state = PatternSpeakingUiState(
            chapter = FixedLearningChapter(
                "c1",
                1,
                listOf(
                    FixedLearningSentence(
                        "s1",
                        "But in the end, I worked up the courage to explain my idea clearly.",
                        "但最后还是鼓起勇气把想法讲清楚了。",
                        true,
                    ),
                ),
            ),
            currentFocusSentenceId = "s1",
            lockedPatterns = listOf(
                LockedSpeakingPattern(
                    "p1",
                    "s1",
                    "work up the courage to + 动词",
                    "鼓起勇气做某事",
                ),
            ),
            stage = PatternSpeakingStage.RESPONDING,
            examples = examples,
            responseIndex = 1,
            recording = true,
            transcript = "I worked up the courage to share my suggestion.",
        )

        composeRule.setContent { RlTheme { PatternSpeakingScreen(state, actions::add) } }

        composeRule.onNodeWithTag("pattern-speaking-workspace").assertIsDisplayed()
        composeRule.onNodeWithTag("pattern-speaking-scene-progress").assertIsDisplayed()
        composeRule.onNodeWithText("What did you finally decide to do?").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("正在收音").assertIsDisplayed()
        composeRule.onNodeWithText("回应完毕").assertIsDisplayed().performClick()
        assert(actions == listOf(PatternSpeakingAction.FinishResponseRequested))
    }
}
