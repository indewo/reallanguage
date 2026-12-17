package com.reallanguage.app.feature.settings.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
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
import com.reallanguage.app.feature.formation.domain.LearningTargetExtractionStage
import com.reallanguage.app.feature.formation.presentation.LearningTargetLoadingScreen
import com.reallanguage.app.feature.formation.presentation.LearningTargetLoadingUiState
import com.reallanguage.app.feature.home.domain.IncompleteLearningEntry
import com.reallanguage.app.feature.home.domain.OrdinarySourceType
import com.reallanguage.app.feature.home.domain.ResumeLearningKind
import com.reallanguage.app.feature.home.presentation.*
import com.reallanguage.app.feature.settings.domain.InitialSettingsDraft
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Controlled presentation states for the approved 800 × 360 dp canvas. No account or server. */
class FirstStepsPracticeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun approvedPagesKeepTheCompleteCopyAndControlsOnTheInitialSheet() {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            configureFocusedLearningWindow(it.window)
        }
        compose.waitUntil(5_000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        val step = mutableStateOf(1)
        val selected = InitialSettingsDraft(formalityLevel = 4, slangEnabled = true, styleReference = "清晰、自然、有分寸",
            voiceEnabled = true, autoPlayEnabled = true, speechSpeedLevel = 3)
        val entry = IncompleteLearningEntry("isolated", OrdinarySourceType.TRANSLATION, "Could you pick me up at six?",
            1, "LR-01", "学习准备", ResumeLearningKind.ORDINARY)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                RlTheme {
                    Box(Modifier.requiredSize(800.dp, 360.dp).consumeWindowInsets(WindowInsets.safeDrawing)
                        .testTag("first-steps-window")) {
                        val page = step.value
                        when (page) {
                            in 1..4 -> InitialSettingsScreen(
                                InitialSettingsUiState(
                                    step = if (page <= 2) InitialSettingsStep.EXPRESSION_BASICS else InitialSettingsStep.VOICE_SETTINGS,
                                    draft = if (page % 2 == 0) selected else InitialSettingsDraft(),
                                    continueEnabled = page % 2 == 0,
                                ), {})
                            5 -> DailyReminderIntroContent(DailyReminderIntroUiState(), {})
                            in 6..8 -> LearningTargetLoadingScreen(LearningTargetLoadingUiState(
                                processing = page == 6, failed = page > 6, reconciliationRequired = page == 8,
                                stage = LearningTargetExtractionStage.EXTRACTING_TARGETS), {})
                            else -> IncompleteLearningScreen(IncompleteLearningUiState(
                                entries = if (page == 9) listOf(entry) else emptyList(), loading = false), {})
                        }
                    }
                }
            }
        }
        val pages = listOf("01-expression", "02-expression-chosen", "03-voice", "04-voice-chosen",
            "05-reminder", "06-processing", "07-failed", "08-reconcile", "09-unfinished", "32-empty")
        for (name in pages) {
            val page = name.take(2).toInt()
            compose.runOnIdle { step.value = page }
            when (page) {
                1, 2 -> {
                    whole("告诉我们，\n你希望英语听起来是什么样子。", 2)
                    whole("正式／随意程度")
                    whole("AI 角色参考")
                    whole("继续")
                    if (page == 2) compose.onNodeWithTag("settings-style-reference-input").assertTextEquals(selected.styleReference)
                }
                3, 4 -> {
                    whole("选择喜欢的声音，\n让英语更自然地进入生活。", 2)
                    whole("自动播放")
                    whole("更快")
                    whole("完成设置")
                }
                5 -> {
                    whole("开启后，系统才会请求通知权限。你可以随时在设置中关闭。")
                    whole("用于提示你继续未完成的学习或开始今天的回顾。")
                    whole("暂不开启")
                    whole("开启提醒")
                }
                in 6..8 -> {
                    whole("提取词汇与句式")
                    whole("已完成")
                    whole("待处理")
                    whole(if (page == 6) "正在整理" else "未完成")
                    if (page != 6) {
                        whole("返回修改表达")
                        whole(if (page == 8) "检查恢复状态" else "重试")
                    }
                }
                9 -> {
                    whole(entry.sourceLabelZh)
                    whole("学习准备")
                    whole("继续")
                }
                32 -> {
                    whole("暂无未完成学习")
                    whole("当前没有可继续的普通学习。")
                }
            }
            if (InstrumentationRegistry.getArguments().getString("capturePractice") == "true") {
                val image = compose.onNodeWithTag("first-steps-window").captureToImage().asAndroidBitmap()
                try {
                    val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "practice-$name.png")
                    file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                } finally { image.recycle() }
            }
        }
    }

    private fun whole(text: String, lines: Int = 1) {
        val node = compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val layout = layouts.single()
        val bounds = node.fetchSemanticsNode().boundsInRoot
        assertEquals("Line count for [$text]", lines, layout.lineCount)
        assertEquals("Last visible character for [$text]", text.length, layout.getLineEnd(lines - 1))
        for (line in 0 until lines) {
            val width = layout.getLineRight(line) - layout.getLineLeft(line)
            assertTrue("[$text] line=$line width=$width bottom=${layout.getLineBottom(line)} visible=$bounds",
                !layout.isLineEllipsized(line) && width <= bounds.width + 1f && layout.getLineBottom(line) <= bounds.height + 1f)
        }
    }
}
