package com.reallanguage.app.feature.learning.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.domain.OrdinaryLearningCheckpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Real user viewport regression. The device owner supplies 2340 x 1080 px,
 * density 320 and font scale 1.5 before this test is run.
 */
class LearningExitDialogPhoneFitTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun enlargedPhoneKeepsEveryChoiceAndActionOnOneFixedPage() {
        val configuration = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration
        val metrics = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics
        assertEquals(2340, metrics.widthPixels)
        assertEquals(1080, metrics.heightPixels)
        assertEquals(320, configuration.densityDpi)
        assertEquals(1.5f, configuration.fontScale, .001f)

        compose.setContent {
            RlTheme {
                LearningExitDialog(
                    state = LearningExitUiState(
                        OrdinaryLearningCheckpoint("phone-fit-chapter", "LR-09", "round-2"),
                    ),
                    onAction = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText(compose.activity.getString(R.string.learning_exit_page_title)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.learning_exit_explanation)).assertIsDisplayed()
        compose.onAllNodes(hasScrollAction(), useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            if (node.config.contains(SemanticsProperties.VerticalScrollAxisRange)) {
                assertEquals("All three choices must already fit this large landscape",
                    0f, node.config[SemanticsProperties.VerticalScrollAxisRange].maxValue(), 1f)
            }
        }

        val tags = listOf("learning-exit-continue", "learning-exit-pause", "learning-exit-abandon")
        val bounds = tags.map { tag ->
            compose.onNodeWithTag(tag).assertIsDisplayed().assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot
        }
        val page = compose.onNodeWithTag("learning-page-scroll-viewport").fetchSemanticsNode().boundsInRoot
        bounds.forEachIndexed { index, button ->
            assertTrue("Action stays inside the page", button.bottom < page.bottom && button.left > page.left && button.right < page.right)
            assertEquals("Equal columns", page.left + page.width * (index + .5f) / 3, button.center.x, 2f)
            assertEquals("Aligned action baseline", bounds.first().bottom, button.bottom, 1f)
            assertEquals("Equal widths", bounds.first().width, button.width, 1f)
            val art = compose.onNodeWithTag("${tags[index]}-art").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue("Artwork stays above action", art.top >= page.top && art.bottom < button.top)
        }
    }
}
