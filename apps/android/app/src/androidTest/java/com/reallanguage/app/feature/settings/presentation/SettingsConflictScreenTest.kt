package com.reallanguage.app.feature.settings.presentation

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.settings.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsConflictScreenTest {
    @get:Rule val composeRule = createComposeRule()
    private val original = InitialSettingsDraft(formalityLevel = 3, speechSpeedLevel = 3)
    private val message = "设置已在其他位置更改，本次草稿尚未保存。请返回首页后重新进入设置，读取最新值再修改。"
    @Test fun immediateConflictExplainsTheReloadExitAndCannotOfferBlindResubmission() {
        val actions = mutableListOf<SubsequentSettingsAction>()
        composeRule.setContent { RlTheme { SubsequentSettingsScreen(SubsequentSettingsUiState(
            original = original, draft = original.copy(speechSpeedLevel = 4), loading = false,
            error = SubsequentSettingsError.VERSION_CONFLICT), actions::add) } }
        composeRule.onNodeWithTag("settings-save-status").assertIsDisplayed().assertTextEquals(message)
        composeRule.onNodeWithTag("subsequent-settings-save").assertIsNotEnabled()
        composeRule.onNodeWithTag("editorial-page-back").assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.onNodeWithText("保存修改？").assertIsDisplayed()
        composeRule.onNodeWithText("保存并返回").assertIsNotEnabled()
        composeRule.onNodeWithText("继续编辑").performClick()
        assertTrue(actions.isEmpty())
        composeRule.onNodeWithTag("editorial-page-back").performClick()
        composeRule.onNodeWithText("放弃修改").performClick()
        assertEquals(listOf(SubsequentSettingsAction.ReturnRequested), actions)
    }
    @Test fun scopeConflictKeepsTheReturnExitWithoutClaimingAnythingWasSaved() {
        val actions = mutableListOf<SettingsEffectScopeAction>()
        composeRule.setContent { RlTheme { SettingsEffectScopeScreen(SettingsEffectScopeUiState(original,
            original.copy(formalityLevel = 4), SettingsSourceContext.NoCurrentContent,
            error = SettingsEffectScopeError.VERSION_CONFLICT, saveProgress = SettingsSaveProgress(false, false)), actions::add) } }
        composeRule.onNodeWithTag("settings-effect-save-status").apply { if (!isDisplayed()) performScrollTo() }
            .assertIsDisplayed().assertTextEquals(message)
        composeRule.onNodeWithTag("settings-effect-confirm").assertIsNotEnabled()
        composeRule.onNodeWithTag("settings-effect-cancel").apply { if (!isDisplayed()) performScrollTo() }.assertIsDisplayed()
            .assertTextEquals("返回").assertIsEnabled().performClick()
        assertEquals(listOf(SettingsEffectScopeAction.CancelRequested), actions)
    }
}
