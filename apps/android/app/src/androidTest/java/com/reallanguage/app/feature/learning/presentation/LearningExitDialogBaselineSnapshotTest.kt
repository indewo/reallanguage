package com.reallanguage.app.feature.learning.presentation

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.reallanguage.app.R
import com.reallanguage.app.core.app.configureFocusedLearningWindow
import com.reallanguage.app.core.designsystem.RlTheme
import com.reallanguage.app.feature.learning.domain.OrdinaryLearningCheckpoint
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Exercise the actual full-screen window at its native size, including the 800 × 360 dp phone
 * and the earlier 1832 × 859 and 1672 × 941 px devices. Run at ordinary font scale.
 * Optional learningExitBaselineSnapshot=before|after captures the window without scrolling it.
 */
class LearningExitDialogBaselineSnapshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var dialogWindow: Window
    private var expectedWidthPx = 0
    private var expectedHeightPx = 0
    private val density get() = compose.activity.resources.displayMetrics.density

    @Test fun baselineDialogShowsAllThreeChoicesWithoutScrollingAndCapturesTheRealWindow() {
        val actions = renderBaseline()
        val initialOrigins = anchors()
        val heading = string(R.string.learning_exit_page_title)
        val explanation = string(R.string.learning_exit_explanation)
        assertWholeInitialText(compose.onNodeWithText(heading), heading, 22f)
        assertWholeInitialText(compose.onNodeWithText(explanation), explanation, 15f)
        choices.forEach { choice ->
            val label = string(choice.title)
            val description = string(choice.description)
            assertWholeInitialText(compose.onNodeWithText(description, useUnmergedTree = true), description, 14f)
            val button = compose.onNodeWithTag(choice.tag).assertIsDisplayed().assertIsEnabled()
            assertWholeInitialText(compose.onNodeWithText(label, useUnmergedTree = true), label, 15f, button)
        }
        assertEquals("All choices must be visible in the original viewport", initialOrigins, anchors())
        assertTrue(actions.isEmpty())
        captureIfRequested()
    }

    @Test fun equalColumnsCenterTheIllustrationsDescriptionsAndActionsUnderTheTitle() {
        val actions = renderBaseline()
        val before = anchors()
        val page = compose.onNodeWithTag("learning-page-scroll-viewport").fetchSemanticsNode().boundsInRoot
        val heading = compose.onNodeWithText(string(R.string.learning_exit_page_title)).fetchSemanticsNode().boundsInRoot
        val paper = compose.onNodeWithTag("learning-context-paper").fetchSemanticsNode().boundsInRoot
        val intro = compose.onNodeWithText(string(R.string.learning_exit_explanation)).fetchSemanticsNode().boundsInRoot
        assertEquals("Heading centered on paper", paper.center.x, heading.center.x, 2f)
        assertTrue(heading.bottom < paper.top && paper.top < intro.top)
        choices.forEachIndexed { index, choice ->
            val art = compose.onNodeWithTag("${choice.tag}-art").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val copy = compose.onNodeWithText(string(choice.description)).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val action = compose.onNodeWithTag(choice.tag).assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot
            val center = page.left + page.width * (index + .5f) / 3f
            listOf(art, copy, action).forEach { region ->
                assertEquals("Choice ${index + 1} must own the middle of its column", center, region.center.x, density)
                assertTrue("Choice ${index + 1} cannot cross into the next column", region.width <= page.width / 3)
            }
            assertTrue("Each choice needs the complete illustration, explanation and action",
                intro.bottom < art.top && art.bottom < copy.top && copy.bottom < action.top && action.bottom <= page.bottom)
            assertTrue("Touch height must be at least 48 dp", action.height >= density * 48 - 1)
        }
        assertEquals(before, anchors())
        assertTrue(actions.isEmpty())
    }

    @Test fun realPaintUsesOnePrimaryAndTwoOutlinedActionsInsideEqualTouchTargets() {
        val actions = renderBaseline()
        val before = anchors()
        val buttons = choices.map { compose.onNodeWithTag(it.tag).assertIsDisplayed().assertIsEnabled().fetchSemanticsNode().boundsInRoot }
        val header = compose.onNodeWithText(string(R.string.learning_exit_page_title)).fetchSemanticsNode().boundsInRoot
        captureIfRequested { bitmap ->
            val painted = buttons.mapIndexed { index, bounds -> paintedButtonBounds(bitmap, bounds, index) }
            painted.forEachIndexed { index, paint ->
                val hit = buttons[index]
                assertEquals("Painted width", hit.width, paint.width, 2f)
                assertEquals("Painted height", 40f * density, paint.height, 2f)
                assertEquals("Vertically centered in touch target", hit.center.y, paint.center.y, 1f)
                assertEquals("Uniform button widths", painted.first().width, paint.width, 2f)
                assertEquals("Uniform button baselines", painted.first().bottom, paint.bottom, 1f)
            }
            assertEquals("Gaps must be equal", painted[1].left - painted[0].right, painted[2].left - painted[1].right, 3f)
            val ink = titleInkBounds(bitmap, header)
            assertEquals("Painted heading is centered", header.center.x, ink.center.x, density * 6)
        }
        assertEquals(before, anchors())
        assertTrue(actions.isEmpty())
    }

    @Test fun descriptionStartsAndButtonLabelsShareTheirOwnBaselines() {
        val actions = renderBaseline()
        val before = anchors()
        fun baseline(text: String, fontSp: Float): Float {
            val node = compose.onNodeWithText(text, useUnmergedTree = true)
            assertWholeInitialText(node, text, fontSp)
            val layouts = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
            return node.fetchSemanticsNode().layoutInfo.coordinates.localToRoot(Offset.Zero).y + layouts.single().firstBaseline
        }
        val descriptions = choices.map { baseline(string(it.description), 14f) }
        val buttons = choices.map { baseline(string(it.title), 15f) }
        fun spread(values: List<Float>) = values.maxOrNull()!! - values.minOrNull()!!
        assertTrue("Actual baselines: descriptions=$descriptions buttons=$buttons",
            spread(descriptions) <= 1f && spread(buttons) <= 1f)
        assertEquals(before, anchors())
        assertTrue(actions.isEmpty())
        assertBaselineWindow()
    }

    private fun renderBaseline(): MutableList<LearningExitAction> {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            configureFocusedLearningWindow(it.window)
        }
        compose.waitUntil(5_000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        val display = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        expectedWidthPx = display.width
        expectedHeightPx = display.height
        display.recycle()
        assertTrue("Use an ordinary landscape display", expectedWidthPx / density >= 640f && expectedHeightPx / density >= 320f)
        val actions = mutableListOf<LearningExitAction>()
        compose.setContent {
            RlTheme {
                LearningExitDialog(
                    state = LearningExitUiState(OrdinaryLearningCheckpoint("render-only-baseline-chapter", "LR-09", "round-2")),
                    onAction = actions::add,
                )
            }
        }
        compose.waitForIdle()
        compose.runOnIdle {
            fun windows(view: View): Sequence<Window> = sequence {
                if (view is DialogWindowProvider) yield(view.window)
                if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(windows(view.getChildAt(index)))
            }
            val found = WindowInspector.getGlobalWindowViews().asSequence().flatMap(::windows).distinct().toList()
            assertEquals("Exactly one real Dialog must supply the baseline", 1, found.size)
            dialogWindow = found.single()
            assertTrue(dialogWindow !== compose.activity.window)
        }
        compose.waitUntil(5_000) { dialogWindow.decorView.width == expectedWidthPx && dialogWindow.decorView.height == expectedHeightPx }
        compose.waitForIdle()
        assertBaselineWindow()
        return actions
    }

    private fun assertBaselineWindow() {
        compose.runOnIdle {
            assertEquals("Actual Dialog width, not a resized screenshot", expectedWidthPx, dialogWindow.decorView.width)
            assertEquals("Actual Dialog height, not a taller test host", expectedHeightPx, dialogWindow.decorView.height)
            val resources = dialogWindow.decorView.resources
            assertEquals(compose.activity.resources.configuration.densityDpi, resources.configuration.densityDpi)
            assertEquals(density, resources.displayMetrics.density, .001f)
            assertEquals("The Dialog must really use the original font scale", 1f, resources.configuration.fontScale, .001f)
        }
        val root = dialogRoot().fetchSemanticsNode().layoutInfo
        assertEquals(expectedWidthPx, root.width)
        assertEquals(expectedHeightPx, root.height)
    }

    private fun dialogRoot(): SemanticsNodeInteraction {
        var root = compose.onNodeWithTag(choices.first().tag, useUnmergedTree = true).fetchSemanticsNode()
        while (root.parent != null) root = requireNotNull(root.parent)
        val id = root.id
        return compose.onNode(SemanticsMatcher("the baseline Dialog's own root") { it.id == id }, useUnmergedTree = true)
    }

    private fun assertWholeInitialText(node: SemanticsNodeInteraction, expected: String, expectedFontSp: Float, button: SemanticsNodeInteraction? = null) {
        // Intentionally never performScrollTo: this test proves the initial baseline.
        node.assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        assertEquals(1, layouts.size)
        val layout = layouts.single()
        assertEquals(expected, layout.layoutInput.text.text)
        assertEquals(density, layout.layoutInput.density.density, .001f)
        assertEquals(1f, layout.layoutInput.density.fontScale, .001f)
        assertEquals("Keep the existing font token", expectedFontSp.sp, layout.layoutInput.style.fontSize)
        assertFalse(layout.multiParagraph.didExceedMaxLines)
        assertTrue(layout.lineCount > 0)
        assertEquals(expected.length, layout.getLineEnd(layout.lineCount - 1))
        val coordinates = node.fetchSemanticsNode().layoutInfo.coordinates
        val origin = actualParagraphOrigin(layout, coordinates.localToRoot(Offset.Zero), coordinates.size.width)
        var clip = coordinates.findRootCoordinates().localBoundingBoxOf(coordinates, clipBounds = true)
            .intersect(node.fetchSemanticsNode().boundsInRoot).intersect(dialogRoot().fetchSemanticsNode().boundsInRoot)
        if (button != null) clip = clip.intersect(button.fetchSemanticsNode().boundsInRoot)
        repeat(layout.lineCount) { line ->
            assertFalse(layout.isLineEllipsized(line))
            val glyphs = (layout.getLineStart(line) until layout.getLineEnd(line, visibleEnd = true))
                .filter { !expected[it].isWhitespace() }.map { layout.getBoundingBox(it).translate(origin) }
            assertTrue("Initial baseline text must be wholly visible: line=$line clip=$clip glyphs=$glyphs",
                clip.width > 0f && clip.height > 0f && glyphs.isNotEmpty() && glyphs.all { fits(it, clip) })
        }
    }

    private fun actualParagraphOrigin(layout: TextLayoutResult, origin: Offset, actualWidth: Int): Offset {
        val semanticWidth = layout.multiParagraph.width
        if (abs(semanticWidth - actualWidth) <= 1f) return origin
        // Same verified Compose 1.11.4 single-line ParagraphLayoutCache measurement
        // distinction as the short-screen fit test; only a proven Center x-offset is
        // removed. Left/Start side bearings are not treated as additional placement.
        val left = layout.getLineLeft(0)
        val right = layout.getLineRight(0)
        val diagnostic = "semanticWidth=$semanticWidth actualWidth=$actualWidth size=${layout.size} " +
            "intrinsic=${layout.multiParagraph.intrinsics.maxIntrinsicWidth} lines=${layout.lineCount} left=$left right=$right"
        assertTrue("Resolve the drawn paragraph before a clipping verdict: $diagnostic",
            layout.lineCount == 1 && layout.size.width == actualWidth && semanticWidth > actualWidth &&
                ceil(layout.multiParagraph.intrinsics.maxIntrinsicWidth).toInt() == actualWidth)
        val alignment = layout.layoutInput.style.textAlign
        val isLeft = alignment == TextAlign.Left ||
            ((alignment == TextAlign.Start || alignment == TextAlign.Unspecified) && layout.layoutInput.layoutDirection == LayoutDirection.Ltr)
        if (isLeft && abs(left) <= 1f && right in 0f..(actualWidth + 1f)) return origin
        val offset = (semanticWidth - actualWidth) / 2f
        assertTrue("Only the confirmed Center offset may be removed: $diagnostic",
            alignment == TextAlign.Center && abs(left - offset) <= 1f && abs(right - (offset + actualWidth)) <= 1f)
        return origin - Offset(offset, 0f)
    }

    private fun anchors(): List<Offset> = choices.map {
        compose.onNodeWithTag(it.tag).fetchSemanticsNode().layoutInfo.coordinates.localToRoot(Offset.Zero)
    } + compose.onNodeWithText(string(R.string.learning_exit_page_title)).fetchSemanticsNode().layoutInfo.coordinates.localToRoot(Offset.Zero)

    private fun captureIfRequested(inspect: ((android.graphics.Bitmap) -> Unit)? = null) {
        val snapshotLabel = "${expectedWidthPx}x$expectedHeightPx"
        val phase = InstrumentationRegistry.getArguments().getString("learningExitBaselineSnapshot")
        val capturePractice = InstrumentationRegistry.getArguments().getString("capturePractice") == "true"
        if (phase == null && inspect == null && !capturePractice) return
        if (phase != null) require(phase in setOf("before", "after"))
        compose.waitForIdle()
        assertBaselineWindow()
        val before = anchors()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val drawn = CountDownLatch(1)
        val listener = ViewTreeObserver.OnDrawListener { drawn.countDown() }
        instrumentation.runOnMainSync {
            assertEquals("The actual isolated Dialog must be the only foreground window",
                listOf(dialogWindow.decorView), WindowInspector.getGlobalWindowViews().filter { it.hasWindowFocus() })
            dialogWindow.decorView.viewTreeObserver.addOnDrawListener(listener)
            dialogWindow.decorView.postInvalidateOnAnimation()
        }
        try { check(drawn.await(10, TimeUnit.SECONDS)) { "Actual baseline Dialog decor did not draw" } }
        finally {
            instrumentation.runOnMainSync {
                if (dialogWindow.decorView.viewTreeObserver.isAlive) dialogWindow.decorView.viewTreeObserver.removeOnDrawListener(listener)
            }
        }
        instrumentation.uiAutomation.waitForIdle(200, 5_000)
        compose.waitForIdle()
        assertBaselineWindow()
        assertEquals("Capture the same stable initial state", before, anchors())
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            assertEquals(expectedWidthPx, bitmap.width)
            assertEquals(expectedHeightPx, bitmap.height)
            assertEquals(before, anchors())
            var inkSamples = 0
            for (y in 0 until bitmap.height step 20) for (x in 0 until bitmap.width step 20) {
                val color = bitmap.getPixel(x, y)
                if (android.graphics.Color.red(color) < 170 && android.graphics.Color.green(color) < 170 &&
                    android.graphics.Color.blue(color) < 170) inkSamples += 1
            }
            assertTrue("Reject a blank screenshot as evidence", inkSamples > 8)
            inspect?.invoke(bitmap)
            if (capturePractice && inspect == null) {
                val output = File(instrumentation.targetContext.cacheDir, "practice-28-exit.png")
                output.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
            }
            if (phase != null) {
                val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "visual-qa")
                check(folder.isDirectory || folder.mkdirs())
                val output = File(folder, "28-learning-exit-$snapshotLabel-$phase.png")
                check(output.canonicalFile.parentFile == folder.canonicalFile)
                output.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
            }
        } finally { bitmap.recycle() }
    }

    private fun titleInkBounds(bitmap: android.graphics.Bitmap, heading: Rect): Rect {
        var left = bitmap.width
        var right = 0
        var top = bitmap.height
        var bottom = 0
        var samples = 0
        for (y in heading.top.toInt() until heading.bottom.toInt()) for (x in heading.left.toInt() until heading.right.toInt()) {
            val color = bitmap.getPixel(x, y)
            val red = android.graphics.Color.red(color)
            val green = android.graphics.Color.green(color)
            val blue = android.graphics.Color.blue(color)
            if (maxOf(red, green, blue) < 90 && blue > red + 8) {
                samples += 1
                left = minOf(left, x)
                right = maxOf(right, x + 1)
                top = minOf(top, y)
                bottom = maxOf(bottom, y + 1)
            }
        }
        assertTrue("The real isolated heading must supply substantial ink before a geometry verdict", samples > 100)
        return Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    }

    private fun paintedButtonBounds(bitmap: android.graphics.Bitmap, actionBounds: Rect, index: Int): Rect {
        val x0 = floor(actionBounds.left).toInt().coerceAtLeast(0)
        val y0 = floor(actionBounds.top).toInt().coerceAtLeast(0)
        val x1 = ceil(actionBounds.right).toInt().coerceAtMost(bitmap.width)
        val y1 = ceil(actionBounds.bottom).toInt().coerceAtMost(bitmap.height)
        val width = x1 - x0
        val height = y1 - y0
        assertTrue("The real action must provide a nonempty bounded region for paint inspection", width > 0 && height > 0)
        val mask = BooleanArray(width * height) { offset ->
            val color = bitmap.getPixel(x0 + offset % width, y0 + offset / width)
            val red = android.graphics.Color.red(color)
            val green = android.graphics.Color.green(color)
            val blue = android.graphics.Color.blue(color)
            when (index) {
                0, 2 -> abs(red - 172) < 18 && abs(green - 80) < 18 && abs(blue - 55) < 18
                1 -> abs(red - 183) < 14 && abs(green - 169) < 14 && abs(blue - 144) < 14
                else -> error("Unknown learning-exit action")
            }
        }
        // Largest connected fill excludes disconnected white lettering, paper texture
        // and decorative pixels. Restricting to the actual action prevents neighboring
        // page artwork from being mistaken for the button body.
        val queue = IntArray(mask.size)
        var largestCount = 0
        var largest = Rect.Zero
        for (seed in mask.indices) {
            if (!mask[seed]) continue
            var head = 0
            var tail = 1
            queue[0] = seed
            mask[seed] = false
            var left = width
            var right = 0
            var top = height
            var bottom = 0
            fun enqueue(offset: Int) {
                if (mask[offset]) {
                    mask[offset] = false
                    queue[tail++] = offset
                }
            }
            while (head < tail) {
                val point = queue[head++]
                val x = point % width
                val y = point / width
                left = minOf(left, x)
                right = maxOf(right, x + 1)
                top = minOf(top, y)
                bottom = maxOf(bottom, y + 1)
                if (x > 0) enqueue(point - 1)
                if (x + 1 < width) enqueue(point + 1)
                if (y > 0) enqueue(point - width)
                if (y + 1 < height) enqueue(point + width)
            }
            if (tail > largestCount) {
                largestCount = tail
                largest = Rect((x0 + left).toFloat(), (y0 + top).toFloat(), (x0 + right).toFloat(), (y0 + bottom).toFloat())
            }
        }
        val fraction = largestCount.toFloat() / (width * height)
        assertTrue("Connected fill or outline for action $index occupies $fraction of its touch area",
            if (index == 0) fraction > .65f else fraction in 0.025f..0.12f)
        return largest
    }

    private fun string(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
    private data class Choice(val tag: String, val title: Int, val description: Int)
    private val choices = listOf(
        Choice("learning-exit-continue", R.string.learning_exit_continue, R.string.learning_exit_continue_explanation),
        Choice("learning-exit-pause", R.string.learning_exit_pause, R.string.learning_exit_pause_explanation),
        Choice("learning-exit-abandon", R.string.learning_exit_abandon, R.string.learning_exit_abandon_explanation),
    )

    private companion object {
        fun fits(box: Rect, clip: Rect) = box.top >= clip.top - 1f && box.bottom <= clip.bottom + 1f &&
            box.left >= clip.left - 1f && box.right <= clip.right + 1f
    }
}
