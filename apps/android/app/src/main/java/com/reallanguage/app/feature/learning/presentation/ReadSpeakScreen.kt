package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor

@Composable
fun ReadSpeakScreen(
    state: ReadSpeakUiState,
    onAction: (ReadSpeakAction) -> Unit,
) {
    val title = stringResource(R.string.read_speak_title)
    ExerciseTutor(state.tutorHint())
    val sentence = state.chapter.sentences.first { it.sentenceId == state.currentFocusSentenceId }
    StudySheet(
        title = title,
        onBack = { onAction(ReadSpeakAction.BackRequested) },
        footer = { ReadSpeakControls(state, onAction) },
    ) {
        FamiliarIllustratedContent(
            chapter = state.chapter, focusId = sentence.sentenceId,
            illustration = { modifier ->
                StudyIllustration(
                    R.drawable.rl_practice_mic, title, modifier.testTag("read-speak-illustration"),
                    count = "${state.readingRound} / ${state.requiredReadingCount}",
                )
            },
        ) {
            val compact = maxHeight < 175.dp || state.captureFailed || state.progressFailed
            val gap = if (compact) 5.dp else 13.dp
            key(sentence.sentenceId, state.readingRound) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
                ) {
                    Column(
                        Modifier.fillMaxWidth().testTag("learning-focus-${sentence.sentenceId}"),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        ReadSpeakWordTrack(
                            sentence = sentence,
                            listening = state.listening,
                            highlightedWordCount = state.highlightedWordCount,
                            modifier = Modifier.fillMaxWidth().testTag("learning-english-${sentence.sentenceId}"),
                            onAction = onAction,
                        )
                        Text(
                            sentence.textZh, Modifier.testTag("learning-chinese-${sentence.sentenceId}"),
                            color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif,
                            fontSize = if (compact) 16.sp else 18.sp, lineHeight = if (compact) 22.sp else 27.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    HorizontalDivider(color = FamiliarRule)
                    ReadSpeakStatus(state)
                }
            }
        }
    }
}

@Composable
private fun ReadSpeakStatus(state: ReadSpeakUiState) {
    val status = stringResource(
        when {
            state.submitting -> R.string.read_speak_processing
            state.microphoneDenied -> R.string.read_speak_microphone_denied
            state.pendingFeedbackRetry -> R.string.learning_audio_retry_pending
            state.completed -> R.string.pattern_speaking_read_complete
            state.feedbackRetryBlocked -> R.string.full_sentence_speaking_retry_blocked
            state.recognitionUncertain -> R.string.read_speak_recognition_uncertain
            state.captureFailed && state.feedbackZh != null -> R.string.read_speak_incomplete
            state.captureFailed -> R.string.read_speak_failed
            state.listening -> R.string.read_speak_listening
            state.feedbackZh != null -> R.string.read_speak_incomplete
            else -> R.string.read_speak_ready
        },
    )
    val color = when {
        state.captureFailed -> RlColor.Error
        state.listening -> Color(0xFFAC5037)
        state.completed -> Color(0xFF50664A)
        else -> Color(0xFF435F77)
    }
    Column(Modifier.fillMaxWidth().testTag("read_speak_status"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.audioFailed) Text(stringResource(R.string.learning_audio_failed), color = RlColor.Error)
        if (state.progressFailed) Text(stringResource(R.string.full_sentence_speaking_progress_failed), color = RlColor.Error)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.listening) {
                Canvas(Modifier.size(18.dp)) {
                    drawCircle(color.copy(alpha = .14f))
                    drawCircle(color, radius = 5.dp.toPx())
                }
            } else {
                Icon(if (state.completed) Icons.Outlined.CheckCircle else Icons.Outlined.Mic, null,
                    modifier = Modifier.size(18.dp), tint = color)
            }
            Text(status, color = color, fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 22.sp,
                fontWeight = FontWeight.Medium)
        }
        if (state.recognitionUncertain && state.recognizedText != null) {
            Text(stringResource(R.string.read_speak_recognized_text, state.recognizedText), color = RlColor.Ink,
                fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun ReadSpeakControls(state: ReadSpeakUiState, onAction: (ReadSpeakAction) -> Unit) {
    LearningAction(
        text = stringResource(if (state.audioPlaying) R.string.learning_mute else R.string.read_speak_play),
        onClick = { onAction(ReadSpeakAction.PlayToggled) },
        enabled = !state.submitting && !state.listening,
    )
    if (!state.completed) StudySkipAction(enabled = !state.submitting && !state.listening)
    if (state.listening) {
        LearningAction(
            text = stringResource(R.string.read_speak_manual_finished),
            enabled = !state.submitting,
            onClick = { onAction(ReadSpeakAction.ManualFinished) },
            modifier = Modifier.testTag("read_speak_manual_finished"),
            primary = true,
        )
    } else if (state.captureFailed) {
        if (state.canConfirmRecording) LearningAction(
            text = stringResource(if (state.recognitionUncertain) R.string.read_speak_confirm_finished else R.string.read_speak_manual_finished),
            onClick = { onAction(ReadSpeakAction.ManualFinished) },
            enabled = !state.submitting,
            modifier = Modifier.testTag("read_speak_manual_finished"),
        )
        LearningAction(
            text = stringResource(if (state.feedbackRetryBlocked) R.string.full_sentence_speaking_new_recording else R.string.read_speak_retry),
            enabled = !state.submitting,
            onClick = { onAction(if (state.feedbackRetryBlocked) ReadSpeakAction.StartRequested else ReadSpeakAction.RetryRequested) },
            primary = true,
        )
    } else if (state.completed) {
        LearningAction(
            text = if (state.progressFailed) stringResource(R.string.full_sentence_speaking_retry_save)
                else if (state.readingRound < state.requiredReadingCount) stringResource(R.string.read_speak_next_round)
                else LocalStudyNextLabel.current ?: stringResource(R.string.read_speak_continue),
            enabled = !state.submitting,
            onClick = { onAction(ReadSpeakAction.ContinueRequested) },
            primary = true,
        )
    } else {
        LearningAction(
            text = stringResource(R.string.read_speak_manual_finished),
            enabled = false,
            onClick = {},
            modifier = Modifier.testTag("read_speak_manual_finished"),
            primary = true,
        )
    }
}

internal fun ReadSpeakUiState.tutorHint(): ExerciseHint = when {
    listening -> listeningHint("读到句尾，再点「录完了」。")
    submitting -> waitingHint("稍等一下。")
    audioPlaying -> listeningHint("听一听，留意句尾的读音。")
    progressFailed -> encouragement("进度没能同步，请再试一次。")
    completed && readingRound < requiredReadingCount -> encouragement("这一遍结束了，点「再读一遍」。")
    completed -> praise("读完了，接着往下练吧！")
    microphoneDenied -> encouragement("先允许使用麦克风，再来朗读。")
    pendingFeedbackRetry -> encouragement("点重试，继续处理刚才的录音。")
    feedbackRetryBlocked -> encouragement("这段录音没法用，请重新录一遍。")
    recognitionUncertain && !recognizedText.isNullOrBlank() -> ExerciseHint("先核对识别结果，再确认是否读完。")
    recognitionUncertain -> encouragement("这次没听清，可以再读一次。")
    captureFailed && feedbackZh != null -> encouragement("再读一次，最后几个词放慢点。")
    captureFailed -> encouragement("这次没录好，点重试再读一遍。")
    audioFailed -> encouragement("示范没播出来，也可以直接指读。")
    else -> ExerciseHint("沿着英文，边滑边读。", TutorPose.Listen)
}
