package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlAlertDialog
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.feature.learning.domain.normalizedEnglishTypography
import kotlin.math.roundToInt

@Composable
fun HandwritingCopyScreen(
    state: HandwritingCopyUiState,
    onAction: (HandwritingCopyAction) -> Unit,
) {
    val sentence = state.chapter.sentences.first { it.sentenceId == state.currentFocusSentenceId }
    // Keep the last finished copy visible until leaving the page. A skip or new attempt
    // clears the canvas. No stroke data is persisted in the learning checkpoint.
    val attempt = if (state.copyInProgress) state.canvasRevision else state.canvasRevision - 1
    val points = remember(state.chapter.chapterId, sentence.sentenceId, attempt, state.skippedCopyCount) {
        mutableStateListOf<Offset?>()
    }
    val hasInk by remember(state.chapter.chapterId, sentence.sentenceId, attempt, state.skippedCopyCount) {
        derivedStateOf { points.isNotEmpty() }
    }
    ExerciseTutor(state.tutorHint(hasInk))
    val guided = LocalTutor.current != null
    StudySheet(
        title = stringResource(R.string.handwriting_title),
        onBack = { onAction(HandwritingCopyAction.BackRequested) },
        tutorBesideTask = true,
        footer = {
            if (guided) CopyProgress(state)
            HandwritingControls(state, onAction, hasInk) { points.clear() }
        },
    ) {
        val compact = maxWidth < 590.dp || maxHeight < 185.dp
        FamiliarBilingualContent(sentence, english = { modifier ->
            Text(sentence.textEn.normalizedEnglishTypography(), modifier, color = RlColor.Ink,
                fontFamily = RlFont.Brand, fontWeight = FontWeight.Medium, letterSpacing = (-.45).sp,
                fontSize = if (compact) 18.sp else 21.sp, lineHeight = if (compact) 23.sp else 28.sp)
        }) {
            val noteWidth = (maxWidth * .21f).coerceAtLeast(110.dp).coerceAtMost(maxWidth * .32f)
            Row(Modifier.fillMaxSize().testTag("handwriting-workspace"),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
                if (!guided) CopyInstructions(state, Modifier.width(noteWidth).fillMaxHeight().familiarDivider())
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (!guided && (state.saving || state.saveFailed)) {
                        Text(
                            stringResource(if (state.saving) R.string.handwriting_saving else R.string.handwriting_save_failed),
                            Modifier.heightIn(max = 48.dp).verticalScroll(rememberScrollState()),
                            color = if (state.saving) RlColor.TextSecondary else RlColor.Error,
                            fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 20.sp,
                        )
                    }
                    key(state.chapter.chapterId, sentence.sentenceId, attempt, state.skippedCopyCount) {
                        CopyPaper(points, enabled = state.copyInProgress && !state.saving)
                    }
                }
            }
        }
    }
}

