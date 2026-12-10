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

    @Test fun realThreeLineDialogueKeepsAlignedColumnsAndStandardApostrophes() {
        val chapter = FixedLearningChapter("real", 1, listOf(
            FixedLearningSentence("s1", "Yeah, I get really happy when I’ m eating.", "用户：嗯，吃饭时我会很开心。", true),
            FixedLearningSentence("s2", "That’ s nice.", "对方：那挺好的。", false),
            FixedLearningSentence("s3", "Just enjoy it for now.", "你就先享受吧。", false),
        ))
        composeRule.setContent { RlTheme {
            CompositionLocalProvider(LocalLearningExitAction provides {}) {
                ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), {})
            }
        } }

        assertOriginalLearningHoleRatio(composeRule.onNodeWithTag("learning-round-hole-strip"))
        composeRule.onNodeWithText("Yeah, I get really happy when I'm eating.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("That's nice.").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodes(hasText("I’ m") or hasText("That’ s"), useUnmergedTree = true).assertCountEquals(0)
        val ledgerNode = composeRule.onNodeWithTag("chapter_entry_sentences").fetchSemanticsNode()
        val screenshot = java.io.File(composeRule.activity.getExternalFilesDir(null), "chapter-entry-three-line.png")
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().let { bitmap ->
            screenshot.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        composeRule.onNodeWithText("从基础讲解开始，每一步都使用同一组固定句子。").assertDoesNotExist()

        val dividerCenters = (1..3).map { index ->
            composeRule.onNodeWithTag("learning-divider-s$index").performScrollTo().assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot.center.x
        }
        dividerCenters.drop(1).forEach { center ->
            org.junit.Assert.assertEquals("每一行必须共用同一条中英文分栏线", dividerCenters.first(), center, 1f)
        }
        (1..3).forEach { index ->
            val english = composeRule.onNodeWithTag("learning-english-s$index").performScrollTo()
                .fetchSemanticsNode().boundsInRoot.center.y
            val chinese = composeRule.onNodeWithTag("learning-chinese-s$index").fetchSemanticsNode().boundsInRoot.center.y
            org.junit.Assert.assertEquals("第 $index 行中英文必须纵向居中对齐", english, chinese, 2f)
        }
        val phases = composeRule.onNodeWithTag("chapter_entry_stages").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("练习安排应在重点句下方", phases.top >= ledgerNode.boundsInRoot.bottom)
        val start = composeRule.onNodeWithTag("chapter_entry_start").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        (2..7).forEach { index ->
            val bounds = composeRule.onNodeWithTag("chapter_entry_stage_LR-0$index").assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            org.junit.Assert.assertTrue("练习设置不能遮挡开始学习", bounds.bottom <= start.top)
        }
        (8..9).forEach { index ->
            val bounds = composeRule.onNodeWithTag("chapter_entry_stage_LR-0$index").assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            org.junit.Assert.assertTrue("附加练习不能遮挡开始学习", bounds.bottom <= start.top || bounds.right <= start.left)
        }
    }

    @Test
    fun showsFixedChapterJourneyAndStartsWithRealAction() {
        val actions = mutableListOf<ChapterEntryAction>()
        val chapter = FixedLearningChapter(
            "c1",
            1,
            listOf(
                FixedLearningSentence("s1", "I was nervous.", "我本来有点紧张。", false),
                FixedLearningSentence("s2", "I explained my idea clearly.", "我把想法讲清楚了。", true),
            ),
        )

        composeRule.setContent {
            RlTheme { ChapterEntryScreen(ChapterEntryUiState(chapter = chapter), actions::add) }
        }

        composeRule.onNodeWithText("学习准备").assertIsDisplayed()
        composeRule.onNodeWithText("重点句 1 / 2").assertIsDisplayed()
        composeRule.onNodeWithTag("chapter_entry_sentences").assertIsDisplayed()
        composeRule.onNodeWithTag("chapter_entry_stages").assertIsDisplayed()
        composeRule.onNodeWithText("基础讲解").assertIsDisplayed()
        composeRule.onNodeWithText("场景回应").assertIsDisplayed()
        composeRule.onNodeWithTag("chapter_entry_start").performClick()
        assert(actions.contains(ChapterEntryAction.StartRequested))
    }

    @Test
    fun groupedExerciseChoicesKeepRequiredAndUnavailableStepsLocked() {
        val chapter = FixedLearningChapter(
            "c1", 1,
            listOf(FixedLearningSentence("s1", "I feel ready.", "我准备好了。", true)),
        )
        val available = setOf("LR-02", "LR-03", "LR-04", "LR-05", "LR-06", "LR-08", "LR-09")
        val selection = mutableStateOf(available)
        composeRule.setContent {
            RlTheme {
                ChapterEntryScreen(
                    ChapterEntryUiState(chapter = chapter),
                    onAction = {},
                    selectedModules = selection.value,
                    availableModules = available,
                    patternUnavailable = true,
                    onModuleToggle = { selection.value = selection.value - it },
                )
            }
        }

        val explanations = composeRule.onNodeWithTag("chapter_entry_stage_LR-02")
        explanations.assert(hasAnyAncestor(hasTestTag("chapter_entry_phase_0"))).assertIsNotEnabled().assertIsOn()
        composeRule.onNodeWithTag("chapter_entry_stage_LR-04")
            .assert(hasAnyAncestor(hasTestTag("chapter_entry_phase_1"))).assertIsOn().performClick()
        composeRule.onNodeWithTag("chapter_entry_stage_LR-04").assertIsOff()
        composeRule.onNodeWithTag("chapter_entry_stage_LR-07")
            .assert(hasAnyAncestor(hasTestTag("chapter_entry_phase_2"))).assertIsNotEnabled().assertIsOff()
        composeRule.onNodeWithText("无句式", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("本次共 6 步").assertIsDisplayed()
    }

    @Test
    fun repetitionSelectorsShowPrototypeDefaultsAndUpdateTheChosenCount() {
        val chapter = FixedLearningChapter(
            "c1", 1,
            listOf(FixedLearningSentence("s1", "I feel ready.", "我准备好了。", true)),
        )
        val available = (2..9).map { "LR-0$it" }.toSet()
        val counts = mutableStateOf(emptyMap<String, Int>())
        composeRule.setContent {
            RlTheme {
                ChapterEntryScreen(
                    ChapterEntryUiState(chapter = chapter),
                    onAction = {},
                    availableModules = available,
                    selectedModules = available.filterTo(mutableSetOf()) { counts.value[it] != 0 },
                    repetitionCounts = counts.value,
                    onRepetitionChange = { module, count -> counts.value = counts.value + (module to count) },
                )
            }
        }

        val defaults = mapOf("LR-03" to "1 遍", "LR-04" to "2 次", "LR-05" to "2 遍",
            "LR-06" to "5 轮", "LR-07" to "2 个场景")
        defaults.forEach { (module, default) ->
            composeRule.onNodeWithTag("chapter_entry_stage_$module").assertIsDisplayed().assertTextContains(default)
        }
        val rowsByPhase = (2..7).chunked(2).map { modules ->
            modules.map { module ->
                composeRule.onNodeWithTag("chapter_entry_stage_LR-0$module").fetchSemanticsNode().boundsInRoot
            }
        }
        rowsByPhase.forEach { (first, second) ->
            org.junit.Assert.assertEquals(first.left, second.left, 1f)
            org.junit.Assert.assertEquals(first.width, second.width, 1f)
            org.junit.Assert.assertTrue("同一阶段的练习应纵向排列", first.bottom <= second.top)
        }
        rowsByPhase.zipWithNext().forEach { (left, right) ->
            org.junit.Assert.assertTrue("三个阶段应横向排列", left.first().right <= right.first().left)
        }
        composeRule.onNodeWithTag("chapter_entry_stage_LR-05").performClick()
        composeRule.onNodeWithTag("chapter_entry_repeat_LR-05_5").performScrollTo().performClick()
        composeRule.onNodeWithTag("chapter_entry_stage_LR-05").assertTextContains("5 遍").performClick()
        composeRule.onNodeWithTag("chapter_entry_repeat_LR-05_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("chapter_entry_stage_LR-05").assertTextContains("0 遍")
        composeRule.onNodeWithText("本次共 7 步").assertIsDisplayed()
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
