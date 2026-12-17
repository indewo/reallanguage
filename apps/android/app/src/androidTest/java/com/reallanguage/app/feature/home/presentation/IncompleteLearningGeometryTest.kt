package com.reallanguage.app.feature.home.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.home.domain.IncompleteLearningEntry
import com.reallanguage.app.feature.home.domain.OrdinarySourceType
import com.reallanguage.app.feature.home.domain.ResumeLearningKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import kotlin.math.min

/** The 2026-12-17 study sheet puts live statistics on a separate strip under the book. */
class IncompleteLearningGeometryTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before fun landscape() {
        composeRule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            WindowCompat.setDecorFitsSystemWindows(it.window, false)
            WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        }
        composeRule.waitUntil(5_000) {
            composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
    }

    @Test fun titleIsCenteredAboveTheBookAndList() {
        render()
        val root = rootBounds()
        val title = composeRule.onNodeWithText("未完成学习", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val list = composeRule.onNodeWithTag("incomplete-learning-list").fetchSemanticsNode().boundsInRoot
        val book = composeRule.onNodeWithTag("incomplete-learning-book-image").fetchSemanticsNode().boundsInRoot
        val back = composeRule.onNodeWithTag("editorial-page-back").fetchSemanticsNode().boundsInRoot
        assertEquals("Title is centered on the landscape page", root.center.x, title.center.x, 2f)
        assertTrue("Header controls must not overlap", back.right < title.left && back.bottom < list.top)
        assertTrue("The title and book must be outside the list", title.bottom < list.top && book.right < list.left)
        assertTrue("List occupies the right side of the paper", list.width >= root.width * .51f && list.right < root.right)
    }

    @Test fun referenceBlueBookAndSeparateStatisticsStripStayAligned() {
        render()
        val image = composeRule.onNodeWithTag("incomplete-learning-book-image", useUnmergedTree = true)
        val imageNode = image.fetchSemanticsNode()
        val imageBounds = imageNode.boundsInRoot
        val pixels = image.captureToImage().toPixelMap()
        val bitmap = BitmapFactory.decodeResource(composeRule.activity.resources, R.drawable.rl_incomplete_learning_book_collage_v2)
        val scale = min(imageNode.size.width.toFloat() / bitmap.width, imageNode.size.height.toFloat() / bitmap.height)
        val originX = imageNode.positionInRoot.x + (imageNode.size.width - bitmap.width * scale) / 2f
        val originY = imageNode.positionInRoot.y + (imageNode.size.height - bitmap.height * scale) / 2f
        var inkPixels = 0
        try {
            for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
                val sourceX = ((imageBounds.left + x - originX) / scale).toInt()
                val sourceY = ((imageBounds.top + y - originY) / scale).toInt()
                if (sourceX !in 0 until bitmap.width || sourceY !in 0 until bitmap.height ||
                    android.graphics.Color.alpha(bitmap.getPixel(sourceX, sourceY)) < 128) continue
                val color = pixels[x, y]
                if (bluePaper(color.red * 255f, color.green * 255f, color.blue * 255f)) inkPixels++
            }
        } finally { bitmap.recycle() }
        assertTrue("Actual book must have substantial blue ink", inkPixels > pixels.width * pixels.height * .12f)
        val strip = composeRule.onNodeWithTag("incomplete-book-statistics").assertIsDisplayed()
        val bounds = strip.fetchSemanticsNode().boundsInRoot
        assertEquals(imageBounds.center.x, bounds.center.x, 2f)
        assertTrue("Statistics must sit below the illustration", imageBounds.bottom < bounds.top)
        val tape = strip.captureToImage().toPixelMap()
        val blue = (0 until tape.height).sumOf { y ->
            (0 until tape.width).count { x ->
                val color = tape[x, y]
                color.blue > color.red + .08f && color.green > color.red + .04f
            }
        }
        assertTrue("Live count needs the blue paper behind it", blue > tape.width * tape.height * .65f)
        assertWholeStatistics()
    }

    @Test fun shortDoubleFontKeepsTheLiveStatisticsAndReturnVisible() {
        render(width = 640.dp, height = 360.dp, fontScale = 2f, referenceInsets = false)
        assertWholeStatistics()
        composeRule.onNodeWithTag("editorial-page-back").assertIsDisplayed()
    }

    private fun assertWholeStatistics() {
        val strip = composeRule.onNodeWithTag("incomplete-book-statistics").fetchSemanticsNode().boundsInRoot
        listOf("3", "进行中").forEach { text ->
            val node = composeRule.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertTrue("[$text] must be inside its own live statistics strip",
                bounds.left >= strip.left && bounds.right <= strip.right && bounds.top >= strip.top && bounds.bottom <= strip.bottom)
            val layouts = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
            val result = layouts.single()
            // Compose can reconstruct a wider semantic paragraph for wrap-content text.
            // Compare the actual advances with the visible strip, including every character.
            assertTrue("[$text] needs its whole line, size=${result.size}, bounds=$bounds",
                result.lineCount == 1 && !result.isLineEllipsized(0) && result.getLineEnd(0) == text.length &&
                    result.getLineBottom(0) <= bounds.height + 1f &&
                    text.indices.all { index ->
                        val glyph = result.getBoundingBox(index)
                        glyph.left >= -1f && glyph.right <= bounds.width + 1f
                    })
        }
    }

    @Test fun shortDoubleFontListRespondsToRealVerticalTouchScrollingWithoutMovingReturn() {
        render(width = 640.dp, height = 360.dp, fontScale = 2f, referenceInsets = false)
        composeRule.onNodeWithTag("incomplete-book-scroll-indicator").assertDoesNotExist()
        val list = composeRule.onNodeWithTag("incomplete-learning-list")
        val range = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        val before = range.value()
        val footer = composeRule.onNodeWithTag("editorial-page-back").assertIsDisplayed()
        val footerBefore = footer.fetchSemanticsNode().boundsInRoot
        repeat(8) { list.performTouchInput { swipeUp() } }
        assertTrue("A finger swipe inside the compact list must reveal later learning entries", range.value() > before)
        assertTrue("A bounded series of swipes must reach the actual list bottom", range.value() >= range.maxValue() - 1f)
        composeRule.onNodeWithTag("incomplete-learning-resume-learning-3").assertIsDisplayed()
        org.junit.Assert.assertEquals(footerBefore, footer.fetchSemanticsNode().boundsInRoot)
    }

    private fun bluePaper(red: Float, green: Float, blue: Float) = blue - red > 12f && green - red > 5f && blue < 175f && red < 140f

    private fun rootBounds(): Rect = composeRule.onNodeWithTag("incomplete-geometry-viewport").fetchSemanticsNode().boundsInRoot.also {
        assertEquals(1831f, it.width, 1f)
        assertEquals(859f, it.height, 1f)
    }

    private fun render(width: Dp = 915.5.dp, height: Dp = 429.5.dp, fontScale: Float = 1f, referenceInsets: Boolean = true) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, fontScale)) {
                RlTheme {
                    Box(Modifier.requiredSize(width, height)
                        .then(if (referenceInsets) Modifier.consumeWindowInsets(WindowInsets.safeDrawing) else Modifier)
                        .testTag("incomplete-geometry-viewport")) {
                        IncompleteLearningScreen(IncompleteLearningUiState(entries = entries, loading = false)) {}
                    }
                }
            }
        }
    }

    companion object {
        private val entries = listOf(
            IncompleteLearningEntry("learning-1", OrdinarySourceType.DIARY, "9月2日日记", 2, "LR-06", "整句会说", ResumeLearningKind.ORDINARY),
            IncompleteLearningEntry("learning-2", OrdinarySourceType.QUICK_RECORDING, "本机录音 · 01:24", 1, "LR-04", "手写抄写", ResumeLearningKind.ORDINARY),
            IncompleteLearningEntry("learning-3", OrdinarySourceType.AI_SCENE, "AI场景 · 面试前", 3, "LR-08", "完整书写", ResumeLearningKind.ORDINARY),
        )
    }
}
