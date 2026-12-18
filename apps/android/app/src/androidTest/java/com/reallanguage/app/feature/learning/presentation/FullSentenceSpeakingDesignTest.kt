package com.reallanguage.app.feature.learning.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.test.platform.app.InstrumentationRegistry
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.core.designsystem.RlPaperBackground
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.feature.learning.domain.SpeakingEvaluationDecision
import com.reallanguage.app.feature.learning.domain.normalizedEnglishTypography
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The illustration and the resident tutor share this stage. Ignore the unrelated header progress. */
internal fun fullSpeakingAttempt(mode: String, round: Int) =
    hasTestTag("full-sentence-attempt-module") and hasAnyDescendant(hasText(mode)) and
        hasAnyDescendant(hasText("$round / 5"))

internal fun saveSpeakingSnapshot(name: String, capture: () -> Bitmap) {
    if (InstrumentationRegistry.getArguments().getString("speakingDesignSnapshots") != "true") return
    val app = InstrumentationRegistry.getInstrumentation().targetContext
    val bitmap = capture()
    try {
        check(bitmap.width > bitmap.height)
        val folder = File(app.filesDir, "visual-qa/full-speaking")
        check(folder.isDirectory || folder.mkdirs())
        File(folder, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    } finally {
        bitmap.recycle()
    }
}

/**
 * Fixed UI states for reviewing the Android implementation against the approved HTML.
 * No microphone, cloud inference, accounts, learning records or model results are used.
 * Opt in with -e speakingDesignSnapshots true, then copy files/visual-qa/full-speaking via run-as.
 */
class FullSentenceSpeakingDesignTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val actions = mutableListOf<FullSentenceSpeakingAction>()
    private var skippedSteps = 0
    private var skippedRounds = 0
    private val current = mutableStateOf(fixture())

    @Before fun showScreen() {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            configureFocusedLearningWindow(it.window)
        }
        compose.waitUntil(5_000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        compose.setContent {
            RlTheme { RlPaperBackground {
                CompositionLocalProvider(
                    LocalLearningExitAction provides {},
                    LocalStudySkipAction provides { skippedSteps++ },
                    LocalStudyPartialSkip provides { proceed -> skippedRounds++; proceed() },
                    LocalStudyProgress provides StudyProgressState("开口表达", 5, 8),
                ) {
                    FullSentenceSpeakingScreen(current.value, actions::add)
                }
            } }
        }
    }

    @Test fun bilingualAndEnglishOnlyRoundsExposeOnlyTheExpectedPrompts() {
        val first = fixture()
        compose.onNode(fullSpeakingAttempt("中英跟读", 1), useUnmergedTree = true).assertIsDisplayed()
        shown(PROMPT, MEANING, "开始跟读", "听原句", "跳过本步")
        compose.onNodeWithText("查看英文译文").assertDoesNotExist()
        snapshot("01-follow")
        tap("开始跟读")
        assertEquals(FullSentenceSpeakingAction.StartRequested, actions.single())
        show(first.copy(recording = true))
        shown("录音中", "录完了")
        compose.onNodeWithTag("full-sentence-recording-status").assertIsDisplayed()
        snapshot("02-recording")
        show(first.copy(trainingCanContinue = true, feedbackZh = "读得很准！", feedbackTranscript = PROMPT))
        shown("继续", "读得很准！")
        snapshot("03-feedback")
        show(first.copy(attemptIndex = 1, trainingCanContinue = true, feedbackZh = "句尾漏了 at six。",
            feedbackTranscript = "Could you pick me up?"))
        shown("继续")
        snapshot("04-correction")
        show(first.copy(attemptIndex = 2))
        compose.onNode(fullSpeakingAttempt("英文朗读", 3), useUnmergedTree = true).assertIsDisplayed()
        shown(PROMPT, "开始朗读")
        compose.onNodeWithText(MEANING).assertDoesNotExist()
        snapshot("05-read")
    }

    @Test fun skipDistinguishesTrainingRoundsFromTheFinalStep() {
        tap("跳过本步")
        assertEquals(listOf(FullSentenceSpeakingAction.SkipTrainingRequested), actions)
        assertEquals(1, skippedRounds)
        assertEquals(0, skippedSteps)
        show(fixture().copy(attemptIndex = 4))
        tap("跳过本步")
        assertEquals(1, skippedSteps)
        assertEquals(1, skippedRounds)
        assertEquals(1, actions.size)
    }

    @Test fun independentRetellingKeepsSpeechDistinctFromTheReference() {
        val independent = fixture().copy(attemptIndex = 4)
        show(independent)
        compose.onNode(fullSpeakingAttempt("独立复述", 5), useUnmergedTree = true).assertIsDisplayed()
        shown(MEANING, "查看英文译文", "开始复述")
        compose.onNodeWithText(PROMPT).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        snapshot("06-retell")
        show(independent.copy(recording = true))
        compose.onNodeWithTag("full-sentence-recording-status").assertIsDisplayed()
        shown("录完了")
        compose.onNodeWithText(PROMPT).assertDoesNotExist()
        snapshot("07-retell-recording")
        show(independent.copy(submitting = true))
        compose.onNodeWithText(PROMPT).assertDoesNotExist()
        snapshot("08-transcribing")
        val confirmed = independent.copy(transcriptReadyForConfirmation = true, transcript = SPOKEN)
        show(confirmed)
        compose.onNodeWithText(PROMPT).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertIsDisplayed().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(SPOKEN)))
        shown("确认并判断", "重新录音", "你说的")
        snapshot("09-confirm")
        val wrong = confirmed.copy(evaluationReceived = true, finalDecision = SpeakingEvaluationDecision.FAIL,
            feedbackZh = "你说的是七点，试试改成六点。", transcript = WRONG,
            transcriptMeaningZh = WRONG_MEANING, transcriptErrorText = "seven")
        show(wrong)
        shown("暂不练习", "再练一次", WRONG, WRONG_MEANING)
        val spoken = compose.onNodeWithText(WRONG).fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val mistake = spoken.spanStyles.single { it.item.background != androidx.compose.ui.graphics.Color.Unspecified }
        assertEquals("seven", spoken.text.substring(mistake.start, mistake.end))
        compose.onNodeWithText(PROMPT).assertDoesNotExist()
        snapshot("10-retry")
        tap("查看英文译文")
        tap("看译文")
        assertEquals(FullSentenceSpeakingAction.TranslationToggled, actions.single())
        show(wrong.copy(translationViewed = true, translationExpanded = true))
        shown(PROMPT, WRONG)
        compose.onNodeWithText(WRONG_MEANING).performScrollTo().assertIsDisplayed()
        snapshot("11-compare-error")
        val passed = confirmed.copy(evaluationReceived = true, finalDecision = SpeakingEvaluationDecision.PASS,
            feedbackZh = "复述通过！")
        show(passed)
        shown("继续", PROMPT, SPOKEN)
        compose.onNodeWithTag("full-sentence-evaluation-passed").assertIsDisplayed()
        snapshot("12-pass")
        show(passed.copy(transcript = PROMPT))
        compose.onAllNodesWithText(PROMPT, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test fun singleRoundRevealsTranslationOnlyOnConfirmationAndCanBeCollapsed() {
        val single = fixture().copy(attemptIndex = 4, plannedRounds = 1)
        show(single)
        shown("独立复述", "查看英文译文")
        compose.onNodeWithText("1 / 1").assertDoesNotExist()
        snapshot("13-single")
        tap("查看英文译文")
        tap("先自己试试")
        compose.onNodeWithText(PROMPT).assertDoesNotExist()
        check(actions.isEmpty())
        tap("查看英文译文")
        tap("看译文")
        assertEquals(FullSentenceSpeakingAction.TranslationToggled, actions.single())
        val expanded = single.copy(translationViewed = true, translationExpanded = true)
        show(expanded)
        shown(PROMPT, MEANING, "复述练习", "收起译文")
        snapshot("14-translation")
        tap("收起译文")
        assertEquals(List(2) { FullSentenceSpeakingAction.TranslationToggled }, actions)
        show(expanded.copy(translationExpanded = false))
        shown("复述练习", "查看英文译文")
        compose.onNodeWithText(PROMPT).assertDoesNotExist()
        val verify = expanded.copy(transcript = SPOKEN, transcriptReadyForConfirmation = true)
        show(verify)
        shown("确认并对照")
        compose.onNodeWithText("确认并判断").assertDoesNotExist()
        snapshot("15-assisted-confirm")
        show(verify.copy(transcriptReadyForConfirmation = false, practiceCompared = true))
        compose.onNodeWithTag("full-sentence-evaluation-passed").assertDoesNotExist()
        shown("再练一次", "暂不练习", PROMPT, SPOKEN)
        snapshot("16-practice")
    }

    @Test fun longPromptReferenceAndRecognizedAnswerRetainTheirOwnText() {
        val long = fixture(LONG_PROMPT, LONG_MEANING)
        show(long)
        shown("开始跟读")
        snapshot("17-long-follow")
        val expanded = long.copy(attemptIndex = 4, plannedRounds = 1, translationViewed = true, translationExpanded = true)
        show(expanded)
        shown("开始复述")
        compose.onNodeWithText(LONG_PROMPT.normalizedEnglishTypography()).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(LONG_MEANING).performScrollTo().assertIsDisplayed()
        snapshot("18-long-translation")
        show(expanded.copy(transcript = LONG_RESPONSE, transcriptReadyForConfirmation = true))
        shown("确认并对照")
        snapshot("19-long-transcript-top")
        compose.onNode(hasSetTextAction()).performScrollTo().assertIsDisplayed().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(LONG_RESPONSE)))
        snapshot("19-long-transcript")
    }

    private fun show(state: FullSentenceSpeakingUiState) {
        compose.runOnIdle { current.value = state }
        compose.waitForIdle()
    }

    private fun shown(vararg labels: String) = labels.forEach { compose.onNodeWithText(it).assertIsDisplayed() }

    private fun tap(label: String) {
        compose.onNodeWithText(label).assertIsDisplayed().assertIsEnabled().performTouchInput { click(center) }
        compose.waitForIdle()
    }

    private fun snapshot(name: String) = saveSpeakingSnapshot(name) {
        compose.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(150, 5_000)
        compose.activityRule.scenario.onActivity {
            check(it.hasWindowFocus()) { "Refusing to capture another foreground window" }
        }
        checkNotNull(automation.takeScreenshot())
    }

    private companion object {
        const val PROMPT = "Could you pick me up at six?"
        const val MEANING = "你能六点来接我吗？"
        const val SPOKEN = "Could you come and get me at six?"
        const val WRONG = "Could you pick me up at seven?"
        const val WRONG_MEANING = "你能七点来接我吗？"
        const val LONG_PROMPT = "After the online meeting started, I shared my screen so everyone could see " +
            "the quarterly sales figures I’d just finished putting together."
        const val LONG_MEANING = "线上会议开始后，我共享了屏幕，让大家看看我刚整理好的季度销售数据。"
        const val LONG_RESPONSE = "When the online meeting started, I shared my screen to show everyone " +
            "the quarterly sales figures I’d just put together."

        fun fixture(english: String = PROMPT, chinese: String = MEANING) = FullSentenceSpeakingUiState(
            chapter = FixedLearningChapter("ui-only", 1, listOf(FixedLearningSentence("focus", english, chinese, true))),
            currentFocusSentenceId = "focus",
        )
    }
}
