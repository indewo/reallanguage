package com.reallanguage.app.feature.learning.presentation

import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import kotlin.math.abs
import org.junit.Assert.assertTrue

/** Verify actual round marks on the ruled sheet. The new drawing surface spans the whole
 * paper, so the old punch-strip bitmap's width/height ratio no longer measures its holes. */
internal fun assertStudySheetHoles(node: SemanticsNodeInteraction) {
    val bitmap = node.assertIsDisplayed().captureToImage().asAndroidBitmap()
    try {
        val bindingWidth = (bitmap.width * .025f).toInt().coerceAtLeast(3)
        fun inside(x: Int, y: Int): Boolean {
            val pixel = bitmap.getPixel(x, y)
            return abs(Color.red(pixel) - 213) <= 2 && abs(Color.green(pixel) - 198) <= 2 &&
                abs(Color.blue(pixel) - 176) <= 2
        }
        val xs = 0 until bindingWidth
        val ys = 0 until bitmap.height
        val axis = xs.maxBy { x -> ys.count { y -> inside(x, y) } }
        var top = -1
        var marks = 0
        for (y in ys) {
            if (inside(axis, y)) {
                if (top == -1) top = y
            } else if (top >= 0) {
                val diameter = y - top
                val mid = top + diameter / 2
                val width = xs.count { inside(it, mid) }
                if (diameter >= 2) {
                    assertTrue("Binding mark at y=$mid should be circular, measured ${width}x$diameter",
                        abs(width - diameter) <= 2)
                    marks++
                }
                top = -1
            }
        }
        assertTrue("Expected at least three complete binding holes, found $marks", marks >= 3)
    } finally {
        bitmap.recycle()
    }
}
