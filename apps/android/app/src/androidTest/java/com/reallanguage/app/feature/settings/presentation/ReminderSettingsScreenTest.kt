package com.reallanguage.app.feature.settings.presentation

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.NumberPicker
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.settings.domain.*
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ReminderSettingsScreenTest {
    @get:Rule val composeRule = createComposeRule()
    private val settings = InitialSettingsDraft(formalityLevel = 3, slangEnabled = false,
        basicVocabulary = BasicVocabulary.CET_6, voiceEnabled = true, autoPlayEnabled = false, speechSpeedLevel = 3)
    private val reminder = ReminderSettingsDraft(false, LocalTime.of(20, 0))
    private fun state() = SubsequentSettingsUiState(settings, settings, loading = false,
        originalReminder = reminder, reminderDraft = reminder)

    private fun openReminderTab() {
        composeRule.onNodeWithTag("subsequent-settings-navigation-2")
            .apply { if (!isDisplayed()) performScrollTo() }
            .assertIsDisplayed().assertTextEquals("学习提醒").performClick().assertIsSelected()
    }

    @Test fun defaultLocalPreferenceIsVisibleOnReminderTabWithoutRequestingPermission() {
        val actions = mutableListOf<SubsequentSettingsAction>(); var requests = 0
        composeRule.setContent { RlTheme { SubsequentSettingsScreen(state(), actions::add,
            onReminderEnableRequested = { requests++ }) } }
        (0..5).forEach { composeRule.onNodeWithTag("subsequent-settings-navigation-$it").assertExists() }
        openReminderTab()
        composeRule.onNodeWithTag("settings-daily-reminder").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-reminder-enabled").assertIsOff()
        composeRule.onNodeWithTag("settings-reminder-time").assertContentDescriptionEquals("提醒时间 20:00")
            .assertTextContains("20:00", substring = true)
        assertEquals(0, requests); assertTrue(actions.isEmpty())
    }

    @Test fun enableOnlyRequestsPermissionAndDisableOnlyChangesDraft() {
        val actions = mutableListOf<SubsequentSettingsAction>(); var requests = 0
        val current = mutableStateOf(state())
        composeRule.setContent { RlTheme { SubsequentSettingsScreen(current.value, actions::add,
            onReminderEnableRequested = { requests++ }) } }
        openReminderTab()
        composeRule.onNodeWithTag("settings-reminder-enabled").performScrollTo().performClick()
        assertEquals(1, requests); assertTrue(actions.isEmpty())
        composeRule.runOnIdle { current.value = state().copy(reminderDraft = reminder.copy(enabled = true)) }
        composeRule.onNodeWithTag("settings-reminder-enabled").assertIsOn().performClick()
        assertEquals(listOf(SubsequentSettingsAction.ReminderEnabledChanged(false)), actions)
        assertEquals(1, requests)
    }

    @Test @android.annotation.TargetApi(29)
    fun reminderWheelsConfirmMinutePrecisionAndCancelWithoutSaving() {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        val actions = mutableListOf<SubsequentSettingsAction>()
        val current = mutableStateOf(state())
        composeRule.setContent { RlTheme { SubsequentSettingsScreen(current.value, { action ->
            actions += action
            if (action is SubsequentSettingsAction.ReminderTimeChanged) {
                current.value = current.value.copy(reminderDraft = reminder.copy(time = action.time))
            }
        }) } }
        openReminderTab()
        composeRule.onNodeWithTag("settings-reminder-time").performScrollTo().performClick()
        spinWheels(reminder.time, LocalTime.of(21, 15))
        assertTrue(actions.isEmpty())
        composeRule.onNodeWithTag("reminder-time-confirm").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings-reminder-time").assertContentDescriptionEquals("提醒时间 21:15")
        assertEquals(listOf(SubsequentSettingsAction.ReminderTimeChanged(LocalTime.of(21, 15))), actions)
        composeRule.onNodeWithTag("settings-reminder-time").performClick()
        spinWheels(LocalTime.of(21, 15), LocalTime.of(22, 30))
        composeRule.onNodeWithText("取消").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("reminder-time-confirm").assertDoesNotExist()
        composeRule.onNodeWithTag("settings-reminder-time").assertContentDescriptionEquals("提醒时间 21:15")
        assertEquals(listOf(SubsequentSettingsAction.ReminderTimeChanged(LocalTime.of(21, 15))), actions)
    }

    @Test fun submittingDisablesReminderEditsAndBothNavigationActions() {
        val current = mutableStateOf(state().copy(reminderDraft = reminder.copy(enabled = true)))
        composeRule.setContent { RlTheme { SubsequentSettingsScreen(current.value, {}) } }
        openReminderTab()
        composeRule.onNodeWithTag("subsequent-settings-save").assertIsEnabled()
        composeRule.runOnIdle { current.value = current.value.copy(saving = true) }
        composeRule.onNodeWithTag("settings-reminder-enabled").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("settings-reminder-time").assertIsNotEnabled()
        composeRule.onNodeWithTag("editorial-page-back").assertIsNotEnabled()
        composeRule.onNodeWithTag("subsequent-settings-save").assertIsNotEnabled()
    }

    @Test fun partialSuccessNamesSavedAndUnsavedSidesButReminderOnlyFailureDoesNotInventRemoteSave() {
        val current = mutableStateOf(state().copy(error = SubsequentSettingsError.SAVE_FAILED,
            saveProgress = SettingsSaveProgress(true, false)))
        composeRule.setContent { RlTheme { SubsequentSettingsScreen(current.value, {}) } }
        composeRule.onNodeWithTag("settings-save-status").assertIsDisplayed()
            .assertTextEquals("学习设置已保存；每日提醒尚未确认保存，请重试。")
        composeRule.runOnIdle { current.value = current.value.copy(saveProgress = SettingsSaveProgress(true, false, false, true)) }
        composeRule.onNodeWithTag("settings-save-status").assertTextEquals("每日提醒尚未确认保存，请重试。")
        composeRule.runOnIdle { current.value = current.value.copy(saveProgress = SettingsSaveProgress(true, true, deviceSaved = false)) }
        composeRule.onNodeWithTag("settings-save-status").assertTextEquals("本机设置未全部保存，请重试。")
    }

    @Test fun doubleFontCanScrollReminderContentWithoutMovingOrHidingSaveAndReturn() {
        val actions = mutableListOf<SubsequentSettingsAction>()
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                RlTheme { SubsequentSettingsScreen(state().copy(reminderDraft = reminder.copy(time = LocalTime.of(21, 0))), actions::add) }
            }
        }
        val before = composeRule.onNodeWithTag("subsequent-settings-save").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val backBefore = composeRule.onNodeWithTag("editorial-page-back").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        openReminderTab()
        composeRule.onNodeWithTag("settings-reminder-time").performScrollTo().assertIsDisplayed()
        val after = composeRule.onNodeWithTag("subsequent-settings-save").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(before, after)
        assertEquals(backBefore, composeRule.onNodeWithTag("editorial-page-back").fetchSemanticsNode().boundsInRoot)
        composeRule.onNodeWithTag("subsequent-settings-save").performClick()
        composeRule.onNodeWithTag("editorial-page-back").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("保存修改？").assertIsDisplayed()
        assertEquals(listOf(SubsequentSettingsAction.SaveRequested), actions)
        composeRule.onNodeWithText("放弃修改").assertIsDisplayed().performClick()
        assertEquals(listOf(SubsequentSettingsAction.SaveRequested, SubsequentSettingsAction.ReturnRequested), actions)
    }

    @Test fun absentLocalDraftDoesNotRenderAnInventedEnabledSwitch() {
        composeRule.setContent { RlTheme { SubsequentSettingsScreen(SubsequentSettingsUiState(settings, settings, loading = false), {}) } }
        openReminderTab()
        composeRule.onNodeWithTag("settings-daily-reminder").assertDoesNotExist()
        composeRule.onNodeWithTag("settings-reminder-enabled").assertDoesNotExist()
    }

    @android.annotation.TargetApi(29)
    private fun spinWheels(initial: LocalTime, target: LocalTime) {
        composeRule.onNodeWithTag("reminder-hour-wheel").assertIsDisplayed()
        composeRule.onNodeWithTag("reminder-minute-wheel").assertIsDisplayed()
        val wheels = composeRule.runOnIdle {
            val pickers = WindowInspector.getGlobalWindowViews().flatMap(::findWheels)
            assertEquals(2, pickers.size)
            val hours = pickers.single { it.contentDescription == "小时" }
            val minutes = pickers.single { it.contentDescription == "分钟" }
            assertEquals(23, hours.maxValue)
            assertEquals(59, minutes.maxValue)
            assertEquals(initial.hour, hours.value)
            assertEquals(initial.minute, minutes.value)
            // Assigning value alone would bypass NumberPicker's change listener.
            // Move to the adjacent position, then exercise a real wheel increment.
            for ((picker, value) in listOf(hours to target.hour, minutes to target.minute)) {
                picker.value = value - 1
                assertTrue(picker.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)))
                picker.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
            }
            hours to minutes
        }
        composeRule.waitUntil(5_000) {
            composeRule.runOnUiThread { wheels.first.value == target.hour && wheels.second.value == target.minute }
        }
    }

    private fun findWheels(view: View): List<NumberPicker> = when (view) {
        is NumberPicker -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { findWheels(view.getChildAt(it)) }
        else -> emptyList()
    }
}
