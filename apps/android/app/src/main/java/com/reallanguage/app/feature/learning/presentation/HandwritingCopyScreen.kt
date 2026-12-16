package com.reallanguage.app.feature.learning.presentation

import com.reallanguage.app.core.designsystem.RlAlertDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlPrimaryButton
import com.reallanguage.app.core.designsystem.RlShape
import com.reallanguage.app.core.designsystem.RlSpace

@Composable
fun HandwritingCopyScreen(
    state: HandwritingCopyUiState,
    onAction: (HandwritingCopyAction) -> Unit,
) {
    val points = remember(state.canvasRevision) { mutableStateListOf<Offset?>() }
    ChapterWritingFrame(
        chapter = state.chapter,
        currentFocusSentenceId = state.currentFocusSentenceId,
        stageTitle = stringResource(R.string.handwriting_title),
        onBack = { onAction(HandwritingCopyAction.BackRequested) },
        centerLeftPanelContent = true,
        focusOnlyContext = true,
        fitWorkspaceToViewport = true,
        renderWorkspacePaper = false,
        leftPanelContent = {
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
                    .testTag("handwriting-instruction-note"),
            ) {
                Image(
                    painter = painterResource(R.drawable.rl_torn_note),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.FillBounds,
                )
                Text(
                    "照着当前句\n完整抄写",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = RlColor.Ink,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    ),
                )
            }
            Spacer(Modifier.weight(1f))
            Surface(
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .widthIn(max = 96.dp)
                    .requiredHeightIn(min = 48.dp)
                    .padding(top = RlSpace.Space4, bottom = 2.dp)
                    .testTag("handwriting-attempt-status-container"),
                color = RlColor.Primary.copy(alpha = .82f),
                shape = RlShape.Small,
            ) {
                Text(
                    if (state.copyInProgress) "第${state.confirmedCopyCount + state.skippedCopyCount + 1}次\n至少${state.requiredCopyCount}次"
                    else "已完成${state.confirmedCopyCount}次\n至少${state.requiredCopyCount}次",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("handwriting-attempt-status"),
                    color = RlColor.OnPrimary,
                    maxLines = 2,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, lineHeight = 14.sp),
                )
            }
        },
        footer = { HandwritingControls(state, onAction, points.isNotEmpty()) { points.clear() } },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().testTag("handwriting-workspace"),
            verticalArrangement = Arrangement.spacedBy(RlSpace.Space4),
        ) {
            if (state.saving) {
                Text(
                    stringResource(R.string.handwriting_saving),
                    color = RlColor.TextSecondary,
                )
            }
            if (state.saveFailed) {
                Text(stringResource(R.string.handwriting_save_failed), color = RlColor.Error)
            }
            key(state.canvasRevision) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f)
                        .clipToBounds()
                        .testTag("handwriting-paper"),
                ) {
                    Image(
                        painter = painterResource(R.drawable.rl_ruled_handwriting_paper),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds,
                    )
                    Box(
                        modifier = Modifier.fillMaxSize()
                            .padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 22.dp)
                            .clipToBounds()
                            .testTag("handwriting-drawing-region"),
                    ) {
                        Canvas(
                            modifier = Modifier.fillMaxSize()
                                .clipToBounds()
                                .testTag("handwriting-canvas")
                                .pointerInput(state.copyInProgress) {
                                    if (state.copyInProgress) {
                                        fun clamped(offset: Offset) = Offset(
                                            x = offset.x.coerceIn(0f, size.width.toFloat()),
                                            y = offset.y.coerceIn(0f, size.height.toFloat()),
                                        )
                                        detectDragGestures(
                                            onDragStart = { offset ->
                                                points += null
                                                points += clamped(offset)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                points += clamped(change.position)
                                            },
                                        )
                                    }
                                },
                        ) {
                            points.zipWithNext().forEach { (start, end) ->
                                if (start != null && end != null) {
                                    drawLine(
                                        color = RlColor.PrimaryPressed,
                                        start = start,
                                        end = end,
                                        strokeWidth = 5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                        }
                    }
                    Image(
                        painter = painterResource(R.drawable.rl_diary_fountain_pen),
                        contentDescription = null,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd)
                            .width(78.dp).height(176.dp)
                            .padding(end = RlSpace.Space8, bottom = RlSpace.Space8),
                        contentScale = ContentScale.Fit,
                        alpha = .94f,
                    )
                }
            }
        }
    }
}

@Composable
private fun HandwritingControls(state: HandwritingCopyUiState, onAction: (HandwritingCopyAction) -> Unit,
    canClear: Boolean, onClear: () -> Unit) {
  val confirmSkip = remember { androidx.compose.runtime.mutableStateOf(false) }
  val markSkipped = LocalStudyPartialSkip.current
  val skipCopy = { onAction(HandwritingCopyAction.SkipCopyRequested) }
  if (confirmSkip.value) {
      RlAlertDialog(
          onDismissRequest = { confirmSkip.value = false },
          title = { Text("跳过这一遍抄写？") },
          text = { Text("这一遍的笔迹会清空。") },
          confirmButton = {
              androidx.compose.material3.TextButton(onClick = {
                  confirmSkip.value = false
                  markSkipped?.invoke(skipCopy)
              }) { Text("跳过这一遍") }
          },
          dismissButton = {
              androidx.compose.material3.TextButton(onClick = { confirmSkip.value = false }) { Text("继续抄写") }
          },
      )
  }
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val compact = maxWidth < 650.dp * LocalDensity.current.fontScale
    val controls: @Composable (Modifier) -> Unit = { controlsModifier ->
        Row(
                modifier = controlsModifier,
                horizontalArrangement = Arrangement.spacedBy(RlSpace.Space8),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = onClear, enabled = state.copyInProgress && !state.saving && canClear,
                    modifier = Modifier.weight(.65f).heightIn(min = 48.dp).testTag("handwriting-clear")) {
                    Text("清空重写")
                }
                if (!state.copyInProgress) {
                    OutlinedButton(
                        onClick = { onAction(HandwritingCopyAction.CopyAgainRequested) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.handwriting_copy_again))
                    }
                }
                if (state.copyInProgress && markSkipped != null) {
                    LearningAction("跳过本步", {
                        if (canClear) confirmSkip.value = true else markSkipped(skipCopy)
                    }, Modifier.weight(.8f), enabled = !state.saving)
                }
                RlPrimaryButton(
                    text = (if (!state.copyInProgress) LocalStudyNextLabel.current else null) ?: stringResource(
                        if (state.copyInProgress) R.string.handwriting_finished
                        else if (state.chapter.sentences.filter { it.isFocus }.lastOrNull()?.sentenceId != state.currentFocusSentenceId)
                            R.string.handwriting_next_sentence
                        else R.string.handwriting_continue,
                    ),
                    enabled = !state.saving,
                    onClick = {
                        onAction(
                            if (state.copyInProgress) HandwritingCopyAction.WrittenFinished
                            else HandwritingCopyAction.ContinueRequested,
                        )
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        .testTag("handwriting-finish"),
                    containerColor = RlColor.ActionVivid,
                )
            }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        controls(Modifier.fillMaxWidth(if (compact) 1f else .78f))
    }
  }
}
