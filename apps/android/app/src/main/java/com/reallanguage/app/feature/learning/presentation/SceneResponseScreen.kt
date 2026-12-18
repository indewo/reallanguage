package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.feature.learning.domain.SceneEvaluationDecision

@Composable
fun SceneResponseScreen(
    state: SceneResponseUiState,
    onExit: (() -> Unit)? = null,
    playing: Boolean = false,
    onAction: (SceneResponseAction) -> Unit,
) {
    val task = state.currentTask
    ExerciseTutor(state.tutorHint(playing))
    val checking = state.submitting || state.transcribing
    val busy = state.recording || checking
    val technical = state.technicalRetryBlocked || state.technicalRetryPending
    val focusManager = LocalFocusManager.current
    val dispatch: (SceneResponseAction) -> Unit = {
        focusManager.clearFocus()
        onAction(it)
    }
    StudySheet(
        stringResource(R.string.scene_response_title),
        onBack = { dispatch(SceneResponseAction.BackRequested) },
        onExit = onExit ?: LocalLearningExitAction.current,
        backEnabled = !busy,
        tutorBesideTask = true,
        footerModifier = Modifier.testTag("scene-response-footer"),
        footer = { SceneControls(state, playing, dispatch) },
    ) {
        val compact = maxHeight < 190.dp || maxWidth < 550.dp || LocalDensity.current.fontScale > 1.25f
        val guided = LocalTutor.current != null
        val tight = guided && compact
        val notice = if (tight) Modifier.heightIn(max = maxHeight * .35f).verticalScroll(rememberScrollState())
            else Modifier
        Column(Modifier.fillMaxSize().testTag("scene-response-workspace")) {
            if (busy) {
                PracticeRecordingStatus(state.recording, scene = true)
            } else if (technical) {
                Text(
                    stringResource(if (state.technicalRetryBlocked) R.string.full_sentence_speaking_retry_blocked
                        else R.string.learning_audio_retry_pending),
                    modifier = notice.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    color = RlColor.Error, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
                )
            }
            if (task == null) {
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                    when {
                        state.progressFailed -> Text(stringResource(R.string.full_sentence_speaking_progress_failed), color = RlColor.Error)
                        state.taskPreparationFailed -> Text(stringResource(R.string.scene_response_preparation_failed), color = RlColor.Error)
                        else -> PracticePreparationStatus(stringResource(R.string.scene_response_loading))
                    }
                }
                return@Column
            }
            key(task.taskId, state.roundIndex) {
                if (guided) {
                    SceneConversation(state, busy, technical, dispatch, onAction)
                } else {
                    val contextScroll = rememberScrollState()
                    val dialogueScroll = rememberScrollState()
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        Column(
                            Modifier.weight(.31f).fillMaxHeight()
                                .padding(end = if (compact) 10.dp else 16.dp)
                                .testTag("scene-background-viewport").verticalScroll(contextScroll),
                            verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 11.dp,
                                Alignment.CenterVertically),
                        ) {
                            StudyLabel("场景情境  |  ${state.taskIndex + 1} / ${state.tasks.size}")
                            if (state.roundCount > 1) {
                                Text(stringResource(R.string.scene_response_round_total, state.displayRound, state.roundCount),
                                    fontSize = 13.sp, lineHeight = 18.sp, fontFamily = EditorialFont.Serif, color = Color(0xFF435F77))
                            }
                            if (!task.backgroundEn.isNullOrBlank()) Text(
                                task.backgroundEn, Modifier.testTag("scene-background-scroll"), color = RlColor.Ink,
                                fontFamily = RlFont.Brand, fontWeight = FontWeight.Medium,
                                fontSize = if (compact) 15.sp else 16.sp,
                                lineHeight = if (compact) 21.sp else 23.sp,
                                letterSpacing = (-.18).sp,
                            )
                            if (!state.isFinalRound) StudyHint(task.targetSentenceEn)
                        }

                        VerticalDivider(color = Color(0x9CC9B99E))
                        Column(
                            Modifier.weight(.69f).fillMaxHeight()
                                .padding(start = if (compact) 14.dp else 30.dp)
                                .testTag("scene-content-scroll-viewport").verticalScroll(dialogueScroll),
                            verticalArrangement = Arrangement.spacedBy(if (compact || busy) 7.dp else 13.dp, Alignment.CenterVertically),
                        ) {
                            if (!busy) Text(
                                "与对方对话", fontFamily = EditorialFont.Serif, color = Color(0xFF435F77),
                                fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 21.sp,
                            )
                            Text(task.contextLines.joinToString("\n") { "${it.speaker} · ${it.textEn}" },
                                Modifier.fillMaxWidth().testTag("scene-dialogue-scroll"),
                                fontFamily = RlFont.Brand, fontWeight = FontWeight.Medium, color = RlColor.Ink,
                                fontSize = if (compact) 18.sp else 21.sp,
                                lineHeight = if (compact) 25.sp else 29.sp)
                            SceneAnswer(state, busy, technical, dispatch, onAction)
                        }
                    }
                }
            }
        }
    }
}

