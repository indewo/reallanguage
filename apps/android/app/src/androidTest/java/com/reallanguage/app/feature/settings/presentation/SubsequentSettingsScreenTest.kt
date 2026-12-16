package com.reallanguage.app.feature.settings.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.reallanguage.app.core.app.defaultPracticeCounts
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.settings.domain.BasicVocabulary
import com.reallanguage.app.feature.settings.domain.InitialSettingsDraft
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SubsequentSettingsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun rendersSixTabsAndProtectsUnsavedReturn() {
        val actions = mutableListOf<SubsequentSettingsAction>()
        val original = InitialSettingsDraft(formalityLevel = 2, basicVocabulary = BasicVocabulary.CET_6)
        val draft = original.copy(formalityLevel = 3)

        composeRule.setContent {
            RlTheme {
                SubsequentSettingsScreen(
                    state = SubsequentSettingsUiState(original = original, draft = draft, loading = false),
                    onAction = actions::add,
                )
            }
        }

        composeRule.onNodeWithTag("subsequent-settings-navigation").assertIsDisplayed()
        composeRule.onNodeWithText("默认翻译方向").assertIsDisplayed()
        (0..5).forEach { composeRule.onNodeWithTag("subsequent-settings-navigation-$it").performScrollTo().assertIsDisplayed() }
        composeRule.onNodeWithTag("subsequent-settings-save").performClick()
        composeRule.onNodeWithTag("editorial-page-back").performClick()
        composeRule.onNodeWithText("保存修改？").assertIsDisplayed()
        assertEquals(listOf(SubsequentSettingsAction.SaveRequested), actions)
        composeRule.onNodeWithText("放弃修改").performClick()

        assertEquals(
            listOf(SubsequentSettingsAction.SaveRequested, SubsequentSettingsAction.ReturnRequested),
            actions,
        )
    }

    @Test
    fun practiceDefaultsCanBeChangedAndSavedFromTheSettingsTab() {
        val actions = mutableListOf<SubsequentSettingsAction>()
        val settings = InitialSettingsDraft(formalityLevel = 2, basicVocabulary = BasicVocabulary.CET_6)
        val counts = mutableStateOf(defaultPracticeCounts)
        composeRule.setContent {
            RlTheme {
                SubsequentSettingsScreen(
                    state = SubsequentSettingsUiState(original = settings, draft = settings, loading = false),
                    onAction = actions::add,
                    practiceCounts = counts.value,
                    practiceChanged = counts.value != defaultPracticeCounts,
                    onPracticeCountChange = { module, count -> counts.value = counts.value + (module to count) },
                )
            }
        }

        val save = composeRule.onNodeWithTag("subsequent-settings-save")
        save.assertIsNotEnabled()
        composeRule.onNodeWithTag("subsequent-settings-navigation-3").performScrollTo().performClick()
        composeRule.onNodeWithText("默认练习安排").assertIsDisplayed()
        val dictation = composeRule.onNodeWithTag("settings-practice-count-LR-05")
        dictation.performScrollTo().assertTextContains("2 遍").performClick()
        composeRule.onNodeWithTag("practice-editor-LR-05-0").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_practice_repeat_LR-05_0").performClick()
        composeRule.onNodeWithTag("practice-editor-done").performClick()
        dictation.assertTextContains("跳过")
        composeRule.onNodeWithTag("editorial-page-back").performClick()
        composeRule.onNodeWithText("保存修改？").assertIsDisplayed()
        composeRule.onNodeWithText("继续编辑").performClick()
        save.performClick()
        composeRule.runOnIdle {
            assertEquals(0, counts.value["LR-05"])
            assertEquals(listOf(SubsequentSettingsAction.SaveRequested), actions)
        }
    }

    @Test
    fun versionConflictBlocksBothSaveButtonsButAllowsDiscard() {
        val settings = InitialSettingsDraft(formalityLevel = 2)
        val actions = mutableListOf<SubsequentSettingsAction>()
        composeRule.setContent { RlTheme {
            SubsequentSettingsScreen(
                state = SubsequentSettingsUiState(
                    original = settings, draft = settings.copy(formalityLevel = 4),
                    loading = false, error = SubsequentSettingsError.VERSION_CONFLICT,
                ),
                onAction = actions::add, practiceCounts = defaultPracticeCounts, practiceChanged = true,
            )
        } }
        composeRule.onNodeWithTag("subsequent-settings-save").assertIsNotEnabled()
        composeRule.onNodeWithTag("editorial-page-back").performClick()
        composeRule.onNodeWithText("保存并返回").assertIsNotEnabled()
        composeRule.onNodeWithText("放弃修改").performClick()
        composeRule.runOnIdle { assertEquals(listOf(SubsequentSettingsAction.ReturnRequested), actions) }
    }

    @Test
    fun retryPracticeReadLeavesOtherDraftSettingsUntouched() {
        val settings = InitialSettingsDraft(formalityLevel = 2, basicVocabulary = BasicVocabulary.CET_6)
        val loaded = mutableStateOf(false)
        composeRule.setContent {
            RlTheme {
                SubsequentSettingsScreen(
                    state = SubsequentSettingsUiState(original = settings, draft = settings, loading = false),
                    onAction = { error("Reading practice defaults should not submit other settings") },
                    practiceCounts = if (loaded.value) defaultPracticeCounts else null,
                    openPracticeSettings = true,
                    onPracticeRetry = if (!loaded.value) ({ loaded.value = true }) else null,
                )
            }
        }
        composeRule.onNodeWithText("无法读取练习安排，点此重试").performClick()
        composeRule.onNodeWithText("默认练习安排").assertIsDisplayed()
        composeRule.onNodeWithTag("subsequent-settings-save").assertIsNotEnabled()
    }

    @Test
    fun chapterShortcutOpensPracticeSettingsDirectly() {
        val settings = InitialSettingsDraft(formalityLevel = 2, basicVocabulary = BasicVocabulary.CET_6)
        composeRule.setContent {
            RlTheme {
                SubsequentSettingsScreen(
                    state = SubsequentSettingsUiState(original = settings, draft = settings, loading = false),
                    onAction = {},
                    practiceCounts = defaultPracticeCounts + ("LR-03" to 3),
                    openPracticeSettings = true,
                )
            }
        }

        composeRule.onNodeWithText("默认练习安排").assertIsDisplayed()
        composeRule.onNodeWithTag("settings-practice-count-LR-03").assertTextContains("3 遍")
    }
}
