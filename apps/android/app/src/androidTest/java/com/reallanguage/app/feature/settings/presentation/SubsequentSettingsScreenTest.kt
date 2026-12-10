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
    fun rendersFourTabsAndProtectsUnsavedReturn() {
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
        (0..3).forEach { composeRule.onNodeWithTag("subsequent-settings-navigation-$it").assertIsDisplayed() }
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
        composeRule.onNodeWithTag("subsequent-settings-navigation-3").performClick()
        composeRule.onNodeWithText("默认练习次数").assertIsDisplayed()
        val dictation = composeRule.onNodeWithTag("settings-practice-count-LR-05")
        dictation.performScrollTo().assertTextContains("2 遍").performClick()
        composeRule.onNodeWithTag("settings_practice_repeat_LR-05_0").performClick()
        dictation.assertTextContains("0 遍 · 跳过")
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

        composeRule.onNodeWithText("默认练习次数").assertIsDisplayed()
        composeRule.onNodeWithTag("settings-practice-count-LR-03").assertTextContains("3 遍")
    }
}