/** Context, the other speaker and the response read top to bottom on one page.
 * Keep the microphone status and all recording controls outside this scroll. */
@Composable
private fun SceneConversation(
    state: SceneResponseUiState, busy: Boolean, technical: Boolean,
    dispatch: (SceneResponseAction) -> Unit, onAction: (SceneResponseAction) -> Unit,
) {
    val task = state.currentTask ?: return
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val small = maxHeight < 180.dp || maxWidth < 355.dp
        val gap = if (small) 5.dp else 9.dp
        Column(
            Modifier.fillMaxSize().testTag("scene-content-scroll-viewport")
                .verticalScroll(scroll).padding(horizontal = 5.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
        ) {
            Column(Modifier.fillMaxWidth().testTag("scene-background-viewport"),
                verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    StudyLabel(if (state.tasks.size > 1) "场景 ${state.taskIndex + 1} / ${state.tasks.size}" else "情境")
                    Text(stringResource(R.string.scene_response_round_total, state.displayRound, state.roundCount),
                        fontSize = 13.sp, lineHeight = 18.sp, fontFamily = EditorialFont.Serif, color = RlColor.TextSecondary)
                }
                task.backgroundEn?.takeIf { it.isNotBlank() }?.let {
                    Text(it, Modifier.fillMaxWidth().testTag("scene-background-scroll"),
                        fontFamily = RlFont.Brand, color = RlColor.TextSecondary,
                        fontSize = if (small) 13.sp else 14.sp, lineHeight = if (small) 17.sp else 19.sp)
                }
                HorizontalDivider(color = RlColor.Border.copy(alpha = .6f))
                val lines = task.contextLines.joinToString("\n") {
                    if (it.speaker.equals("AI", true) && task.contextLines.size == 1) it.textEn
                    else "${it.speaker} · ${it.textEn}"
                }
                Text(lines, Modifier.fillMaxWidth().testTag("scene-dialogue-scroll"),
                    fontFamily = RlFont.Brand, color = RlColor.Ink, fontWeight = FontWeight.Medium,
                    fontSize = if (small) 16.sp else 18.sp, lineHeight = if (small) 21.sp else 24.sp)
                if (!state.isFinalRound && task.targetSentenceEn.isNotBlank()) StudyHint(task.targetSentenceEn)
            }
            SceneAnswer(state, busy, technical, dispatch, onAction)
        }
    }
}

@Composable
private fun SceneAnswer(
    state: SceneResponseUiState, busy: Boolean, technical: Boolean,
    dispatch: (SceneResponseAction) -> Unit, onAction: (SceneResponseAction) -> Unit,
) {
    if (LocalTutor.current == null || state.transcriptReady || state.transcript.isNotBlank()) {
        val reveal = remember { BringIntoViewRequester() }
        StudyTranscript(
            state.transcript,
            if (state.transcriptReady && !busy && !technical) {
                { value -> onAction(SceneResponseAction.TranscriptChanged(value)) }
            } else null,
            Modifier.testTag("scene-transcript").bringIntoViewRequester(reveal),
            textModifier = Modifier.testTag("scene-transcript-scroll"),
        )
        LaunchedEffect(state.transcriptReady) {
            if (state.transcriptReady) {
                withFrameNanos { }
                reveal.bringIntoView()
            }
        }
    }
    SceneFeedback(state, dispatch)
}

