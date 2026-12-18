package com.reallanguage.app.feature.learning.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.core.designsystem.RlPaperBackground
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Guards the user-requested writing-first layout. */
class CompleteWritingArtworkReadabilityTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun useProductionWindow() {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            configureFocusedLearningWindow(it.window)
        }
        compose.waitUntil(5_000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
    }

    @Test fun silentWritingKeepsTheIllustrationBesideTheFullAnswerAndPrompt() {
        render(singleState(CompleteWritingPhase.SILENT_SINGLE))

        compose.onNodeWithTag("chapter-writing-workspace-artwork").assertDoesNotExist()
        compose.onNodeWithText("无声书写").assertDoesNotExist()
        compose.onNodeWithText("不自动发音，根据中文键盘写出英文。").assertDoesNotExist()
        compose.onNodeWithText("固定标点（点击输入）").assertDoesNotExist()
        compose.onNodeWithTag("audio-dictation-punctuation").assertDoesNotExist()
        compose.onNodeWithText("根据中文写出当前重点句。").assertIsDisplayed()
        compose.onNodeWithTag("complete-writing-input-single").assertIsDisplayed().assertHeightIsAtLeast(76.dp)
        compose.onNodeWithTag("complete-writing-audio").assertIsDisplayed()
        compose.onNodeWithTag("complete-writing-scroll-content").assertIsDisplayed()
        assertAnswerFitsBesideIllustration()
    }

    @Test fun audibleWritingUsesTheSameWritingFirstLayoutAsSilentWriting() {
        render(singleState(CompleteWritingPhase.AUDIBLE_SINGLE))

        compose.onNodeWithTag("chapter-writing-workspace-artwork").assertDoesNotExist()
        compose.onNodeWithText("有声书写").assertDoesNotExist()
        compose.onNodeWithText("听完整句发音，键盘写出英文。").assertDoesNotExist()
        compose.onNodeWithText("固定标点（点击输入）").assertDoesNotExist()
        compose.onNodeWithTag("audio-dictation-punctuation").assertDoesNotExist()
        compose.onNodeWithText("听发音，写出当前重点句。").assertIsDisplayed()
        compose.onNodeWithText("根据中文写出当前重点句。").assertDoesNotExist()
        compose.onNodeWithTag("complete-writing-input-single").assertIsDisplayed().assertHeightIsAtLeast(76.dp)
        compose.onNodeWithTag("complete-writing-audio").assertIsDisplayed()
        compose.onNodeWithTag("complete-writing-scroll-content").assertIsDisplayed()
        assertAnswerFitsBesideIllustration()
    }

    @Test fun longFinalWritingRemainsReachableInsideTheExpandedWritingPaper() {
        val longChinese = "这是需要完整展示并允许继续向下滚动的重点句。".repeat(4)
        val sentences = (1..4).map {
            FixedLearningSentence("s$it", "A complete English sentence number $it.", "$it $longChinese", true)
        }
        val actions = mutableListOf<CompleteWritingAction>()
        render(CompleteWritingUiState(
            chapter = FixedLearningChapter("c1", 1, sentences),
            lockedTargets = emptyList(),
            phase = CompleteWritingPhase.FINAL_BATCH,
            finalInputs = sentences.associate { it.sentenceId to "" },
        ), actions::add)

        val scroll = compose.onNodeWithTag("complete-writing-scroll-content")
        val submit = compose.onNodeWithText("提交")
        val footer = submit.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val viewport = scroll.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val range = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        val distance = range.maxValue()
        assertTrue("Four long prompts must require scrolling", distance > viewport.height)
        sentences.forEach { sentence ->
            val prompt = compose.onNodeWithTag("learning-chinese-${sentence.sentenceId}")
            val layouts = mutableListOf<TextLayoutResult>()
            prompt.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
            val layout = layouts.single()
            assertTrue("The pronunciation control must leave a readable paragraph: ${layout.size}, ${layout.lineCount} lines",
                layout.size.width >= viewport.width * .60f && layout.lineCount <= 10 &&
                    layout.getLineEnd(layout.lineCount - 1) == sentence.textZh.length)
        }
        val positions = mutableListOf(range.value())
        // Keep the six-swipe budget and stop when the full fourth answer is in view.
        while (range.value() < distance && positions.size <= 6) {
            scroll.performTouchInput { swipeUp(durationMillis = 220) }
            compose.waitForIdle()
            positions += range.value()
            assertEquals(footer, submit.fetchSemanticsNode().boundsInRoot)
        }
        if (InstrumentationRegistry.getArguments().getString("capturePractice") == "true") {
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            try {
                val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "practice-26-long.png")
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally { bitmap.recycle() }
        }
        val trace = "viewport=$viewport distance=$distance positions=$positions"
        assertEquals("Touch must reach the bottom: $trace", distance, range.value(), 1f)
        assertTrue("Each swipe must advance the scroll: $trace", positions.zipWithNext().all { (a, b) -> b > a })
        val last = compose.onNodeWithTag("complete-writing-input-s4").assertIsDisplayed()
        val item = last.fetchSemanticsNode()
        assertTrue("The entire last answer must be visible: $trace",
            item.boundsInRoot.height >= item.layoutInfo.height - 1f && item.boundsInRoot.bottom <= viewport.bottom + 1f)
        last.performTextReplacement("My fourth answer.")
        assertEquals(CompleteWritingAction.FinalInputChanged("s4", "My fourth answer."), actions.last())
    }

    private fun assertAnswerFitsBesideIllustration() {
        val illustration = compose.onNodeWithTag("complete-writing-notebook").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithText("英文已隐藏").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val answer = compose.onNodeWithTag("complete-writing-input-single").fetchSemanticsNode().boundsInRoot
        val viewport = compose.onNodeWithTag("complete-writing-scroll-content").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("The full answer area stays clear of both illustration and tape",
            illustration.right < answer.left && label.right < answer.left && answer.width > illustration.width * 2 &&
                answer.top >= viewport.top && answer.bottom <= viewport.bottom)
    }

    private fun render(state: CompleteWritingUiState, onAction: (CompleteWritingAction) -> Unit = {}) {
        compose.setContent { RlTheme { RlPaperBackground { CompleteWritingScreen(state, onAction) } } }
        compose.waitForIdle()
    }

    private fun singleState(phase: CompleteWritingPhase) = CompleteWritingUiState(
        chapter = FixedLearningChapter("c1", 1, listOf(
            FixedLearningSentence("s1", "It is a beautiful day today.", "今天是美好的一天。", true),
        )),
        lockedTargets = emptyList(),
        phase = phase,
    )
}
