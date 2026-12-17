package com.reallanguage.app.feature.settings.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.settings.domain.InitialSettingsCompletionResult
import com.reallanguage.app.feature.settings.domain.InitialSettingsDraft
import com.reallanguage.app.feature.settings.domain.InitialSettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Exercise the production validator and editor with an isolated in-memory settings repository. */
class InitialSettingsScreenTest {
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

    @Test fun firstStepShowsAllRequiredChoicesAndOptionalStyleBeforeScrolling() {
        compose.setContent { RlTheme { InitialSettingsScreen(InitialSettingsUiState(), {}) } }
        listOf("表达基础", "正式／随意程度", "更正式", "更随意", "使用俚语", "不使用", "适量使用",
            "表达风格", "AI 角色参考", "选填", "1 / 2").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        listOf("settings-editorial-intro", "settings-expression-paper-sheet", "settings-formality-scale",
            "settings-slang-sheet", "settings-style-reference-input").forEach(::assertFullyVisible)
        assertCaptionFits()
        for (level in 1..5) compose.onNodeWithTag("settings-formality-scale-$level").assertIsDisplayed().assertIsNotSelected()
        compose.onNodeWithTag("settings-continue-action").assertIsNotEnabled()
        listOf("跳过", "专八", "学习单词池").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test fun bothStepsKeepSelectionsOnBackAndSaveVoiceOffWithoutAutoplay() {
        val writes = mutableListOf<InitialSettingsDraft>()
        val style = "清晰、自然、有分寸，像一位耐心的同事。说明复杂问题时，先给结论，再举例。"
        val model = InitialSettingsViewModel(ConfirmedInitialSettingsValidator, object : InitialSettingsRepository {
            override suspend fun complete(settings: InitialSettingsDraft): InitialSettingsCompletionResult {
                writes += settings
                return if (writes.size == 1) InitialSettingsCompletionResult.Failed(retryable = true)
                    else InitialSettingsCompletionResult.Completed
            }
        })
        compose.setContent { RlTheme {
            InitialSettingsScreen(model.uiState.collectAsState().value, model::onAction)
        } }
        click("settings-formality-scale-4")
        compose.onNodeWithTag("settings-continue-action").assertIsNotEnabled()
        click("settings-slang-enabled")
        compose.onNodeWithTag("settings-style-reference-input").performTextReplacement(style)
        compose.onNodeWithTag("settings-style-reference-input").assertTextEquals(style)
        compose.onNodeWithTag("settings-continue-action").performClick()
        compose.onNodeWithText("2 / 2").assertIsDisplayed()
        listOf("settings-voice-editorial-intro", "settings-voice-toggle", "settings-autoplay-toggle",
            "settings-speech-speed").forEach(::assertFullyVisible)
        compose.onNodeWithTag("settings-autoplay-toggle").assertIsNotEnabled()
        compose.onNodeWithText("声线选择").assertDoesNotExist()
        click("settings-voice-toggle")
        click("settings-speech-speed-2")
        compose.onNodeWithTag("settings-continue-action").assertIsNotEnabled()
        click("settings-autoplay-toggle")
        compose.onNodeWithTag("settings-continue-action").assertIsEnabled()
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithTag("settings-formality-scale-4").assertIsSelected()
        compose.onNodeWithTag("settings-slang-enabled").assertIsSelected()
        compose.onNodeWithTag("settings-style-reference-input").assertTextEquals(style)
        click("settings-continue-action")
        compose.onNodeWithTag("settings-autoplay-toggle").assertIsSelected()
        compose.onNodeWithTag("settings-speech-speed-2").assertIsSelected()
        click("settings-voice-toggle-off")
        compose.onNodeWithTag("settings-autoplay-toggle").assertIsNotEnabled().assertIsNotSelected()
        click("settings-continue-action")
        compose.onNodeWithText("设置保存失败，请稍后重试").assertIsDisplayed()
        click("settings-continue-action")
        val expected = InitialSettingsDraft(formalityLevel = 4, slangEnabled = true,
            styleReference = style, voiceEnabled = false, autoPlayEnabled = false, speechSpeedLevel = 2)
        compose.runOnIdle { assertEquals(listOf(expected, expected), writes) }
    }

    @Test fun shortLandscapeKeepsEveryControlInsideThePageAndFooterFixedAtDoubleFont() {
        val large = mutableStateOf(false)
        val step = mutableStateOf(InitialSettingsStep.EXPRESSION_BASICS)
        val actions = mutableListOf<InitialSettingsAction>()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, if (large.value) 2f else 1f)) {
                RlTheme {
                    Box(Modifier.requiredSize(667.dp, 320.dp).consumeWindowInsets(WindowInsets.safeDrawing)
                        .testTag("initial-viewport")) {
                        InitialSettingsScreen(InitialSettingsUiState(step = step.value), actions::add)
                    }
                }
            }
        }
        listOf("settings-slang-disabled", "settings-formality-scale-1", "settings-formality-scale-5",
            "settings-style-reference-input", "settings-continue-action").forEach(::assertFullyVisible)
        assertCaptionFits()
        compose.runOnIdle { step.value = InitialSettingsStep.VOICE_SETTINGS }
        listOf("settings-voice-toggle", "settings-speech-speed-5", "settings-continue-action").forEach(::assertFullyVisible)
        compose.runOnIdle { large.value = true }
        val button = compose.onNodeWithTag("settings-continue-action")
        val before = button.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("settings-speech-speed-5").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("更快").performScrollTo().assertIsDisplayed()
        assertEquals(before, button.fetchSemanticsNode().boundsInRoot)
        val text = "完成设置"
        val label = compose.onNodeWithText(text, useUnmergedTree = true)
        val visible = label.fetchSemanticsNode().boundsInRoot.intersect(before)
        val results = mutableListOf<TextLayoutResult>()
        label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(results)) }
        val layout = results.single()
        assertTrue("The action label has to fit in one visible line. Layout=${layout.size} visible=$visible",
            layout.lineCount == 1 && !layout.isLineEllipsized(0) && layout.getLineEnd(0) == text.length &&
                layout.getLineBottom(0) <= visible.height + 1f &&
                text.indices.all { index ->
                    val glyph = layout.getBoundingBox(index)
                    glyph.left >= -1f && glyph.right <= visible.width + 1f
                })
        assertEquals(listOf(InitialSettingsAction.SpeechSpeedChanged(5)), actions)
    }

    private fun click(tag: String) {
        compose.onNodeWithTag(tag).assertIsDisplayed().assertIsEnabled().performTouchInput { click(center) }
    }

    private fun assertCaptionFits() {
        val node = compose.onNodeWithTag("first-steps-caption").assertIsDisplayed()
        val bounds = node.fetchSemanticsNode().boundsInRoot
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val layout = layouts.single()
        val copy = layout.layoutInput.text.text
        assertEquals("告诉我们，你希望英语听起来是什么样子。", copy.replace("\n", ""))
        assertEquals("The last word must stay on the second line", 2, layout.lineCount)
        assertEquals(copy.length, layout.getLineEnd(1))
        for (line in 0..1) {
            val width = layout.getLineRight(line) - layout.getLineLeft(line)
            assertTrue("Caption line $line must be fully visible, width=$width bounds=$bounds",
                !layout.isLineEllipsized(line) && width <= bounds.width + 1f && layout.getLineBottom(line) <= bounds.height + 1f)
        }
    }

    private fun assertFullyVisible(tag: String) {
        val node = compose.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode()
        assertEquals("$tag width", node.size.width.toFloat(), node.boundsInRoot.width, 1f)
        assertEquals("$tag height", node.size.height.toFloat(), node.boundsInRoot.height, 1f)
    }
}
