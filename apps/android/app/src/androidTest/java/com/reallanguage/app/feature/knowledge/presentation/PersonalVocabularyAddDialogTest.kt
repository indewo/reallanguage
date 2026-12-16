package com.reallanguage.app.feature.knowledge.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PersonalVocabularyAddDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun phraseEntryKeepsBothFieldsAndLocksTheFormDuringSave() {
        compose.activityRule.scenario.onActivity { configureFocusedLearningWindow(it.window) }
        val state = mutableStateOf(VocabularyBookUiState(loading = false, adding = true))
        val actions = mutableListOf<VocabularyBookAction>()
        compose.setContent { RlTheme { PersonalVocabularyAddDialog(state.value, actions::add) } }
        val submit = compose.onNodeWithText("加入词汇本")
        val english = compose.onNodeWithTag("add-word-english")
        val meaning = compose.onNodeWithTag("add-word-meaning")
        submit.assertIsNotEnabled()
        english.performScrollTo().performTextInput("get used to")
        english.performImeAction()
        meaning.assertIsFocused().performScrollTo().performTextInput("逐渐习惯")
        meaning.performImeAction()
        compose.onNodeWithText("固定搭配").performScrollTo().performClick()
        submit.performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(listOf(VocabularyBookAction.SaveRequested(
                "get used to", "逐渐习惯", VocabularyKind.FIXED_EXPRESSION,
            )), actions)
            state.value = state.value.copy(saving = true)
        }
        english.assertIsNotEnabled()
        meaning.assertIsNotEnabled()
        compose.onNodeWithText("取消").assertIsNotEnabled()
        submit.assertIsNotEnabled()
        compose.runOnIdle { state.value = state.value.copy(saving = false, mutationFailed = true) }
        english.assertTextContains("get used to")
        meaning.assertTextContains("逐渐习惯")
        compose.onNodeWithText("固定搭配").assertIsSelected()
        submit.performScrollTo().assertIsDisplayed().assertIsEnabled()
    }
}
