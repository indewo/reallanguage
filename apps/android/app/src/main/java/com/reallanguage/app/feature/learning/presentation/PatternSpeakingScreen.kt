package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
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
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.feature.learning.domain.LockedSpeakingPattern
import com.reallanguage.app.feature.learning.domain.PatternPracticeExample

@Composable
fun PatternSpeakingScreen(state: PatternSpeakingUiState, onAction: (PatternSpeakingAction) -> Unit) {
    PatternSpeakingScreen(state, onAction, targetAssessment = {})
}

@Composable
fun PatternSpeakingScreen(
    state: PatternSpeakingUiState,
    onAction: (PatternSpeakingAction) -> Unit,
    onAdvanceRetry: (() -> Unit)? = null,
    onContinueCompleted: (() -> Unit)? = null,
    playing: Boolean = false,
    targetAssessment: @Composable (LockedSpeakingPattern) -> Unit,
) {
    val current = state.currentResponseExample
    // Busy and retry updates keep the current reading position. A different prompt starts at the top.
    val scroll = key(state.currentFocusSentenceId, state.currentPattern?.patternId, state.stage,
        if (state.stage == PatternSpeakingStage.RESPONDING) current?.exampleId else null) {
        rememberScrollState()
    }
    PatternNotebookFrame(
        state, scroll,
        onBack = { onAction(PatternSpeakingAction.BackRequested) },
        targetAssessment = targetAssessment,
        footer = {
            if (onAdvanceRetry != null) {
                LearningAction("重试进入下一步", onAdvanceRetry, primary = true)
            } else if (onContinueCompleted != null) {
                LearningAction("继续", onContinueCompleted, primary = true)
            } else {
                PatternNotebookControls(state, onAction, current != null, playing)
            }
        },
    ) {
        Column(Modifier.fillMaxWidth().testTag("pattern-speaking-workspace"),
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            if (onAdvanceRetry != null) {
                Text("暂时无法进入下一步", color = RlColor.Error)
            } else if (state.progressFailed) {
                Text(stringResource(R.string.full_sentence_speaking_progress_failed), color = RlColor.Error)
            }
            when (state.stage) {
                PatternSpeakingStage.LOADING -> if (state.failureMessageVisible) {
                    Text(stringResource(R.string.pattern_speaking_loading_failed), color = RlColor.Error)
                } else if (!state.progressFailed && onAdvanceRetry == null) {
                    PracticePreparationStatus(stringResource(R.string.pattern_speaking_loading))
                }
                PatternSpeakingStage.READING -> {
                    if (!state.recording && !state.submitting) {
                        Text(stringResource(R.string.pattern_speaking_read_instruction), color = RlColor.TextSecondary,
                            fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                    state.examples.forEachIndexed { index, example ->
                        key(example.exampleId) {
                            if (index > 0) HorizontalDivider(color = RlColor.Divider)
                            Column(Modifier.fillMaxWidth().testTag("pattern-reading-example-${example.exampleId}"),
                                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                PatternExample(example)
                                PatternReadAction(state, example.exampleId, onAction)
                                if (state.failureMessageVisible && (state.feedbackExampleId == example.exampleId ||
                                        state.feedbackExampleId == null && index == 0)) PatternError(state)
                            }
                        }
                    }
                }
                PatternSpeakingStage.RESPONDING -> current?.let { example ->
                    val canRespond = !state.submitting && !state.recording && !state.technicalRetryPending && !state.technicalRetryBlocked
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        IconButton(onClick = { onAction(PatternSpeakingAction.PronounceRequested) },
                            enabled = canRespond, modifier = Modifier.size(44.dp)) {
                            Icon(if (playing) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                                if (playing) "停止播放" else "播放示范", tint = Color(0xFF435F77))
                        }
                        PatternExample(example, Modifier.weight(1f))
                    }
                    StudyTranscript(
                        state.transcript,
                        if (canRespond && !state.currentResponseCompleted) {
                            { value -> onAction(PatternSpeakingAction.TranscriptChanged(value)) }
                        } else null,
                        Modifier.testTag("pattern-transcript"),
                    )
                    if (state.currentResponseCompleted) state.feedbackZh?.let { feedback ->
                        val visibility = remember { BringIntoViewRequester() }
                        Text(feedback, Modifier.fillMaxWidth().testTag("pattern-response-feedback").bringIntoViewRequester(visibility),
                            color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 20.sp)
                        LaunchedEffect(feedback) {
                            withFrameNanos { }
                            visibility.bringIntoView()
                        }
                    }
                    if (state.failureMessageVisible) PatternError(state)
                    if (canRespond && state.repeatRecommended) {
                        LearningAction(stringResource(R.string.pattern_speaking_read_again),
                            { onAction(PatternSpeakingAction.RetryResponseRequested) })
                    }
                }
                PatternSpeakingStage.UNAVAILABLE -> Text(
                    stringResource(R.string.pattern_speaking_unavailable), color = RlColor.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun PatternExample(example: PatternPracticeExample, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(example.targetResponseEn, fontFamily = RlFont.Brand, fontWeight = FontWeight.Medium,
            color = RlColor.Ink, fontSize = 20.sp, lineHeight = 27.sp)
        Text(example.targetResponseZh, fontFamily = EditorialFont.Serif, color = RlColor.TextSecondary,
            fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun PatternError(state: PatternSpeakingUiState) {
    val visibility = remember { BringIntoViewRequester() }
    val error = when {
        state.technicalRetryPending -> R.string.learning_audio_retry_pending
        state.technicalRetryBlocked -> R.string.full_sentence_speaking_retry_blocked
        else -> R.string.pattern_speaking_capture_failed
    }
    Text(stringResource(error), Modifier.bringIntoViewRequester(visibility), color = RlColor.Error)
    LaunchedEffect(error) {
        withFrameNanos { }
        visibility.bringIntoView()
    }
}

@Composable
private fun PatternReadAction(state: PatternSpeakingUiState, id: String, onAction: (PatternSpeakingAction) -> Unit) {
    val completed = id in state.completedReadingExampleIds
    val recording = state.recording && state.readingExampleId == id
    SheetAction(
        text = stringResource(when {
            state.technicalRetryPending && state.feedbackExampleId == id -> R.string.read_speak_retry
            state.technicalRetryBlocked && state.feedbackExampleId == id -> R.string.full_sentence_speaking_new_recording
            recording -> R.string.pattern_speaking_response_finished
            completed -> R.string.pattern_speaking_read_complete
            else -> R.string.pattern_speaking_read_once
        }),
        onClick = {
            onAction(if (recording) PatternSpeakingAction.ReadingFinished(id) else PatternSpeakingAction.StartReadingRequested(id))
        },
        enabled = !state.submitting && !completed && (!state.technicalRetryPending || state.feedbackExampleId == id) &&
            (!state.recording || recording),
        primary = !completed,
        modifier = Modifier.width(128.dp),
    )
}

@Composable
private fun PatternNotebookControls(
    state: PatternSpeakingUiState,
    onAction: (PatternSpeakingAction) -> Unit,
    hasExample: Boolean,
    playing: Boolean,
) {
    if (state.stage == PatternSpeakingStage.LOADING && !state.failureMessageVisible && !state.progressFailed) return
    if (hasExample) {
        LearningAction(if (playing) "停止播放" else stringResource(R.string.learning_pronounce),
            { onAction(PatternSpeakingAction.AudioToggled) },
            enabled = !state.recording && !state.submitting && !state.technicalRetryPending && !state.technicalRetryBlocked)
    }
    if (state.stage == PatternSpeakingStage.LOADING && state.failureMessageVisible &&
        !state.submitting && !state.progressFailed && !state.completed) {
        StudySkipAction { onAction(PatternSpeakingAction.ContinueWithoutPatternRequested) }
    }
    val skip = when {
        state.stage == PatternSpeakingStage.READING && state.completedReadingExampleIds.size < state.examples.size ->
            PatternSpeakingAction.SkipReadingRequested
        state.stage == PatternSpeakingStage.RESPONDING && !state.currentResponseCompleted ->
            PatternSpeakingAction.SkipSceneRequested
        else -> null
    }
    if (skip != null) StudySkipAction(enabled = !state.recording && !state.submitting && !state.progressFailed) {
        onAction(skip)
    }
    val label = if (state.progressFailed) "重试保存" else when (state.stage) {
        PatternSpeakingStage.LOADING -> "重试生成"
        PatternSpeakingStage.READING -> "开始具体回应"
        PatternSpeakingStage.UNAVAILABLE -> stringResource(R.string.pattern_speaking_continue_writing)
        PatternSpeakingStage.RESPONDING -> when {
            state.technicalRetryPending -> "重试"
            state.technicalRetryBlocked -> stringResource(R.string.full_sentence_speaking_new_recording)
            state.currentResponseCompleted -> if (state.responseIndex == state.examples.lastIndex) "继续" else "下一场景"
            state.recording -> "回应完毕"
            state.failureMessageVisible -> "重新回应"
            else -> "开始回应"
        }
    }
    LearningAction(label, {
        onAction(if (state.progressFailed) PatternSpeakingAction.RetryProgressRequested else when (state.stage) {
            PatternSpeakingStage.LOADING -> PatternSpeakingAction.RetryLoadingRequested
            PatternSpeakingStage.READING -> PatternSpeakingAction.StartResponsesRequested
            PatternSpeakingStage.UNAVAILABLE -> PatternSpeakingAction.ContinueWithoutPatternRequested
            PatternSpeakingStage.RESPONDING -> when {
                state.technicalRetryPending -> PatternSpeakingAction.RetryResponseRequested
                state.currentResponseCompleted -> PatternSpeakingAction.NextSceneRequested
                state.recording -> PatternSpeakingAction.FinishResponseRequested
                else -> PatternSpeakingAction.StartResponseRequested
            }
        })
    }, primary = true,
        enabled = !state.submitting && (state.progressFailed || !state.completed && when (state.stage) {
        PatternSpeakingStage.LOADING -> state.failureMessageVisible
        PatternSpeakingStage.READING -> state.examples.isNotEmpty() && state.completedReadingExampleIds.size == state.examples.size
        PatternSpeakingStage.RESPONDING -> state.currentResponseCompleted || hasExample
        PatternSpeakingStage.UNAVAILABLE -> true
    }))
}
