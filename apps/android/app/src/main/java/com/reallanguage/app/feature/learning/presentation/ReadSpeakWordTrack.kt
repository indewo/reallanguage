package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import com.reallanguage.app.core.designsystem.RlFont
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlSpace
import com.reallanguage.app.feature.learning.domain.FixedLearningSentence
import kotlinx.coroutines.isActive

/** The current sentence stays in its original row; a held finger reveals overflow in that row. */
@Composable
internal fun ReadSpeakWordTrack(
    sentence: FixedLearningSentence,
    listening: Boolean,
    highlightedWordCount: Int,
    modifier: Modifier,
    onAction: (ReadSpeakAction) -> Unit,
) {
    val words = remember(sentence.textEn) { sentence.textEn.split(Regex("\\s+")) }
    val scroll = rememberScrollState()
    val starts = remember(words) { FloatArray(words.size) { Float.POSITIVE_INFINITY } }
    val ends = remember(words) { FloatArray(words.size) { Float.POSITIVE_INFINITY } }
    val density = LocalDensity.current
    val paddingPx = with(density) { RlSpace.Space8.toPx() }
    val edgePx = paddingPx * 4f
    var viewportWidth by remember { mutableStateOf(0) }
    var visibleBounds by remember { mutableStateOf(Rect.Zero) }
    var pointer by remember(words) { mutableStateOf<Offset?>(null) }
    val lastNotified = remember(words, listening) { intArrayOf(highlightedWordCount - 1) }
    val measurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = RlFont.Brand, letterSpacing = (-.5).sp,
    )
    val gap = with(density) { 5.sp.toDp() }
    val textSize = remember(words, textStyle, density, measurer, viewportWidth) {
        // Fit short phrases without truncating their last word. Long sentences keep
        // legible type and use the same gesture-driven viewport as before.
        val available = viewportWidth - with(density) { (words.size - 1) * gap.roundToPx() }
        listOf(31, 29, 27, 25, 23, 21, 19, 18).firstOrNull { size ->
            var remaining = available
            val style = textStyle.copy(fontSize = size.sp)
            words.all { word ->
                remaining -= measurer.measure(word, style, softWrap = false).size.width
                remaining >= 0
            }
        } ?: 22
    }
    val latestHighlight by rememberUpdatedState(highlightedWordCount)
    val latestAction by rememberUpdatedState(onAction)
    val latestListening by rememberUpdatedState(listening)
    val notifyPassed: (Float) -> Unit = { visibleX ->
        val contentX = visibleX + scroll.value
        val last = words.indices.lastOrNull { index ->
            contentX >= starts[index] &&
                (index < words.lastIndex || ends[index] <= scroll.value + visibleBounds.right + 1f)
        } ?: -1
        val first = maxOf(lastNotified[0] + 1, latestHighlight)
        if (last >= first) {
            lastNotified[0] = last
            for (index in first..last) latestAction(ReadSpeakAction.WordReached(index))
        }
    }
    val latestNotify by rememberUpdatedState(notifyPassed)
    LaunchedEffect(sentence.sentenceId, listening) {
        if (listening) scroll.scrollTo(0)
    }
    val edgeDirection = when {
        pointer == null || viewportWidth == 0 || !visibleBounds.contains(pointer!!) -> 0
        pointer!!.x >= visibleBounds.right - edgePx -> 1
        pointer!!.x <= visibleBounds.left + edgePx -> -1
        else -> 0
    }
    LaunchedEffect(listening, edgeDirection, words) {
        if (!listening || edgeDirection == 0) return@LaunchedEffect
        var previousFrame = withFrameNanos { it }
        while (isActive) {
            val frame = withFrameNanos { it }
            val position = pointer ?: break
            if (!visibleBounds.contains(position)) break
            val seconds = ((frame - previousFrame) / 1_000_000_000f).coerceIn(0f, .05f)
            previousFrame = frame
            scroll.scrollBy(edgeDirection * paddingPx * 30f * seconds)
            latestNotify(position.x)
            if ((edgeDirection > 0 && !scroll.canScrollForward) ||
                (edgeDirection < 0 && !scroll.canScrollBackward)
            ) break
        }
    }
    Row(
        modifier = modifier.heightIn(min = 60.dp)
            .onSizeChanged { viewportWidth = it.width }
            .onGloballyPositioned { coordinates ->
                val clipped = coordinates.findRootCoordinates()
                    .localBoundingBoxOf(coordinates, clipBounds = true)
                visibleBounds = clipped.translate(-coordinates.localToRoot(Offset.Zero))
            }
            .pointerInput(sentence.sentenceId, sentence.textEn) {
                fun track(position: Offset) {
                    val bounds = visibleBounds
                    pointer = if (bounds.width > 1f && position.y >= bounds.top && position.y < bounds.bottom) {
                        Offset(position.x.coerceIn(bounds.left, bounds.right - 1f), position.y)
                    } else null
                    pointer?.let { latestNotify(it.x) }
                }
                detectHorizontalDragGestures(
                    onDragStart = { position ->
                        if (!latestListening) latestAction(ReadSpeakAction.StartRequested)
                        track(position)
                    },
                    onDragEnd = { pointer = null },
                    onDragCancel = { pointer = null },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        track(change.position)
                    },
                )
            }
            .drawBehind {
                val y = size.height - 1.dp.toPx()
                drawLine(Color(0xFFC4B79C), Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                if (highlightedWordCount > 0 && words.isNotEmpty()) {
                    val progress = (highlightedWordCount.toFloat() / words.size).coerceIn(0f, 1f)
                    val inset = 1.5.dp.toPx()
                    drawLine(Color(0xFFAC5037), Offset(inset, y - 2.dp.toPx()),
                        Offset((size.width - inset) * progress, y - 2.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
                }
            }
            .horizontalScroll(scroll, enabled = false),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        words.forEachIndexed { index, word ->
            Text(
                word,
                style = textStyle.copy(fontSize = textSize.sp, lineHeight = (textSize * 1.28f).sp),
                color = if (index < highlightedWordCount) Color(0xFF334F65) else RlColor.Ink,
                modifier = Modifier
                    // Keep the gesture and visible row in the same coordinate space. Inner
                    // word padding reserves room for the marker without shifting the clip.
                    .padding(top = 6.dp, bottom = 15.dp)
                    .onGloballyPositioned { coordinates ->
                        starts[index] = coordinates.positionInParent().x
                        ends[index] = coordinates.positionInParent().x + coordinates.size.width
                    }
                    .drawBehind {
                        if (index < highlightedWordCount) drawRect(
                            Color(0x9EEDD596), Offset(0f, size.height * .56f), Size(size.width, size.height * .38f),
                        )
                    }
                    .testTag("read-speak-word-$index")
                    .clickable(enabled = listening) {
                        if (index < words.lastIndex || ends[index] <= scroll.value + visibleBounds.right + 1f) {
                            onAction(ReadSpeakAction.WordReached(index))
                        }
                    },
            )
        }
    }
}
