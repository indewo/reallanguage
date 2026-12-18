package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.font.FontFamily
import com.reallanguage.app.core.designsystem.EditorialFont
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlPrimaryButton
import com.reallanguage.app.core.designsystem.RlShape
import com.reallanguage.app.core.designsystem.RlSpace

@Composable
fun ReadWriteCorrectionScreen(
    state: ReadWriteCorrectionUiState,
    onAction: (ReadWriteCorrectionAction) -> Unit,
) {
    val points = remember { mutableStateListOf<Offset?>() }
    val hasInk = remember { derivedStateOf { points.isNotEmpty() } }
    ExerciseTutor(state.tutorHint(hasInk.value))
    ChapterWritingFrame(state.chapter, state.currentFocusSentenceId, stageTitle = "读写订正",
        workspaceMinHeight = 220.dp,
        renderWorkspacePaper = false,
        focusOnlyContext = true,
        centerLeftPanelContent = true,
        onBack = { onAction(ReadWriteCorrectionAction.BackRequested) },
        leftPanelContent = {
            Text("订正提示", color = androidx.compose.ui.graphics.Color.White, fontSize = 20.sp, fontFamily = EditorialFont.Serif)
            state.lockedHintItems.forEach { Text(it, color = androidx.compose.ui.graphics.Color.White, fontSize = 15.sp) }
        },
        footer = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LearningAction(stringResource(R.string.formation_back), { onAction(ReadWriteCorrectionAction.BackRequested) }, Modifier.weight(1f), enabled = !state.saving)
                LearningAction("清空重写", { points.clear() }, Modifier.weight(1f).testTag("correction-clear"), enabled = !state.saving && points.isNotEmpty())
                LearningAction(stringResource(if (state.audioLooping) R.string.learning_mute else R.string.learning_pronounce),
                    { onAction(ReadWriteCorrectionAction.AudioToggled) }, Modifier.weight(1f), enabled = !state.saving)
                StudySkipAction(Modifier.weight(1f), !state.saving)
                LearningAction(stringResource(R.string.handwriting_finished), { onAction(ReadWriteCorrectionAction.WrittenFinished) },
                    Modifier.weight(1.4f), enabled = !state.saving, primary = true)
            }
        }) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(RlSpace.Space12)) {
            Text("抄写当前句，完成后点击“我已写完”", color = RlColor.TextSecondary, fontSize = 14.sp)
            Box(Modifier.fillMaxWidth().weight(1f)) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.rl_ruled_handwriting_paper), null, Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
            Canvas(
                // Keep a gutter outside the ink surface for vertical page scrolling.
                Modifier.fillMaxSize().padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 12.dp).clipToBounds()
                    .testTag("correction-writing-canvas")
                    .pointerInput(state.saving) {
                        if (!state.saving) {
                            detectDragGestures(
                                onDragStart = { points += null; points += it },
                                onDrag = { change, _ -> change.consume(); points += change.position },
                            )
                        }
                    },
            ) {
                points.zipWithNext().forEach { (start, end) ->
                    if (start != null && end != null) {
                        drawLine(
                            RlColor.TextPrimary,
                            start,
                            end,
                            5.dp.toPx(),
                            StrokeCap.Round,
                        )
                    }
                }
            }
            }
            if (state.saveFailed) {
                Text(stringResource(R.string.read_write_correction_save_failed), color = RlColor.Error)
            }
            if (state.audioFailed) {
                Text(stringResource(R.string.learning_audio_failed), color = RlColor.Error)
                androidx.compose.material3.TextButton(onClick = { onAction(ReadWriteCorrectionAction.RegenerateAudioRequested) }, enabled = !state.saving) {
                    Text("重新生成发音（重新计费）")
                }
            }
        }
    }
}

internal fun ReadWriteCorrectionUiState.tutorHint(hasInk: Boolean): ExerciseHint = when {
    saving -> waitingHint("正在同步订正进度。")
    audioLooping -> listeningHint("听着原句，留意刚才没听清的地方。")
    saveFailed -> encouragement("订正没保存，再点「我已写完」。")
    hasInk -> waitingHint("写完后，点「我已写完」。")
    audioFailed -> encouragement("可以先对照上面的英文抄写。")
    else -> ExerciseHint("对照原句，把整句再写一遍。")
}
