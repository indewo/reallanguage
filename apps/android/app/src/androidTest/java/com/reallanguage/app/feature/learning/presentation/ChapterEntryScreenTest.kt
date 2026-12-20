package com.reallanguage.app.feature.learning.presentation

import androidx.compose.ui.test.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.core.app.defaultPracticeCounts
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import org.junit.Rule
import org.junit.Test

class ChapterEntryScreenTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @org.junit.Before fun landscape() {
        composeRule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            com.reallanguage.app.core.app.configureFocusedLearningWindow(it.window)
        }
        composeRule.waitUntil(5_000) { composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
    }

    @Test fun focusStripCyclesOnlyFocusSentencesAndKeepsStandardApostrophes() {
        val chapter = FixedLearningChapter("c1", 1, listOf(
            FixedLearningSentence("s1", "Yeah, I get really happy when I’ m eating.", "用户：嗯，吃饭时我会很开心。", true),
            FixedLearningSentence("s2", "That’ s nice.", "对方：那挺好的。", false),
            FixedLearningSentence("s3", "Just enjoy it for now.", "你就先享受吧。", true),
        ))
        composeRule.setContent { RlTheme {
            CompositionLocalProvider(LocalLearningExitAction provides {}) {
                ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), {})
            }
        } }
        val sheet = composeRule.onNodeWithTag("learning-context-paper").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        // The shared sheet draws its binding on a full-size canvas instead of scaling a bitmap strip.
        val ruling = composeRule.onNodeWithTag("learning-round-hole-strip").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(sheet, ruling)
        composeRule.onNodeWithText("Yeah, I get really happy when I'm eating.").assertIsDisplayed()
        composeRule.onNodeWithText("重点句 1 / 2").assertIsDisplayed()
        composeRule.onNodeWithTag("chapter_entry_next_focus").performClick()
        composeRule.onNodeWithText("重点句 2 / 2").assertIsDisplayed()
        composeRule.onNodeWithText("Just enjoy it for now.").assertIsDisplayed()
        composeRule.onNodeWithText("That's nice.").assertDoesNotExist()
        composeRule.onNodeWithTag("chapter_entry_next_focus").performClick()
        composeRule.onNodeWithText("重点句 1 / 2").assertIsDisplayed()
        val ledger = composeRule.onNodeWithTag("chapter_entry_sentences").fetchSemanticsNode().boundsInRoot
        val start = composeRule.onNodeWithTag("chapter_entry_start").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        repeat(3) { index ->
            val bounds = composeRule.onNodeWithTag("chapter_entry_phase_$index").assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            org.junit.Assert.assertTrue("练习卡片应在重点句和开始学习之间", bounds.top >= ledger.bottom && bounds.bottom <= start.top)
        }
    }

    @Test
    fun showsFixedChapterJourneyAndStartsWithRealAction() {
        val actions = mutableListOf<ChapterEntryAction>()
        val chapter = FixedLearningChapter("c1", 1, listOf(
            FixedLearningSentence("s1", "I was nervous.", "我本来有点紧张。", false),
            FixedLearningSentence("s2", "I explained my idea clearly.", "我把想法讲清楚了。", true),
        ))
        composeRule.setContent { RlTheme { ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), actions::add) } }
        composeRule.onNodeWithText("学习准备").assertIsDisplayed()
        composeRule.onNodeWithText("重点句").assertIsDisplayed()
        composeRule.onNodeWithTag("chapter_entry_stages").assertIsDisplayed()
        listOf("熟悉原句", "开口表达", "书写与应答").forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onNodeWithTag("chapter_entry_start").performClick()
        org.junit.Assert.assertEquals(listOf(ChapterEntryAction.StartRequested), actions)
    }

    @Test fun disableAutomaticDemoKeepExplanationAndSkipEveryOtherStage() {
        val chapter = FixedLearningChapter("c1", 1,
            listOf(FixedLearningSentence("s1", "I feel ready.", "我准备好了。", true)))
        val counts = mutableStateOf(defaultPracticeCounts.mapValues { 1 })
        composeRule.setContent { RlTheme {
            ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), {}, patternCount = 0, counts = counts.value,
                onRepetitionChange = { id, n -> counts.value = counts.value + (id to n) })
        } }
        fun tap(tag: String) = composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        tap("chapter_entry_phase_0")
        for (step in 2..5) tap("practice-editor-LR-0$step--1")
        composeRule.onNodeWithTag("practice-editor-done").performClick()
        tap("chapter_entry_phase_1")
        composeRule.onNodeWithText("无句式").assertIsDisplayed()
        tap("practice-editor-LR-06--1")
        composeRule.onNodeWithTag("practice-editor-done").performClick()
        tap("chapter_entry_phase_2")
        tap("practice-editor-toggle")
        tap("practice-editor-LR-09--1")
        composeRule.onNodeWithTag("practice-editor-done").performClick()
        composeRule.onNodeWithText("共 1 步", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("chapter_entry_start").assertIsEnabled()
        composeRule.onNodeWithTag("chapter_entry_detail").performClick()
        composeRule.onNodeWithText("不自动播").assertIsDisplayed()
        composeRule.onNodeWithText("无句式").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chapter_entry_stage_LR-08").performScrollTo().assertIsOff()
    }

    @Test fun practiceWindowsKeepTheLessonInPlaceThroughEditsAndDismissals() {
        val chapter = FixedLearningChapter("c1", 1,
            listOf(FixedLearningSentence("s1", "I feel ready.", "我准备好了。", true)))
        val counts = mutableStateOf(defaultPracticeCounts)
        composeRule.setContent { RlTheme {
            ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), {}, counts = counts.value,
                onRepetitionChange = { id, n -> counts.value = counts.value + (id to n) })
        } }
        fun positions() = listOf("sentences", "phase_0", "phase_1", "phase_2", "start").associateWith {
            composeRule.onNodeWithTag("chapter_entry_$it").fetchSemanticsNode().boundsInRoot
        }
        val initial = positions()
        fun assertStable(action: String) {
            composeRule.waitForIdle()
            org.junit.Assert.assertEquals(action, initial, positions())
        }
        composeRule.onNodeWithTag("chapter_entry_phase_0").performClick()
        composeRule.onNodeWithTag("practice-editor-LR-03-1").performScrollTo().performClick()
        assertStable("修改朗读次数")
        composeRule.onNodeWithTag("practice-editor-LR-03-0").performClick()
        composeRule.onNodeWithTag("chapter_entry_repeat_LR-03_2").assertIsDisplayed()
        assertStable("打开次数选择器")
        composeRule.onNodeWithTag("chapter_entry_repeat_LR-03_2").performClick()
        assertStable("关闭次数选择器")
        composeRule.onNodeWithTag("practice-editor-done").performClick()
        assertStable("完成调整")
        composeRule.onNodeWithTag("chapter_entry_phase_0").performClick()
        composeRule.onNodeWithTag("practice-editor-LR-03--1").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("取消调整").performClick()
        assertStable("取消调整")
        composeRule.runOnIdle { org.junit.Assert.assertEquals(defaultPracticeCounts + ("LR-03" to 2), counts.value) }
    }

    @Test fun stageEditorAllowsCancelAndCommitsOnlyExplicitChanges() {
        val chapter = FixedLearningChapter("c1", 1,
            listOf(FixedLearningSentence("s1", "I feel ready.", "我准备好了。", true)))
        val counts = mutableStateOf(defaultPracticeCounts)
        composeRule.setContent { RlTheme {
            ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), {}, counts = counts.value,
                onRepetitionChange = { id, n -> counts.value = counts.value + (id to n) })
        } }
        composeRule.onNodeWithTag("chapter_entry_phase_2").performClick()
        composeRule.onNodeWithTag("practice-editor-LR-09-1").assertIsNotEnabled()
        composeRule.onNodeWithTag("practice-editor-LR-09--1").performClick()
        composeRule.onNodeWithContentDescription("取消调整").performClick()
        composeRule.runOnIdle { org.junit.Assert.assertEquals(defaultPracticeCounts, counts.value) }
        composeRule.onNodeWithTag("chapter_entry_detail").performClick()
        composeRule.onNodeWithTag("chapter_entry_stage_LR-05").performScrollTo().assertTextContains("2 遍").performClick()
        composeRule.onNodeWithTag("practice-editor-LR-05-0").performScrollTo().performClick()
        composeRule.onNodeWithTag("chapter_entry_repeat_LR-05_5").performClick()
        composeRule.onNodeWithTag("practice-editor-done").performClick()
        composeRule.onNodeWithTag("chapter_entry_stage_LR-05").assertTextContains("5 遍")
        composeRule.runOnIdle { org.junit.Assert.assertEquals(defaultPracticeCounts + ("LR-05" to 5), counts.value) }
    }

    @Test
    fun focusBadgeLivesAboveSentenceAndNeverOverlapsTheExitAction() {
        val chapter = FixedLearningChapter(
            "c1", 1,
            listOf(FixedLearningSentence("s1", "It's a beautiful day today.", "今天是美好的一天。", true)),
        )
        composeRule.setContent { RlTheme {
            CompositionLocalProvider(LocalLearningExitAction provides {}) {
                ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), {})
            }
        } }
        val heading = composeRule.onNodeWithText("学习准备").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val badge = composeRule.onNodeWithTag("chapter_entry_focus_badge").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val exit = composeRule.onNodeWithTag("learning-header-exit").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("重点句角标应位于标题下方", badge.top >= heading.bottom)
        org.junit.Assert.assertTrue("重点句角标不得与退出学习重叠", badge.top >= exit.bottom || badge.right <= exit.left)
    }

    @Test
    fun enlargedTextStillKeepsFocusBadgeSeparateFromExitAction() {
        val chapter = FixedLearningChapter(
            "c1", 1,
            listOf(FixedLearningSentence("s1", "It's a beautiful day today.", "今天是美好的一天。", true)),
        )
        composeRule.setContent { RlTheme {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1.5f)) {
                CompositionLocalProvider(LocalLearningExitAction provides {}) {
                    ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), {})
                }
            }
        } }
        val badge = composeRule.onNodeWithTag("chapter_entry_focus_badge").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val exit = composeRule.onNodeWithTag("learning-header-exit").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("放大字体后重点句角标仍不得与退出学习重叠", badge.top >= exit.bottom || badge.right <= exit.left)
        composeRule.onNodeWithTag("chapter_entry_start").assertIsDisplayed()
    }
}
