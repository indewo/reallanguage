package com.reallanguage.app.feature.learning.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import com.reallanguage.app.feature.learning.domain.FixedSceneResponseTask
import com.reallanguage.app.feature.learning.domain.SceneDialogueLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class TutorJourneyTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val chapter = FixedLearningChapter("demo", 1, listOf(
        FixedLearningSentence("s1", "Can we meet at six instead?", "我们改在六点见面可以吗？", true)))

    @Before fun landscape() {
        ui.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            com.reallanguage.app.core.app.configureFocusedLearningWindow(it.window)
        }
        ui.waitUntil(5000) { ui.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
    }

    private fun checkPane(message: String) {
        ui.onAllNodesWithTag("tutor-pane").assertCountEquals(1)
        ui.onNodeWithTag("tutor-pane").assertIsDisplayed()
        ui.onNode(hasTestTag("tutor-message") and hasAnyAncestor(hasTestTag("tutor-pane")))
            .assertIsDisplayed().assertTextEquals(message)
        ui.onAllNodes(isDialog()).assertCountEquals(0)
        ui.onNodeWithTag("tutor-fold").assertDoesNotExist()
        ui.onNodeWithTag("tutor-open").assertDoesNotExist()
    }

    private fun bounds(tag: String) =
        ui.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    @Test fun offlineVoiceFollowsTheRecordingAndReleasesOnStop() {
        lateinit var voice: TutorVoice
        ui.setContent { voice = rememberTutorVoice() }
        ui.runOnIdle { voice.play("轮到你了，用英文接一句。") }
        val levels = mutableSetOf<Int>()
        ui.waitUntil(5000) {
            ui.runOnUiThread { if (voice.playing) levels.add(voice.jaw()) }
            levels.size >= 3
        }
        ui.waitUntil(5000) { !voice.playing && !voice.loading }
        ui.runOnIdle {
            assertTrue(!voice.unavailable)
            assertEquals(0, voice.jaw())
            voice.play("自己说出来了，真棒！")
        }
        ui.waitUntil(5000) { voice.playing }
        ui.runOnIdle {
            voice.stop()
            assertTrue(!voice.playing && !voice.loading && !voice.unavailable)
            assertEquals(0, voice.jaw())
        }
    }

    @Test fun chapterCoachHasItsOwnColumnAndReplayingMotionKeepsStartUsable() {
        val actions = mutableListOf<ChapterEntryAction>()
        ui.setContent { RlTheme {
            TutorHost(1, ExerciseHint("准备"), integrated = true) {
                ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), actions::add)
            }
        } }
        val instruction = "点卡片上的「调整」，选这次练几遍。"
        checkPane(instruction)
        val pane = bounds("tutor-pane")
        val stages = bounds("chapter_entry_stages")
        val start = bounds("chapter_entry_start")
        assertTrue("小禾应在练习区左侧", pane.right <= stages.left)
        assertTrue("小禾不能遮住重点句", pane.right <= bounds("chapter_entry_sentences").left)
        assertTrue("小禾不能遮住次数调整", !pane.overlaps(bounds("chapter_entry_detail")))
        assertTrue("小禾不能遮住开始学习", !pane.overlaps(start))
        ui.onNodeWithTag("tutor-look").assertDoesNotExist()
        ui.onNodeWithTag("tutor-replay").assertIsDisplayed().performTouchInput { click() }
        checkPane(instruction)
        assertEquals(stages, bounds("chapter_entry_stages"))
        assertEquals(start, bounds("chapter_entry_start"))
        ui.onNodeWithTag("chapter_entry_detail").performTouchInput { click() }
        ui.onNodeWithTag("chapter_counts_done").performClick()
        assertEquals(pane, bounds("tutor-pane"))
        ui.onNodeWithTag("chapter_entry_start").performTouchInput { click() }
        ui.runOnIdle { assertEquals(listOf(ChapterEntryAction.StartRequested), actions) }
    }

    @Test fun dictationKeepsItsPlaybackTargetWhileTheCoachListensSilently() {
        val actions = mutableListOf<AudioDictationAction>()
        ui.setContent { RlTheme {
            TutorHost(1, ExerciseHint("听写"), integrated = true) {
                AudioDictationScreen(AudioDictationUiState(chapter = chapter,
                    currentFocusSentenceId = "s1", audioLooping = true, lockedHintItems = emptyList()), actions::add)
            }
        } }
        checkPane("边听边写，先记下听清的词。")
        ui.onNodeWithTag("tutor-voice").assertDoesNotExist()
        ui.onNodeWithTag("learning-english-s1").assertIsDisplayed().performTouchInput { click() }
        ui.runOnIdle { assertEquals(listOf(AudioDictationAction.AudioToggled), actions) }
        checkPane("边听边写，先记下听清的词。")
    }

    // Render the real screen with controlled recording states, without capturing microphone audio.
    @Test fun shortLandscapeSceneSharesOneWideColumnAndConfirmsTheFinalRoundTranscript() {
        val target = chapter.sentences.single().textEn
        val task = FixedSceneResponseTask(
            "meeting", "s1",
            "Your class ends at five. You need an hour to get to the library for a group project.",
            listOf(SceneDialogueLine("Alex", "I can meet you at the library at five. Does that work for you?")),
            target,
        )
        val state = mutableStateOf(SceneResponseUiState(chapter, listOf(task)))
        val actions = mutableListOf<SceneResponseAction>()
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                RlTheme {
                    Box(Modifier.requiredSize(640.dp, 360.dp).testTag("scene-short-screen")) {
                        TutorHost("scene", ExerciseHint("场景回应"), integrated = true) {
                            SceneResponseScreen(state.value, onAction = actions::add)
                        }
                    }
                }
            }
        }
        val screen = bounds("scene-short-screen")
        assertEquals(1280f, screen.width, 1f)
        assertEquals(720f, screen.height, 1f)
        checkPane("轮到你了，用英文接一句。")
        val workspace = bounds("scene-response-workspace")
        assertTrue(bounds("tutor-pane").right <= workspace.left)
        val background = bounds("scene-background-scroll")
        val dialogue = bounds("scene-dialogue-scroll")
        assertTrue("背景在上，对话在下", background.bottom <= dialogue.top)
        val sharedWidth = minOf(background.right, dialogue.right) - maxOf(background.left, dialogue.left)
        assertTrue("背景和对话都应使用右侧的整行空间", sharedWidth >= workspace.width * .75f)
        assertTrue(background.top >= workspace.top && dialogue.bottom <= workspace.bottom)
        ui.onNodeWithText(target).assertIsDisplayed()

        ui.runOnIdle { state.value = state.value.copy(roundIndex = 2) }
        checkPane("这次，自己试着接一句。")
        ui.onNodeWithText(target, substring = true).assertDoesNotExist()
        val main = ui.onNodeWithTag("scene-response-main-action")
        main.assertIsDisplayed().assertIsEnabled().performTouchInput { click() }
        ui.runOnIdle {
            assertEquals(listOf(SceneResponseAction.StartRequested), actions)
            state.value = state.value.copy(recording = true)
        }
        ui.onNodeWithTag("tutor-voice").assertDoesNotExist()
        main.assertIsDisplayed().assertIsEnabled().performTouchInput { click() }
        val transcript = "Could we meet at six? I need time to get there after class."
        ui.runOnIdle {
            assertEquals(SceneResponseAction.FinishedRequested, actions.last())
            state.value = state.value.copy(recording = false, transcript = transcript, transcriptReady = true)
        }
        checkPane("核对一下刚才说的话，再提交。")
        ui.onNodeWithTag("scene-transcript").assertIsDisplayed()
        ui.onNodeWithText(transcript).assertIsDisplayed().assertIsEnabled()
        ui.onNodeWithText(target, substring = true).assertDoesNotExist()
        ui.onNodeWithText(ui.activity.getString(R.string.scene_response_confirm_transcript)).assertIsDisplayed()
        main.assertIsEnabled().performTouchInput { click() }
        ui.runOnIdle {
            assertEquals(listOf(SceneResponseAction.StartRequested, SceneResponseAction.FinishedRequested,
                SceneResponseAction.ConfirmTranscriptRequested), actions)
        }
    }

    @Test fun cueTracksTheDestinationAndVoiceIsHiddenWhileListeningOrCovered() {
        val destination = mutableStateOf(1)
        val listening = mutableStateOf(false)
        val covered = mutableStateOf(false)
        ui.setContent { RlTheme {
            val fallback = if (destination.value == 1) "准备" else "看中文，写出英文。"
            TutorHost(destination.value, ExerciseHint(fallback), covered = covered.value) {
                if (destination.value == 1) {
                    TutorCue(if (listening.value) "说完点结束" else "跟我读", TutorPose.Listen, listening.value)
                }
                Text(if (destination.value == 1) "朗读" else "书写", Modifier.fillMaxSize().testTag("exercise"))
            }
        } }
        checkPane("跟我读")
        assertTrue(bounds("tutor-pane").right <= bounds("exercise").left)
        ui.onNodeWithTag("tutor-voice").assertIsDisplayed().performClick()
        ui.runOnIdle { listening.value = true }
        checkPane("说完点结束")
        ui.onNodeWithTag("tutor-voice").assertDoesNotExist()
        ui.runOnIdle { destination.value = 2 }
        checkPane("看中文，写出英文。")
        ui.onNodeWithText("说完点结束").assertDoesNotExist()
        ui.onNodeWithTag("tutor-voice").assertIsDisplayed().performClick()
        ui.runOnIdle { covered.value = true }
        checkPane("看中文，写出英文。")
        ui.onNodeWithTag("tutor-voice").assertDoesNotExist()
        ui.onNodeWithTag("tutor-replay").assertDoesNotExist()
        ui.onNodeWithTag("tutor-look").assertDoesNotExist()
        ui.runOnIdle { covered.value = false }
        checkPane("看中文，写出英文。")
        ui.onNodeWithTag("tutor-voice").assertIsDisplayed()
    }
    @Test fun animatedPortraitsChangeWithoutSwitchingLooks() {
        ui.setContent { RlTheme {
            Row(Modifier.fillMaxSize(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                listOf(TutorPose.SceneChoice, TutorPose.Listen, TutorPose.Praise).forEach { pose ->
                    XiaohePortrait(pose, Modifier.weight(1f).aspectRatio(1.35f), 0, null)
                }
            }
        } }
        ui.waitForIdle()
        val view = ui.activity.window.decorView
        val frame = android.graphics.Bitmap.createBitmap(1200, 330, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(frame)
        val output = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("captureTutor") == "true"
        val saved = java.io.File(ui.activity.cacheDir, "tutor-motion")
        if (output) saved.mkdirs()
        val start = android.os.SystemClock.uptimeMillis()
        val samples = Array(3) { mutableSetOf<Int>() }
        repeat(if (output) 160 else 25) { i ->
            val due = start + i * 50L
            Thread.sleep((due - android.os.SystemClock.uptimeMillis()).coerceAtLeast(1))
            ui.mainClock.advanceTimeBy(50)
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
                canvas.save()
                canvas.translate(0f, 165f - 600f * view.height / view.width)
                canvas.scale(1200f / view.width, 1200f / view.width)
                view.draw(canvas)
                canvas.restore()
            }
            samples.forEachIndexed { j, hashes ->
                var hash = 0
                for (x in 80..320 step 8) for (y in 50..230 step 8) hash = hash * 31 + frame.getPixel(400*j+x,y)
                hashes.add(hash)
            }
            if (output) java.io.File(saved, "$i.jpg").outputStream().use {
                frame.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, it)
            }
        }
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            samples.forEach { assertTrue("Expected distinct motion frames, got ${it.size}", it.size > 6) }
        }
    }

}
