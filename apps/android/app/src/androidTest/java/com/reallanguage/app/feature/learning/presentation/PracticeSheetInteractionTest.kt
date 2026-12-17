package com.reallanguage.app.feature.learning.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.platform.app.InstrumentationRegistry
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.core.app.rememberScenePrompt
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.data.AndroidSentenceSpeaker
import com.reallanguage.app.feature.learning.data.SentenceSpeechEngine
import com.reallanguage.app.feature.learning.domain.*
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Controlled Android UI states at the approved 800x360dp size. No microphone, server or saved result. */
class PracticeSheetInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val sentence = FixedLearningSentence("s", "Could you pick me up at six?", "你能六点来接我吗？", true)
    private val chapter = FixedLearningChapter("c", 1, listOf(sentence))

    @Before fun landscape() {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            configureFocusedLearningWindow(it.window)
        }
        compose.waitUntil(5_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
    }

    private fun render(step: Int, short: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(2f, if (short) 1.5f else 1f),
                LocalLearningExitAction provides {},
                LocalStudySkipAction provides {},
                LocalStudyPartialSkip provides { it() },
                LocalStudyProgress provides StudyProgressState(if (step == 6) "开口表达" else "书写与应答", step, 8),
            ) {
                val size = if (short) Modifier.requiredSize(640.dp, 280.dp) else Modifier.requiredSize(800.dp, 360.dp)
                RlTheme { Box(size.testTag("exercise-window")) { content() } }
            }
        }
    }

    private fun bounds(node: SemanticsNodeInteraction): Rect {
        val item = node.assertIsDisplayed().fetchSemanticsNode()
        val actual = item.boundsInRoot
        val size = item.layoutInfo.coordinates.size
        assertTrue("Clipped content: measured=$size visible=$actual",
            actual.width >= size.width - 1f && actual.height >= size.height - 1f)
        return actual
    }

    private fun capture(name: String) {
        bounds(compose.onNodeWithText("退出学习"))
        bounds(compose.onNodeWithText("上一步"))
        if (InstrumentationRegistry.getArguments().getString("capturePractice") != "true") return
        val image = compose.onNodeWithTag("exercise-window").captureToImage().asAndroidBitmap()
        try {
            val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "practice-$name.png")
            file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            image.recycle()
        }
    }

    @Test fun longSceneKeepsBothAssessmentButtonsFixed() = verifyPinnedAssessment(short = false)

    @Test fun shortScreenKeepsBothAssessmentButtonsFixed() = verifyPinnedAssessment(short = true)

    private fun verifyPinnedAssessment(short: Boolean) {
        val pattern = LockedSpeakingPattern("p", "s", "Could you + verb?", "用于礼貌地提出请求的固定句式，表示‘您能……吗？’")
        val prompt = "You're waiting for your friend to pick you up at the airport, but you're not sure if they " +
            "can arrive on time. Ask them a polite question using 'Could you + verb?' to check their availability."
        val example = PatternPracticeExample("e", "询问朋友能否准时来接你。", prompt, sentence.textEn, sentence.textZh)
        val target = SelfAssessmentTarget("p", "s", pattern.structure, pattern.explanationZh,
            setOf(SelfAssessmentAbility.PATTERN_WRITING, SelfAssessmentAbility.PATTERN_SPEAKING))
        val state = PatternSpeakingUiState(chapter, "s", listOf(pattern), stage = PatternSpeakingStage.READING,
            examples = listOf(example))
        val actions = mutableListOf<TargetSelfAssessmentAction>()
        render(6, short) {
            PatternSpeakingScreen(state, {}, targetAssessment = {
                TargetSelfAssessmentControls(TargetSelfAssessmentUiState(listOf(target)), actions::add, targetId = it.patternId)
            })
        }
        val write = compose.onNodeWithText("我会写")
        val speak = compose.onNodeWithText("我会说")
        val writing = bounds(write)
        val speaking = bounds(speak)
        val scene = compose.onNodeWithTag("pattern-scene-scroll").assertIsDisplayed().fetchSemanticsNode()
        val range = scene.config[SemanticsProperties.VerticalScrollAxisRange]
        // A scrollable's layoutInfo includes the offscreen lines. Only its viewport borders the fixed actions.
        assertTrue(scene.boundsInRoot.bottom <= writing.top && writing.right < speaking.left)
        assertTrue(range.maxValue() > 0f && range.value() == 0f)
        capture(if (short) "20-short" else "20-long")
        compose.onNodeWithText(example.sceneZh).performScrollTo().assertIsDisplayed()
        assertTrue("The scene must move independently of the two actions", range.value() > 0f)
        assertEquals(writing, bounds(write))
        assertEquals(speaking, bounds(speak))
        write.performTouchInput { click() }
        speak.performTouchInput { click() }
        assertEquals(target.abilities.map { TargetSelfAssessmentAction.Mark("p", it) }, actions)
    }

    @Test fun bothPreparationStatesShowOneSpinnerAndNoLoadingButton() {
        val pattern = LockedSpeakingPattern("p", "s", "Could you + verb?", "表示礼貌请求。")
        val scene = mutableStateOf(false)
        render(6) {
            if (scene.value) SceneResponseScreen(SceneResponseUiState(chapter, emptyList(), loading = true)) {}
            else PatternSpeakingScreen(PatternSpeakingUiState(chapter, "s", listOf(pattern), submitting = true), {})
        }
        fun verify(label: String) {
            bounds(compose.onNodeWithText(label))
            compose.onNode(hasText(label) and hasClickAction()).assertDoesNotExist()
            bounds(compose.onNodeWithTag("practice-preparation-spinner"))
        }
        verify("正在准备自然新场景……")
        capture("20-loading")
        compose.runOnIdle { scene.value = true }
        verify("准备场景中…")
        compose.onNodeWithTag("scene-response-main-action").assertDoesNotExist()
    }

    @Test fun patternExampleActionsAndTranscriptAreVisibleBesidePrompt() {
        val pattern = LockedSpeakingPattern("p", "s", "Could you + verb (infinitive) + ...?",
            "用于礼貌提出请求的固定句式，表示委婉地请对方做某事。")
        val example = PatternPracticeExample("e", "你要迟到了。",
            "You're running late. What should you say to your friend who is supposed to pick you up at six?",
            sentence.textEn, sentence.textZh)
        val target = SelfAssessmentTarget("p", "s", pattern.structure, pattern.explanationZh,
            setOf(SelfAssessmentAbility.PATTERN_WRITING, SelfAssessmentAbility.PATTERN_SPEAKING))
        val state = mutableStateOf(PatternSpeakingUiState(chapter, "s", listOf(pattern),
            stage = PatternSpeakingStage.READING, examples = listOf(example)))
        val actions = mutableListOf<PatternSpeakingAction>()
        render(6) {
            PatternSpeakingScreen(state.value, actions::add, targetAssessment = {
                TargetSelfAssessmentControls(TargetSelfAssessmentUiState(listOf(target)), {}, targetId = it.patternId)
            })
        }
        val prompt = bounds(compose.onNodeWithText(example.aiPromptEn))
        val read = bounds(compose.onNodeWithText("指读这一句"))
        val writing = bounds(compose.onNodeWithText("我会写"))
        val speaking = bounds(compose.onNodeWithText("我会说"))
        assertTrue(prompt.right < read.left && writing.right < speaking.left && prompt.bottom <= writing.top)
        compose.onNodeWithText("开始具体回应").assertIsNotEnabled()
        capture("20-reading")
        compose.onNodeWithText("指读这一句").performClick()
        assertEquals(listOf(PatternSpeakingAction.StartReadingRequested("e")), actions)
        compose.runOnIdle { state.value = state.value.copy(stage = PatternSpeakingStage.RESPONDING) }
        val transcript = bounds(compose.onNodeWithTag("pattern-transcript"))
        val translation = bounds(compose.onNodeWithText(sentence.textZh))
        assertTrue(translation.bottom < transcript.top && prompt.right < transcript.left)
        bounds(compose.onNodeWithText("开始回应"))
        capture("21-respond")
        compose.runOnIdle { state.value = state.value.copy(transcript = sentence.textEn, currentResponseCompleted = true) }
        bounds(compose.onNodeWithText("继续"))
        capture("22-transcript")
    }

    @Test fun collapsingHelpDoesNotRemoveSupportedLearningOrReplaceInput() {
        val state = mutableStateOf(CompleteWritingUiState(chapter, emptyList(),
            phase = CompleteWritingPhase.SILENT_SINGLE, audioPlaying = false))
        var helpRequests = 0
        render(7) {
            CompleteWritingScreen(state.value) { action ->
                when (action) {
                    CompleteWritingAction.HelpRequested -> {
                        helpRequests++
                        state.value = state.value.copy(helpUsed = true)
                    }
                    is CompleteWritingAction.InputChanged -> state.value = state.value.copy(input = action.value)
                    else -> Unit
                }
            }
        }
        val input = compose.onNodeWithTag("complete-writing-input-single")
        bounds(input)
        compose.onNodeWithText(sentence.textEn).assertDoesNotExist()
        capture("24-writing")
        input.performTextReplacement("Please pick me up.")
        compose.onNodeWithText("查看").performClick()
        val hint = bounds(compose.onNodeWithTag("learning-english-s"))
        assertTrue(hint.bottom < bounds(input).top)
        capture("25-assistance-open")
        compose.onNodeWithText("收起原句").performClick()
        compose.onNodeWithText(sentence.textEn).assertDoesNotExist()
        compose.onNodeWithText("本次使用了帮助，只记录为有支持学习。").assertIsDisplayed()
        compose.onNodeWithText("Please pick me up.").assertIsDisplayed()
        compose.onNodeWithText("查看").performClick()
        assertEquals(1, helpRequests)
        input.performTextReplacement(sentence.textEn)
        compose.runOnIdle { state.value = state.value.copy(currentAttemptCorrect = true) }
        bounds(compose.onNodeWithText("本次书写内容正确。"))
        bounds(compose.onNodeWithText("再练本句"))
        bounds(compose.onNodeWithText("进入下一环节"))
        capture("25-assisted")
        compose.runOnIdle { state.value = state.value.copy(
            phase = CompleteWritingPhase.FINAL_BATCH, helpUsed = false, currentAttemptCorrect = null,
            finalInputs = mapOf("s" to sentence.textEn)) }
        bounds(compose.onNodeWithTag("complete-writing-input-s"))
        capture("26-final")
    }

    @Test fun sceneStopsPlaybackAndReplaysOnlyTheLastLineUsingAControlledSpeechEngine() {
        val task = FixedSceneResponseTask("t", "s", "Outside.",
            listOf(SceneDialogueLine("You", "Where are you?"), SceneDialogueLine("AI", "At the gate.")), sentence.textEn)
        val state = mutableStateOf(SceneResponseUiState(chapter, listOf(task), roundIndex = 2, roundCount = 1))
        val engine = ControlledSpeech()
        val speaker = AndroidSentenceSpeaker(engine)
        render(8) {
            val prompt = rememberScenePrompt(state.value, speaker)
            SceneResponseScreen(state.value, playing = prompt.playing) { action ->
                if (action == SceneResponseAction.AudioToggled) prompt.toggle()
            }
        }
        compose.onNodeWithText("停止播放").assertIsEnabled().performClick()
        compose.onNodeWithText("播放上一句").assertIsEnabled().performClick()
        compose.onNodeWithText("停止播放").assertIsEnabled()
        compose.runOnIdle {
            assertEquals(listOf("Outside. Where are you? At the gate.", "At the gate."), engine.spoken)
            engine.finish(true)
        }
        compose.onNodeWithText("播放上一句").assertIsEnabled()
        compose.runOnIdle { state.value = state.value.copy(recording = true) }
        compose.onNodeWithText("播放上一句").assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(2, engine.spoken.size)
            speaker.close()
        }
    }

    @Test fun sceneStopsOnBackgroundOrRemovalAndCannotReplayAcrossTasks() {
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry(this) }
        val visible = mutableStateOf(true)
        val first = FixedSceneResponseTask("t1", "s", "Outside.",
            listOf(SceneDialogueLine("AI", "At the gate.")), sentence.textEn)
        val second = FixedSceneResponseTask("t2", "s", "Inside.",
            listOf(SceneDialogueLine("AI", "In the hall.")), sentence.textEn)
        val state = mutableStateOf(SceneResponseUiState(chapter, listOf(first, second), roundIndex = 2, roundCount = 1))
        val engine = ControlledSpeech()
        val speaker = AndroidSentenceSpeaker(engine)
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        render(8) {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                if (visible.value) {
                    val prompt = rememberScenePrompt(state.value, speaker)
                    SceneResponseScreen(state.value, playing = prompt.playing) { action ->
                        if (action == SceneResponseAction.AudioToggled) prompt.toggle()
                    }
                }
            }
        }
        compose.onNodeWithText("停止播放").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals("Outside. At the gate.", engine.active)
            owner.lifecycle.currentState = Lifecycle.State.CREATED
            assertEquals(null, engine.active)
            state.value = state.value.copy(taskIndex = 1)
        }
        compose.onNodeWithText("播放上一句").assertIsDisplayed()
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.onNodeWithText("播放上一句").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(listOf("Outside. At the gate.", "In the hall."), engine.spoken)
            assertEquals("In the hall.", engine.active)
            state.value = state.value.copy(taskIndex = 0)
        }
        compose.runOnIdle {
            assertEquals("Outside. At the gate.", engine.active)
            visible.value = false
        }
        compose.runOnIdle {
            assertEquals(null, engine.active)
            assertEquals(engine.spoken, engine.stopped)
            speaker.close()
        }
    }

    private class ControlledSpeech : SentenceSpeechEngine {
        val spoken = mutableListOf<String>()
        val stopped = mutableListOf<String>()
        var active: String? = null
        private var completion: ((Boolean) -> Unit)? = null
        override suspend fun awaitReady() = true
        override fun start(text: String, rate: Float, locale: Locale, finished: (Boolean) -> Unit): Boolean {
            check(active == null)
            spoken += text
            active = text
            completion = finished
            return true
        }
        fun finish(success: Boolean) {
            val callback = completion
            if (!success) active?.let(stopped::add)
            active = null
            completion = null
            callback?.invoke(success)
        }
        override fun stop() = finish(false)
        override fun close() = stop()
    }

    @Test fun sceneDisplaysContextAndEditableTranscriptTogetherAndConfirmsOnlyNonBlankText() {
        val task = FixedSceneResponseTask("t", "s",
            "You're running late for your dinner reservation, and you need a ride from the office to the restaurant.",
            listOf(SceneDialogueLine("AI", "I’ll be there at six sharp. Don’t worry, I’ll wait outside the building.")), sentence.textEn)
        val state = mutableStateOf(SceneResponseUiState(chapter, listOf(task), roundIndex = 2, roundCount = 1))
        val submissions = mutableListOf<String>()
        render(8) {
            SceneResponseScreen(state.value) { action ->
                when (action) {
                    SceneResponseAction.StartRequested -> state.value = state.value.copy(recording = true)
                    SceneResponseAction.FinishedRequested -> state.value = state.value.copy(recording = false,
                        transcriptReady = true, transcript = "Thanks! I’ll meet you outside at six.")
                    is SceneResponseAction.TranscriptChanged -> state.value = state.value.copy(transcript = action.value)
                    SceneResponseAction.ConfirmTranscriptRequested -> submissions += state.value.transcript
                    else -> Unit
                }
            }
        }
        val scene = bounds(compose.onNodeWithTag("scene-background-scroll"))
        val dialogue = bounds(compose.onNodeWithTag("scene-dialogue-scroll"))
        val transcript = bounds(compose.onNodeWithTag("scene-transcript"))
        assertTrue(scene.right < dialogue.left && dialogue.bottom < transcript.top)
        compose.onNodeWithText(sentence.textEn).assertDoesNotExist()
        capture("27-scene")
        compose.onNodeWithText("开始回应").assertIsEnabled().performTouchInput { click() }
        bounds(compose.onNodeWithText("正在收音"))
        bounds(compose.onNodeWithTag("scene-transcript"))
        compose.onNodeWithText("播放上一句").assertIsNotEnabled()
        compose.onNodeWithText("重新回应").assertIsNotEnabled()
        capture("27-recording")
        compose.onNodeWithText("回应完毕").assertIsEnabled().performTouchInput { click() }
        bounds(compose.onNodeWithTag("scene-transcript"))
        capture("29-confirm")
        val editor = compose.onNodeWithTag("scene-transcript-scroll")
        editor.performTextReplacement(" ")
        compose.onNodeWithText("确认转写并提交").assertIsNotEnabled()
        editor.performTextReplacement("I’ll see you at six.")
        compose.onNodeWithText("确认转写并提交").assertIsEnabled().performClick()
        assertEquals(listOf("I’ll see you at six."), submissions)
    }
}
