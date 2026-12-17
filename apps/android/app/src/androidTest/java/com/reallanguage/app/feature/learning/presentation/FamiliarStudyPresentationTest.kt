package com.reallanguage.app.feature.learning.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.domain.*
import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Isolated Android screen checks at 800 × 360dp. Explanations and recording states are
 * controlled inputs. No real voice, paid service, or learner storage is used. */
class FamiliarStudyPresentationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val sentence = FixedLearningSentence("s", "Could you pick me up at six?", "你能六点来接我吗？", true)
    private val chapter = FixedLearningChapter("c", 1, listOf(sentence))
    private val pattern = "Could you + verb (infinitive) + …?"
    private val meaning = "用于礼貌提出请求的固定句式，表示委婉地请对方做某事。"

    @Before fun landscape() {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            configureFocusedLearningWindow(it.window)
        }
        compose.waitUntil(5_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
    }

    private fun render(step: Int, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(2f, 1f),
                LocalLearningExitAction provides {},
                LocalStudySkipAction provides {},
                LocalStudyPartialSkip provides { it() },
                LocalStudyProgress provides StudyProgressState("熟悉原句", step, 8),
            ) {
                RlTheme { Box(Modifier.requiredSize(800.dp, 360.dp).testTag("familiar-window")) { content() } }
            }
        }
    }

    private fun visible(node: SemanticsNodeInteraction) {
        val actual = node.assertIsDisplayed().fetchSemanticsNode()
        val bounds = actual.boundsInRoot
        val size = actual.layoutInfo.coordinates.size
        assertTrue("Clipped content, measured=$size visible=$bounds",
            bounds.width >= size.width - 1f && bounds.height >= size.height - 1f)
    }

    private fun capture(name: String) {
        visible(compose.onNodeWithText("退出学习"))
        visible(compose.onNodeWithText("上一步"))
        if (InstrumentationRegistry.getArguments().getString("captureFamiliar") != "true") return
        val image = compose.onNodeWithTag("familiar-window").captureToImage().asAndroidBitmap()
        try {
            val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "familiar-$name.png")
            file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            image.recycle()
        }
    }

    @Test fun preparationExposesLiveStatusAndAllThreeLines() {
        val events = mutableListOf<ExplanationPreparationAction>()
        render(1) { ExplanationPreparationScreen(ExplanationPreparationUiState(loading = true), events::add) }
        listOf("正在准备本句讲解…", "确认当前句子", "整理用法与例句", "准备自然发音")
            .forEach { visible(compose.onNodeWithText(it)) }
        capture("10-preparing")
        compose.onNodeWithText("上一步").performClick()
        assertEquals(listOf(ExplanationPreparationAction.BackRequested), events)
    }

    @Test fun touchPhraseOpensUsageAndAudioForTheSelectedOccurrence() {
        val phrase = "pick me up"
        val example = NaturalExpressionExample("Can you pick me up after work?", "下班后来接我好吗？")
        val selected = ExpressionExplanation("pick", "来接我", contextualMeaningZh = "来接我",
            usageZh = "接人用 pick someone up。宾语是代词时，要放在 pick 和 up 之间。", naturalExample = example)
        val state = mutableStateOf(ExplanationReadingUiState(
            chapter, "s", "Could you + 动词原形 + …? 用于礼貌地请对方做某事。pick me up 意为“来接我”。pick 是动词原形，me 是宾语，要放在 pick 和 up 之间。",
            expressions = listOf(SelectableExpression("could", "Could you", 0, 9),
                SelectableExpression("pick", phrase, 10, 20), SelectableExpression("time", "at six", 21, 27),
                SelectableExpression("pronoun", "me", 15, 17)),
            initialSubject = InitialExplanationSubject(pattern, meaning), audioPlaying = false,
        ))
        val target = SelfAssessmentTarget("p", "s", pattern, meaning,
            setOf(SelfAssessmentAbility.PATTERN_WRITING, SelfAssessmentAbility.PATTERN_SPEAKING))
        val actions = mutableListOf<ExplanationReadingAction>()
        render(1) {
            ExplanationReadingScreen(state.value, { action ->
                actions += action
                if (action is ExplanationReadingAction.ExpressionRequested && action.expressionId == "pick") {
                    state.value = state.value.copy(selectedExpression = selected)
                }
            }, targetAssessment = { display ->
                TargetSelfAssessmentControls(TargetSelfAssessmentUiState(listOf(target)), {}, display, cardAction = true)
            })
        }
        listOf(pattern, meaning, "我会写", "我会说", state.value.baseExplanationZh)
            .forEach { visible(compose.onNodeWithText(it)) }
        capture("11-basics")
        val layouts = mutableListOf<TextLayoutResult>()
        val line = compose.onNodeWithTag("explanation-clickable-words")
        line.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val middle = layouts.single().getBoundingBox(sentence.textEn.indexOf("me")).center
        line.performTouchInput { click(middle) }
        compose.onNodeWithText("我会写").assertDoesNotExist()
        listOf(phrase, "来接我", "用法", example.textEn, example.textZh).forEach { visible(compose.onNodeWithText(it)) }
        // The pronoun has its own entry. The selected phrase must include it without a gap.
        val bitmap = line.captureToImage().asAndroidBitmap()
        try {
            sentence.textEn.indices.forEach { i ->
                val bounds = layouts.single().getBoundingBox(i)
                val x = bounds.center.x.toInt()
                val highlighted = (bounds.top.toInt() until bounds.center.y.toInt()).any { y ->
                    val color = bitmap.getPixel(x, y)
                    val red = android.graphics.Color.red(color)
                    red > 200 && red - android.graphics.Color.blue(color) > 35
                }
                assertEquals("Highlight at offset $i", i in 10 until 20, highlighted)
            }
        } finally {
            bitmap.recycle()
        }
        capture("12-term")
        compose.onNodeWithTag("explanation_example_audio").performClick()
        assertEquals(listOf(ExplanationReadingAction.ExpressionRequested("pick"),
            ExplanationReadingAction.ExampleAudioRequested), actions)
    }

    @Test fun fingerTrackStartsAtFirstWordAndLeavesSubmissionToTheLearner() {
        val state = mutableStateOf(ReadSpeakUiState(chapter, "s"))
        val events = mutableListOf<ReadSpeakAction>()
        render(2) {
            ReadSpeakScreen(state.value) { action ->
                events += action
                when (action) {
                    ReadSpeakAction.StartRequested -> state.value = state.value.copy(listening = true)
                    is ReadSpeakAction.WordReached -> state.value = state.value.copy(highlightedWordCount = action.wordIndex + 1)
                    else -> Unit
                }
            }
        }
        visible(compose.onNodeWithText("six?"))
        compose.onNodeWithText("录完了").assertIsNotEnabled()
        capture("13-reading")
        compose.onNodeWithTag("learning-english-s").performTouchInput {
            swipe(Offset(3f, center.y), Offset(width - 3f, center.y), durationMillis = 500)
        }
        assertEquals(1, events.count { it == ReadSpeakAction.StartRequested })
        assertEquals(7, state.value.highlightedWordCount)
        assertFalse(events.contains(ReadSpeakAction.ManualFinished))
        compose.onNodeWithText("播放").assertIsNotEnabled()
        compose.onNodeWithText("录完了").assertIsEnabled()
        capture("14-drag")
    }

    @Test fun skipWithInkCanBeCancelledAndClearingDisablesCompletion() {
        val actions = mutableListOf<HandwritingCopyAction>()
        render(3) { HandwritingCopyScreen(HandwritingCopyUiState(chapter, "s", requiredCopyCount = 1), actions::add) }
        visible(compose.onNodeWithText("第 1 次 · 至少 1 次"))
        val canvas = compose.onNodeWithTag("handwriting-canvas")
        visible(canvas)
        capture("15-copy")
        canvas.performTouchInput { swipe(Offset(16f, 12f), center) }
        compose.onNodeWithText("跳过本步").performClick()
        compose.onNodeWithText("继续抄写").performClick()
        compose.onNodeWithText("我已写完").assertIsEnabled()
        compose.onNodeWithText("清空重写").performClick()
        compose.onNodeWithText("我已写完").assertIsNotEnabled()
        assertTrue(actions.isEmpty())
    }

    @Test fun dictationDisclosureAndSubmittedAnswerStayOnTheSameSheet() {
        val state = mutableStateOf(AudioDictationUiState(chapter, "s", audioLooping = false, lockedHintItems = listOf(pattern)))
        val actions = mutableListOf<AudioDictationAction>()
        render(4) {
            AudioDictationScreen(state.value) { action ->
                actions += action
                val old = state.value
                state.value = when (action) {
                    AudioDictationAction.HintToggled -> old.copy(hintExpanded = !old.hintExpanded)
                    is AudioDictationAction.InputChanged -> old.copy(input = action.value)
                    AudioDictationAction.SubmitRequested -> old.copy(correct = old.input == sentence.textEn.dropLast(1))
                    else -> old
                }
            }
        }
        val answer = compose.onNodeWithTag("audio-dictation-answer")
        visible(answer)
        compose.onNodeWithText(sentence.textEn).assertDoesNotExist()
        capture("16-dictation")
        compose.onNodeWithText("提示").performClick()
        visible(compose.onNodeWithText("本句已选学习内容 · $pattern"))
        visible(answer)
        capture("17-dictation-hint")
        compose.onNodeWithText("收起提示").performClick()
        answer.performTextReplacement(sentence.textEn.dropLast(1))
        compose.onNodeWithText("提交").performClick()
        visible(compose.onNodeWithText("本次听写内容正确。"))
        visible(compose.onNodeWithText("继续"))
        capture("18-dictation-ok")
        assertEquals(1, actions.count { it == AudioDictationAction.SubmitRequested })
    }
}
