package com.reallanguage.app.feature.scene.presentation

import android.view.WindowInsets
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import com.reallanguage.app.core.designsystem.RlKeyboardEditingHost
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneDirectDescriptionScreenTest : SceneSheetTest() {
    @Test fun dedicatedPageEditsFullDescriptionAndContinuesWithoutCallingAi() {
        val actions = mutableListOf<SceneDirectDescriptionAction>()
        show {
            var state by remember { mutableStateOf(SceneDirectDescriptionUiState()) }
            RlKeyboardEditingHost {
                SceneDirectDescriptionScreen(state, onAction = { action ->
                    actions += action
                    if (action is SceneDirectDescriptionAction.TextChanged) state = state.copy(
                        text = action.value,
                        selectionStart = action.selectionStart,
                        selectionEnd = action.selectionEnd,
                    )
                })
            }
        }
        compose.onNodeWithTag("tutor-pane").assertIsDisplayed()
        compose.onNodeWithTag("scene-description-continue").assertIsNotEnabled()
        compose.onNodeWithTag("scene-description-input").performTextInput("和同事确认项目延期安排")
        compose.activityRule.scenario.onActivity { it.window.insetsController?.hide(WindowInsets.Type.ime()) }
        compose.waitForIdle()
        compose.onNodeWithTag("scene-description-input").assertTextContains("和同事确认项目延期安排")
        compose.onNodeWithTag("scene-description-continue").assertIsEnabled().performClick()
        assertTrue(actions.last() is SceneDirectDescriptionAction.ContinueRequested)
    }
}
