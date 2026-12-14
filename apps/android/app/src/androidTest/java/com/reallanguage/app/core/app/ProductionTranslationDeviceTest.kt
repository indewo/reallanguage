package com.reallanguage.app.core.app

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import com.reallanguage.app.MainActivity
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Opt in with -e runTranslationSmoke true on a signed-in test account. Uses the actual API and AI balance. */
class ProductionTranslationDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var lastStep = "startup"

    private fun await(matcher: SemanticsMatcher) {
        compose.waitUntil(150_000) {
            compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    private fun text(tag: String) = compose.onNodeWithTag(tag)
        .fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun evidence(name: String) {
        compose.waitForIdle()
        val inst = InstrumentationRegistry.getInstrumentation()
        val screen = requireNotNull(inst.uiAutomation.takeScreenshot())
        try {
            File(inst.targetContext.filesDir, "translation-$name.png").outputStream().use {
                check(screen.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { screen.recycle() }
        lastStep = name
        inst.sendStatus(2, Bundle().apply { putString("stream", "\n[Translation] saved translation-$name.png\n") })
    }

    @Test fun translateInspectReverseAndStartLearning() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("runTranslationSmoke") == "true")
        try {
            exerciseTranslation()
        } catch (failure: Throwable) {
            if (lastStep != "startup") runCatching { evidence("failure-after-$lastStep") }
            throw failure
        }
    }

    private fun exerciseTranslation() {
        await(hasTestTag("home-translate"))
        compose.onNodeWithTag("home-translate").performClick()
        val input = compose.onNodeWithTag("quick-translation-input")
        assertEquals("", input.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        evidence("empty")
        if (compose.onNodeWithText("简体中文").fetchSemanticsNode().boundsInRoot.left <
            compose.onNodeWithText("英语").fetchSemanticsNode().boundsInRoot.left) {
            compose.onNodeWithContentDescription("交换语言").performClick()
        }
        val sentence = "Could you look after my dog tomorrow?"
        input.performTextInput(sentence)
        assertEquals(sentence, input.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        compose.runOnUiThread {
            val view = compose.activity.window.decorView
            (compose.activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(view.windowToken, 0)
            view.clearFocus()
        }
        await(hasTestTag("home-translate"))
        evidence("typed")
        compose.onNodeWithTag("translation-submit").assertIsEnabled().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
        evidence("submitted")
        await(hasTestTag("translation-chinese"))
        assertEquals(sentence, text("translation-english"))
        val chinese = text("translation-chinese")
        assertTrue("Expected a request for tomorrow", chinese.contains("明天") || chinese.contains("明日"))
        assertTrue("Expected dog care", chinese.contains("狗") && listOf("照顾", "看管", "照看", "看护").any { it in chinese })
        evidence("result")
        compose.onNodeWithText("编辑原文").performClick()
        assertEquals(sentence, input.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        compose.onNodeWithText("完成").performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
        await(hasTestTag("home-study"))
        assertEquals(chinese, text("translation-chinese"))
        compose.onNodeWithTag("home-study").performClick()
        compose.onNodeWithTag("home-translate").performClick()
        assertEquals(chinese, text("translation-chinese"))
        compose.onNodeWithContentDescription("交换语言").performClick()
        assertEquals(chinese, input.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        assertEquals(sentence, text("translation-english"))
        evidence("reversed")

        val rendered = compose.onNodeWithTag("translation-english")
        val layout = mutableListOf<TextLayoutResult>()
        rendered.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layout)) }
        rendered.performTouchInput { click(layout.single().getBoundingBox(sentence.indexOf("look") + 1).center) }
        await(hasText("单词用法"))
        compose.onNodeWithText("look").assertExists()
        compose.onNodeWithText("例句").assertExists()
        evidence("word")
        compose.onNodeWithTag("editorial-page-back").performClick()

        val phrases = compose.onAllNodesWithTag("translation-phrase")
        assertTrue("Expected a suggested expression", phrases.fetchSemanticsNodes().isNotEmpty())
        val phrase = phrases[0].fetchSemanticsNode().config[SemanticsProperties.Text].first().text
        assertTrue("Suggested expression must be present in the sentence", sentence.contains(phrase))
        phrases[0].performScrollTo().performClick()
        await(hasText("搭配用法"))
        compose.onNodeWithText(phrase).assertExists()
        compose.onNodeWithText("固定搭配", substring = true).assertExists()
        evidence("phrase")
        compose.onNodeWithTag("editorial-page-back").performClick()

        compose.onNodeWithText("语法讲解").performClick()
        await(hasText("句子拆解"))
        evidence("grammar")
        compose.onNodeWithText("换个说法").performClick().assertIsSelected()
        compose.onNodeWithText("怎么回答").performClick().assertIsSelected()
        evidence("reply")
        compose.onNodeWithText("用这句开始学习").assertIsEnabled().performClick()
        await(hasTestTag("learning_targets_english"))
        assertEquals(sentence, text("learning_targets_english"))
        assertEquals(chinese, text("learning_targets_chinese"))
        compose.onNodeWithTag("learning_targets_empty").assertDoesNotExist()
        evidence("targets")
        compose.onNodeWithText("全部取消").performClick()
        compose.onNodeWithTag("learning_targets_continue").assertIsEnabled().performClick()
        await(hasTestTag("final_fix_english"))
        compose.onNodeWithText("只学整句").assertExists()
        compose.onNodeWithTag("final_fix_confirm").assertIsEnabled()
        evidence("sentence-only")
        compose.onNodeWithText("调整学习目标").performClick()
        await(hasTestTag("learning_targets_english"))
        compose.onNodeWithText("只学整句").assertExists()
        compose.onNodeWithText("全选").performClick()
        compose.onNodeWithTag("learning_targets_continue").assertIsEnabled().performClick()
        await(hasTestTag("final_fix_english"))
        assertEquals(sentence, text("final_fix_english"))
        assertEquals(chinese, text("final_fix_chinese"))
        compose.onNodeWithTag("final_fix_confirm").assertIsEnabled()
        evidence("confirmation")
        compose.onNodeWithText("调整学习目标").performClick()
        await(hasTestTag("learning_targets_english"))
        assertEquals(sentence, text("learning_targets_english"))
        compose.onNodeWithTag("learning_targets_continue").assertIsEnabled()
        compose.onNodeWithTag("learning_targets_back").performClick()
        await(hasText("句子拆解"))
        compose.onNodeWithTag("editorial-page-back").performClick()
        assertEquals(sentence, text("translation-english"))
    }
}
