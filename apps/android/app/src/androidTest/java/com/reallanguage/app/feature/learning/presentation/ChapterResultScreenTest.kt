package com.reallanguage.app.feature.learning.presentation

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.activity.ComponentActivity
import android.graphics.Bitmap
import android.content.pm.ActivityInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.platform.testTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.feature.learning.domain.ChapterArchiveSummary
import com.reallanguage.app.feature.learning.domain.ChapterReinforcementItem
import com.reallanguage.app.feature.learning.domain.ChapterResultCategory
import com.reallanguage.app.feature.learning.domain.ChapterResultSummaryItem
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class ChapterResultScreenTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()
    @Before fun landscape() {
        composeRule.activityRule.scenario.onActivity { configureFocusedLearningWindow(it.window) }
        composeRule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        composeRule.waitUntil(5_000) {
            composeRule.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }

    @Test fun referenceViewportKeepsTheLedgerAndReinforcementSideBySideAboveTheFooter() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                Box(Modifier.size(800.dp, 360.dp).testTag("result-reference")) {
                    RlTheme { ChapterResultScreen(ChapterResultUiState("c1", "cmd", chapterNumber = 1,
                        summary = ChapterArchiveSummary("c1", listOf(ChapterResultSummaryItem(ChapterResultCategory.SENTENCE, "整句会写", 2, 2)), true)), {}) }
                }
            }
        }
        fun bounds(tag: String) = composeRule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val panel = bounds("learning-page-scroll-viewport")
        val ledger = bounds("chapter-result-ledger-SENTENCE")
        val reinforcement = bounds("chapter-result-reinforcement-paper")
        assertTrue("Ledger and practice text should share the same sheet",
            panel.left <= ledger.left && ledger.right <= reinforcement.left && reinforcement.right <= panel.right + 1f)
        val divider = panel.left + panel.width * .32f
        assertEquals("The 32% ledger reserves its 16dp inner margin", divider - 16f * 2, ledger.right, 2f)
        assertEquals("The reinforcement column starts after the divider and 22dp gap",
            divider + (1f + 22f) * 2, reinforcement.left, 2f)
        assertTrue("The right column must open next to the ledger",
            reinforcement.top <= ledger.top && reinforcement.bottom >= ledger.bottom)
        val footer = bounds("chapter-result-footer")
        val next = composeRule.onNodeWithText("进入下一章").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("The action stays below the paper and right aligned",
            next.top >= panel.bottom && abs(next.right - footer.right) < 2f)
    }

    @Test fun shortenedPracticeGroupsSentenceAbilitiesAndCountsEachUnfinishedItem() {
        val sentence = "Could you pick me up at six?"
        val pattern = "Could you + verb (infinitive) + ...?"
        val summary = ChapterArchiveSummary("c1", listOf(
            ChapterResultSummaryItem(ChapterResultCategory.SENTENCE, "整句能力", 1, 3),
            ChapterResultSummaryItem(ChapterResultCategory.PATTERN, "句式能力", 1, 2),
            ChapterResultSummaryItem(ChapterResultCategory.INCOMPLETE, "未完成", 3, 3),
        ), hasNextChapter = false, shortened = true, reinforcementItems = listOf(
            ChapterReinforcementItem("s1", "FULL_SPEAKING", "speech", sentence),
            ChapterReinforcementItem("s1", "SCENE_RESPONSE", "scene", sentence),
            ChapterReinforcementItem("s1", "PATTERN_SPEAKING", "pattern", pattern,
                "用于礼貌提出请求的固定句式，表示委婉地请对方做某事。"),
        ))
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                Box(Modifier.size(800.dp, 360.dp).testTag("result-study-window")) {
                    RlTheme { ChapterResultScreen(ChapterResultUiState("c1", "cmd", summary = summary), {}) }
                }
            }
        }
        composeRule.onNodeWithText("本次练习已归档").assertIsDisplayed()
        composeRule.onNodeWithText("本章已完成并归档").assertDoesNotExist()
        composeRule.onAllNodesWithText(sentence).assertCountEquals(1)
        composeRule.onAllNodesWithText(pattern).assertCountEquals(1)
        composeRule.onNodeWithText("1 / 3").assertIsDisplayed()
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()
        composeRule.onNodeWithText("3 项").assertIsDisplayed()
        composeRule.onNodeWithTag("chapter-reinforcement-group-s1-speech").assertIsDisplayed()
        composeRule.onNodeWithTag("chapter-reinforcement-group-s1-scene").assertDoesNotExist()
        composeRule.onNodeWithTag("chapter-reinforcement-s1-FULL_SPEAKING-speech").assertTextEquals("整句会说").assertIsDisplayed()
        composeRule.onNodeWithTag("chapter-reinforcement-s1-SCENE_RESPONSE-scene").assertTextEquals("场景回应").assertIsDisplayed()
        composeRule.onNodeWithTag("chapter-reinforcement-s1-PATTERN_SPEAKING-pattern").assertTextEquals("句式会说").assertIsDisplayed()
        if (InstrumentationRegistry.getArguments().getString("capturePractice") == "true") {
            val bitmap = composeRule.onNodeWithTag("result-study-window").captureToImage().asAndroidBitmap()
            try {
                val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "practice-31-result.png")
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test fun shortScreenCanReadEveryResultWithoutLosingTheNextButton() {
        val actions = mutableListOf<ChapterResultAction>()
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1.5f)) {
                Box(Modifier.size(800.dp, 320.dp).testTag("short-result")) {
                    RlTheme { ChapterResultScreen(ChapterResultUiState("c1", "cmd", summary = ChapterArchiveSummary(
                        "c1", (1..8).map { ChapterResultSummaryItem(ChapterResultCategory.SENTENCE, "第${it}项较长的真实学习结果", 1, 2) }, true,
                    )), actions::add) }
                }
            }
        }
        val footerBefore = composeRule.onNodeWithTag("chapter-result-footer").getUnclippedBoundsInRoot()
        val titleBefore = composeRule.onNodeWithText("本章结果").assertIsDisplayed().getUnclippedBoundsInRoot()
        val rightBefore = composeRule.onNodeWithTag("chapter-result-reinforcement-paper").getUnclippedBoundsInRoot()
        composeRule.onNode(hasText("第8项较长的真实学习结果") and
            hasAnyAncestor(hasTestTag("chapter-result-scroll-viewport"))).performScrollTo().assertIsDisplayed()
        val footerAfter = composeRule.onNodeWithTag("chapter-result-footer").getUnclippedBoundsInRoot()
        assertEquals("The next/later footer must not move when results scroll", footerBefore, footerAfter)
        assertEquals(titleBefore, composeRule.onNodeWithText("本章结果").assertIsDisplayed().getUnclippedBoundsInRoot())
        assertEquals(rightBefore, composeRule.onNodeWithTag("chapter-result-reinforcement-paper").getUnclippedBoundsInRoot())
        val button = composeRule.onNodeWithText("进入下一章").getUnclippedBoundsInRoot()
        val root = composeRule.onNodeWithTag("short-result").getUnclippedBoundsInRoot()
        assertTrue(button.bottom <= root.bottom)
        composeRule.onNodeWithText("进入下一章").assertIsDisplayed().performClick()
        assertTrue(actions == listOf(ChapterResultAction.EnterNextChapterRequested))
    }

    @Test
    fun showsArchivedSummaryAndDispatchesNextChapter() {
        val actions = mutableListOf<ChapterResultAction>()
        val state = ChapterResultUiState(
            chapterId = "c1",
            commandId = "cmd",
            chapterNumber = 1,
            summary = ChapterArchiveSummary(
                chapterId = "c1",
                items = listOf(
                    ChapterResultSummaryItem(ChapterResultCategory.SENTENCE, "整句会写", 2, 2),
                    ChapterResultSummaryItem(ChapterResultCategory.PATTERN, "句式已练习", 1, 1),
                ),
                hasNextChapter = true,
            ),
        )

        composeRule.setContent { RlTheme { ChapterResultScreen(state, actions::add) } }

        composeRule.onNodeWithTag("chapter-result-summary").assertIsDisplayed()
        composeRule.onNodeWithText("本章已完成并归档").assertIsDisplayed()
        composeRule.onNodeWithText("整句会写").assertIsDisplayed()
        composeRule.onNodeWithText("进入下一章").assertIsDisplayed().performClick()
        assert(actions == listOf(ChapterResultAction.EnterNextChapterRequested))
    }

    @Test
    fun completedLastChapterKeepsCompletionOnTheSheetAndReturnInTheFixedFooter() {
        val actions = mutableListOf<ChapterResultAction>()
        val state = ChapterResultUiState(
            chapterId = "c1",
            commandId = "cmd",
            chapterNumber = 1,
            summary = ChapterArchiveSummary(
                chapterId = "c1",
                items = listOf(
                    ChapterResultSummaryItem(ChapterResultCategory.SENTENCE, "整句能力", 3, 3),
                    ChapterResultSummaryItem(ChapterResultCategory.MEANING, "词义与固定搭配", 1, 1),
                    ChapterResultSummaryItem(ChapterResultCategory.CORRECTION, "订正", 1, 1),
                ),
                hasNextChapter = false,
            ),
        )

        val capture = InstrumentationRegistry.getArguments().getString("chapterResultCapture") == "after"
        composeRule.setContent {
            if (capture) {
                Box(Modifier.fillMaxSize().testTag("completed-result-reference")) {
                    RlTheme { ChapterResultScreen(state, actions::add) }
                }
            } else {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                    Box(Modifier.size(836.dp, 470.5.dp).testTag("completed-result-reference")) {
                        RlTheme { ChapterResultScreen(state, actions::add) }
                    }
                }
            }
        }

        composeRule.onNodeWithText("完成结果已保存在本机。").assertDoesNotExist()
        val completionPaper = composeRule.onNodeWithTag("chapter-result-reinforcement-paper")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val ribbon = composeRule.onNodeWithTag("chapter-result-complete-ribbon")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val seal = composeRule.onNodeWithTag("chapter-result-complete-seal")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("The completion seal must sit directly after the completion ribbon", seal.left >= ribbon.right)
        val sealCenterY = (seal.top.value + seal.bottom.value) / 2f
        val ribbonCenterY = (ribbon.top.value + ribbon.bottom.value) / 2f
        assertTrue("The seal and completion ribbon must share one visual row",
            abs(sealCenterY - ribbonCenterY) <= 8f)
        assertTrue("The seal must stay inside the completion paper", seal.right <= completionPaper.right && seal.bottom <= completionPaper.bottom)

        val correction = composeRule.onNodeWithTag("chapter-result-ledger-CORRECTION")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val returnHome = composeRule.onNodeWithText("返回首页").assertIsDisplayed().getUnclippedBoundsInRoot()
        val footer = composeRule.onNodeWithTag("chapter-result-footer").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Return home stays in the fixed footer beneath both columns",
            returnHome.top >= correction.bottom && returnHome.top >= completionPaper.bottom &&
                returnHome.left >= footer.left && returnHome.right <= footer.right && returnHome.bottom <= footer.bottom)
        if (capture) {
            val output = File(requireNotNull(composeRule.activity.getExternalFilesDir(null)), "chapter-result-final.png")
            val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            try {
                output.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                bitmap.recycle()
            }
        }
        composeRule.onNodeWithText("返回首页").performClick()
        assertTrue(actions == listOf(ChapterResultAction.ReturnHomeRequested))
    }
}