@Composable
private fun SceneFeedback(state: SceneResponseUiState, onAction: (SceneResponseAction) -> Unit) {
    val error = when {
        state.saveFailed -> R.string.scene_response_save_failed
        state.progressFailed -> R.string.full_sentence_speaking_progress_failed
        state.needsNewRecording -> R.string.full_sentence_speaking_needs_recording
        !state.technicalRetryBlocked && !state.technicalRetryPending &&
            (state.captureFailed || state.finalDecision == SceneEvaluationDecision.INCONCLUSIVE) -> R.string.scene_response_inconclusive
        else -> null
    }
    if (error == null && state.feedbackZh == null && state.finalDecision != SceneEvaluationDecision.FAIL) return
    val visibility = remember { BringIntoViewRequester() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(visibility),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        state.feedbackZh?.let { Text(it, Modifier.testTag("scene-feedback-scroll"),
            color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 21.sp) }
        if (error != null) Text(stringResource(error), color = RlColor.Error, fontSize = 14.sp, lineHeight = 21.sp)
        if (state.finalDecision == SceneEvaluationDecision.FAIL && !state.saveFailed) {
            LearningAction(stringResource(R.string.full_sentence_speaking_stop),
                { onAction(SceneResponseAction.StopPractisingRequested) }, enabled = !state.submitting)
        }
    }
    LaunchedEffect(state.feedbackZh, error) {
        withFrameNanos { }
        visibility.bringIntoView()
    }
}

@Composable
private fun SceneControls(state: SceneResponseUiState, playing: Boolean, onAction: (SceneResponseAction) -> Unit) {
    val task = state.currentTask
    if (task == null && !state.taskPreparationFailed && !state.progressFailed && !state.saveFailed) return
    val checking = state.submitting || state.transcribing
    val technical = state.technicalRetryBlocked || state.technicalRetryPending
    val mainAction = when {
        state.saveFailed || state.progressFailed -> SceneResponseAction.RetryRequested
        state.technicalRetryPending -> SceneResponseAction.RetryRequested
        state.technicalRetryBlocked -> SceneResponseAction.StartRequested
        task == null || state.captureFailed || state.finalDecision == SceneEvaluationDecision.INCONCLUSIVE || state.finalDecision == SceneEvaluationDecision.FAIL -> SceneResponseAction.RetryRequested
        state.transcriptReady -> SceneResponseAction.ConfirmTranscriptRequested
        state.trainingRoundCompleted -> SceneResponseAction.ContinueRoundRequested
        state.recording -> SceneResponseAction.FinishedRequested
        else -> SceneResponseAction.StartRequested
    }
    val mainLabel = stringResource(when {
        state.saveFailed || state.progressFailed -> R.string.full_sentence_speaking_retry_save
        state.technicalRetryPending -> R.string.read_speak_retry
        state.technicalRetryBlocked -> R.string.full_sentence_speaking_new_recording
        state.transcribing || state.submitting -> R.string.scene_response_checking
        state.taskPreparationFailed -> R.string.scene_response_retry_preparation
        state.transcriptReady -> R.string.scene_response_confirm_transcript
        state.trainingRoundCompleted -> R.string.scene_response_next_round
        state.captureFailed || state.finalDecision == SceneEvaluationDecision.INCONCLUSIVE || state.finalDecision == SceneEvaluationDecision.FAIL -> R.string.read_speak_retry
        state.recording -> R.string.pattern_speaking_response_finished
        else -> R.string.pattern_speaking_start_response
    })
    if (task != null) {
        LearningAction(
            if (playing) "停止播放" else stringResource(R.string.scene_response_play_previous),
            { onAction(SceneResponseAction.AudioToggled) },
            enabled = task.contextLines.isNotEmpty() && !state.recording && !checking && !technical,
        )
        if (state.technicalRetryBlocked) {
            LearningAction(stringResource(R.string.read_speak_retry), {}, enabled = false)
        } else if (!technical && !state.saveFailed && !state.progressFailed &&
            (LocalTutor.current == null || state.transcriptReady || state.trainingRoundCompleted)) {
            LearningAction("重新回应", { onAction(SceneResponseAction.RetryRequested) },
                enabled = !state.loading && !state.recording && !checking)
        }
    }
    if (state.taskPreparationFailed) {
        StudySkipAction()
    } else if (task != null && !state.trainingRoundCompleted && state.finalDecision == null) {
        StudySkipAction(enabled = !state.loading && !state.recording && !checking && !state.progressFailed) {
            onAction(SceneResponseAction.SkipRoundRequested)
        }
    }
    LearningAction(mainLabel, { onAction(mainAction) }, Modifier.testTag("scene-response-main-action"),
        primary = true, enabled = when {
            checking || state.loading -> false
            state.saveFailed || state.progressFailed -> true
            technical -> !state.recording
            task == null -> state.taskPreparationFailed
            state.transcriptReady -> state.transcript.isNotBlank()
            state.trainingRoundCompleted -> true
            state.captureFailed || state.finalDecision == SceneEvaluationDecision.INCONCLUSIVE ||
                state.finalDecision == SceneEvaluationDecision.FAIL -> true
            else -> state.finalDecision == null
        })
}

