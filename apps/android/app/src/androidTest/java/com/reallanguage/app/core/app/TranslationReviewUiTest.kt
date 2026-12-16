package com.reallanguage.app.core.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.reallanguage.app.core.designsystem.RlTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Supplemental UI checks. No real audio, camera or API calls are made here. */
class TranslationReviewUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun recognizedVoiceCanBeCorrectedBeforeSubmitting() = review(voice = true)
    @Test fun recognizedPhotoCanBeCorrectedBeforeSubmitting() = review(voice = false)

    private fun review(voice: Boolean) {
        val text = mutableStateOf("Friday morning")
        var submitted: String? = null
        var retries = 0
        var closed = false
        compose.setContent { RlTheme {
            TranslationConfirmation(voice, text.value, { text.value = it }, { closed = true },
                { retries++ }, { submitted = text.value })
        } }
        compose.onNodeWithText(if (voice) "确认语音转写" else "确认图片文字").assertExists()
        val field = compose.onNodeWithTag("translation-confirm-text")
        val submit = compose.onNodeWithText("确认并翻译")
        compose.runOnIdle { assertNull(submitted); text.value = " " }
        submit.assertIsNotEnabled()
        compose.runOnIdle { text.value = "a".repeat(TranslationLimit + 1) }
        submit.assertIsNotEnabled()
        compose.onNodeWithText(if (voice) "重新录音" else "重新拍照").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, retries); assertNull(submitted); text.value = "星期五" }
        field.performScrollTo().performTextReplacement("周五下午方便吗？")
        field.assertTextContains("周五下午方便吗？")
        submit.assertIsEnabled().assertIsDisplayed().performTouchInput { click(center) }
        compose.runOnIdle { assertEquals("周五下午方便吗？", submitted); assertFalse(closed) }
    }
}