/** Progress stays with the actions so that saving never changes the canvas coordinates. */
@Composable
private fun CopyProgress(state: HandwritingCopyUiState) {
    val attempt = state.confirmedCopyCount + state.skippedCopyCount + 1
    val status = when {
        state.saving -> "正在保存…"
        state.saveFailed -> "保存失败，请重试"
        state.copyInProgress && attempt > state.requiredCopyCount -> "加练第 ${attempt - state.requiredCopyCount} 次"
        state.copyInProgress -> "第 $attempt / ${state.requiredCopyCount} 次"
        state.skippedCopyCount > 0 -> "已写 ${state.confirmedCopyCount} 次 · 跳过 ${state.skippedCopyCount} 次"
        else -> "已完成 ${state.confirmedCopyCount} 次"
    }
    Box(Modifier.padding(end = 6.dp).testTag("handwriting-attempt-status-container")) {
        Text(status, Modifier.testTag("handwriting-attempt-status"),
            color = if (state.saveFailed) RlColor.Error else RlColor.TextSecondary,
            fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Medium,
            fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun CopyInstructions(state: HandwritingCopyUiState, modifier: Modifier) {
    val attempt = state.confirmedCopyCount + state.skippedCopyCount + 1
    val status = when {
        state.copyInProgress -> "第 $attempt 次 · 至少 ${state.requiredCopyCount} 次"
        state.skippedCopyCount > 0 -> "已完成 ${state.confirmedCopyCount} 次 · 跳过 ${state.skippedCopyCount} 次"
        else -> "已完成 ${state.confirmedCopyCount} 次"
    }
    BoxWithConstraints(modifier.padding(end = 8.dp)) {
        val compact = maxHeight < 120.dp || LocalDensity.current.fontScale > 1.3f
        val artworkHeight = (maxHeight - if (compact) 65.dp else 76.dp).coerceIn(0.dp, 60.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp, Alignment.CenterVertically)) {
            if (artworkHeight > 16.dp) {
                Image(painterResource(R.drawable.rl_practice_write), null, Modifier.fillMaxWidth().height(artworkHeight),
                    contentScale = ContentScale.Fit)
            }
            Text(
                "照着当前句\n完整抄写", Modifier.fillMaxWidth().testTag("handwriting-instruction-note"),
                color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, fontSize = if (compact) 13.sp else 14.sp,
                lineHeight = if (compact) 18.sp else 21.sp,
            )
            Box(Modifier.fillMaxWidth().testTag("handwriting-attempt-status-container")) {
                Text(
                    status, Modifier.fillMaxWidth().testTag("handwriting-attempt-status"),
                    color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium, autoSize = TextAutoSize.StepBased(10.sp, 13.sp),
                )
            }
        }
    }
}

@Composable
private fun CopyPaper(points: MutableList<Offset?>, enabled: Boolean) {
    Box(Modifier.fillMaxSize().clipToBounds().testTag("handwriting-paper")
        .background(Color(0xA8FFFCF4)).drawBehind {
            val line = 1.dp.toPx()
            drawLine(Color(0x80BD806B), Offset(line / 2, 0f), Offset(line / 2, size.height), line)
            val rows = (size.height / 37.dp.toPx()).roundToInt().coerceAtLeast(2)
            for (index in 1 until rows) {
                val y = index * size.height / rows
                drawLine(Color(0x5AAD835B), Offset(0f, y), Offset(size.width, y), line)
            }
        }.padding(2.dp)) {
        Box(Modifier.fillMaxSize().clipToBounds().testTag("handwriting-drawing-region")) {
            Canvas(Modifier.fillMaxSize().clipToBounds().testTag("handwriting-canvas")
                .semantics { contentDescription = "手写抄写区" }
                .pointerInput(enabled, points) {
                    if (!enabled) return@pointerInput
                    fun normalized(point: Offset) = Offset(
                        (point.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                        (point.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
                    )
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        points += null
                        points += normalized(down.position)
                        drag(down.id) { change ->
                            points += normalized(change.position)
                            change.consume()
                        }
                    }
                }) {
                val thickness = (size.height * .017f).coerceIn(2.dp.toPx(), 4.dp.toPx())
                val ink = Color(0xFF38566B)
                var last: Offset? = null
                for (point in points) {
                    val current = point?.let { Offset(it.x * size.width, it.y * size.height) }
                    if (current != null) {
                        val start = last
                        if (start == null) drawCircle(ink, thickness / 2, current)
                        else drawLine(ink, start, current, thickness, StrokeCap.Round)
                    }
                    last = current
                }
            }
        }
    }
}

@Composable
private fun HandwritingControls(
    state: HandwritingCopyUiState,
    onAction: (HandwritingCopyAction) -> Unit,
    hasInk: Boolean,
    onClear: () -> Unit,
) {
    var confirmSkip by remember(state.currentFocusSentenceId, state.canvasRevision) { mutableStateOf(false) }
    val markSkipped = LocalStudyPartialSkip.current
    val skipCopy = { onAction(HandwritingCopyAction.SkipCopyRequested) }
    if (confirmSkip) {
        RlAlertDialog(
            onDismissRequest = { confirmSkip = false },
            title = { Text("跳过这一遍抄写？") },
            text = { Text("这一遍的笔迹会清空。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSkip = false
                    markSkipped?.invoke(skipCopy)
                }) { Text("跳过这一遍") }
            },
            dismissButton = { TextButton(onClick = { confirmSkip = false }) { Text("继续抄写") } },
        )
    }
    if (state.copyInProgress) {
        LearningAction("清空重写", onClear, Modifier.testTag("handwriting-clear"), enabled = !state.saving && hasInk)
        if (markSkipped != null) {
            LearningAction("跳过本步", {
                if (hasInk) confirmSkip = true else markSkipped(skipCopy)
            }, enabled = !state.saving)
        }
    } else {
        LearningAction(stringResource(R.string.handwriting_copy_again),
            { onAction(HandwritingCopyAction.CopyAgainRequested) }, enabled = !state.saving)
    }
    LearningAction(
        text = (if (!state.copyInProgress) LocalStudyNextLabel.current else null) ?: stringResource(
            if (state.copyInProgress) R.string.handwriting_finished
            else if (state.chapter.sentences.lastOrNull { it.isFocus }?.sentenceId != state.currentFocusSentenceId)
                R.string.handwriting_next_sentence
            else R.string.handwriting_continue,
        ),
        enabled = !state.saving && (!state.copyInProgress || hasInk),
        onClick = {
            onAction(if (state.copyInProgress) HandwritingCopyAction.WrittenFinished else HandwritingCopyAction.ContinueRequested)
        },
        modifier = Modifier.testTag("handwriting-finish"), primary = true,
    )
}

internal fun HandwritingCopyUiState.tutorHint(hasInk: Boolean): ExerciseHint = when {
    saving -> waitingHint("正在同步抄写进度。")
    saveFailed -> encouragement("进度没能同步，请再试一次。")
    !copyInProgress && minimumCompleted -> praise("写完啦！对照原句再看一眼。")
    !copyInProgress -> ExerciseHint("继续，或再抄一遍。", TutorPose.Rest)
    hasInk -> waitingHint("抄完这一遍，点「我已写完」。")
    confirmedCopyCount > 0 -> encouragement("再抄一遍，留意单词的拼写。")
    else -> ExerciseHint("照着英文，用手指把整句写下来。")
}