@Composable
internal fun PracticePreparationStatus(label: String) {
    Row(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(18.dp).testTag("practice-preparation-spinner"),
            color = Color(0xFF435F77), strokeWidth = 2.dp)
        Text(label, color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif,
            fontSize = 16.sp, lineHeight = 23.sp)
    }
}

@Composable
internal fun PracticeRecordingStatus(recording: Boolean, scene: Boolean = false) {
    val modifier = if (scene) Modifier.testTag("scene-response-recording-status") else Modifier
    Row(modifier.fillMaxWidth().heightIn(min = 26.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        if (recording) {
            Icon(Icons.Outlined.Mic, null, Modifier.size(18.dp), tint = RlColor.Recording)
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp).then(if (scene) Modifier.testTag("scene-response-checking-spinner") else Modifier),
                color = RlColor.Secondary,
                strokeWidth = 2.dp,
            )
        }
        Text(stringResource(if (recording) R.string.scene_response_listening else R.string.scene_response_checking),
            color = if (recording) RlColor.Recording else RlColor.Secondary, fontFamily = EditorialFont.Serif,
            fontSize = 14.sp, lineHeight = 20.sp)
    }
}

internal fun SceneResponseUiState.tutorHint(playing: Boolean = false): ExerciseHint = when {
    recording -> listeningHint("说完点「回应完毕」。")
    playing -> listeningHint("听听对方最后说了什么。")
    transcribing -> waitingHint("正在转写刚才的录音。")
    loading -> waitingHint("正在准备对话。")
    submitting -> waitingHint("稍等一下。")
    saveFailed || progressFailed -> encouragement("进度没能同步，点「重试保存」。")
    taskPreparationFailed -> encouragement("场景没准备好，点「重试生成」。")
    technicalRetryPending -> encouragement("录音还在，点重试继续检查。")
    technicalRetryBlocked || needsNewRecording -> encouragement("这段录音没法用，请重新录一遍。")
    completed || finalDecision == SceneEvaluationDecision.PASS -> waitingHint("正在切换练习。")
    finalDecision == SceneEvaluationDecision.INCONCLUSIVE || captureFailed -> encouragement("这次没法判断，点重试。")
    finalDecision == SceneEvaluationDecision.FAIL -> encouragement("看看反馈，换个说法再试试。")
    currentTask == null -> waitingHint("正在准备对话。")
    transcriptReady && transcript.isBlank() -> ExerciseHint("先补全转写，再提交。")
    transcriptReady -> ExerciseHint("核对一下刚才说的话，再提交。")
    trainingRoundCompleted -> encouragement("看看反馈，再来下一轮。")
    isFinalRound -> ExerciseHint("这次，自己试着接一句。", TutorPose.Encourage)
    else -> ExerciseHint("轮到你了，用英文接一句。", TutorPose.Rest)
}
