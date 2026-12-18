package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.feature.learning.domain.FinalWritingBatchResult

@Composable
fun CompleteWritingScreen(
    state: CompleteWritingUiState,
    onAction: (CompleteWritingAction) -> Unit,
) {
    val finalBatch = state.phase == CompleteWritingPhase.FINAL_BATCH
    val sentences = if (finalBatch) state.focusSentences else listOfNotNull(state.currentSentence)
    val focusManager = LocalFocusManager.current
    key(state.chapter.chapterId, state.phase, state.sentenceIndex) {
        var activeIndex by rememberSaveable { mutableStateOf(0) }
        // Visibility is local. A collapsed answer or an audio-only hint still counts as help.
        var expanded by rememberSaveable { mutableStateOf(false) }
        val showAnswer = expanded && state.helpUsed
        ExerciseTutor(state.tutorHint(showAnswer))
        val label = when {
            finalBatch -> "连续书写"
            showAnswer -> "提示已查看"
            else -> "英文已隐藏"
        }
        StudySheet(
            title = stringResource(R.string.complete_writing_title),
            onBack = { onAction(CompleteWritingAction.BackRequested) },
            backEnabled = !state.saving,
            footer = {
                CompleteWritingActions(state, sentences.getOrNull(activeIndex)?.sentenceId, showAnswer,
                    onToggleAnswer = {
                        expanded = !showAnswer
                        if (expanded && !state.helpUsed) onAction(CompleteWritingAction.HelpRequested)
                    },
                    onAction = { action ->
                        focusManager.clearFocus()
                        if (action == CompleteWritingAction.RetryCurrentRequested) expanded = false
                        onAction(action)
                    })
            },
        ) {
            FamiliarIllustratedContent(
                illustration = { modifier ->
                    StudyIllustration(
                        R.drawable.rl_practice_write, label, modifier.testTag("complete-writing-illustration"),
                        count = if (finalBatch) "${activeIndex + 1} / ${sentences.size}" else null,
                        imageModifier = Modifier.testTag("complete-writing-notebook"),
                    )
                },
                chapter = if (finalBatch) null else state.chapter,
                focusId = state.currentFocusSentenceId,
            ) {
                val compact = maxHeight < 175.dp || showAnswer || state.attemptFinished || state.finalResult != null
                val gap = if (compact) 5.dp else 10.dp
                val audioWidthLimit = maxWidth * .35f
                Column(
                    modifier = Modifier.fillMaxSize().testTag("complete-writing-scroll-content")
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Column(Modifier.fillMaxWidth().testTag("complete-writing-workspace"),
                        verticalArrangement = Arrangement.spacedBy(gap)) {
                        sentences.forEachIndexed { index, sentence ->
                            val id = sentence.sentenceId
                            key(id) {
                                if (index > 0) HorizontalDivider(color = FamiliarRule)
                                Column(Modifier.fillMaxWidth().testTag("learning-focus-$id"),
                                    verticalArrangement = Arrangement.spacedBy(gap)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(sentence.textZh, Modifier.weight(1f).testTag("learning-chinese-$id"),
                                            color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold,
                                            fontSize = if (sentences.size > 1) 18.sp else 21.sp,
                                            lineHeight = if (sentences.size > 1) 25.sp else 31.sp)
                                        if (sentences.size > 1 && state.finalResult == null) {
                                            val playing = state.audioPlaying && state.audioSentenceId == id
                                            SheetAction(if (playing) "停止播放" else "发音", {
                                                activeIndex = index
                                                onAction(if (playing) CompleteWritingAction.AudioToggled
                                                    else CompleteWritingAction.FinalAudioRequested(id))
                                            }, modifier = Modifier.widthIn(max = audioWidthLimit).testTag("complete-writing-audio-$id"),
                                                enabled = !state.saving, primary = false)
                                        }
                                    }
                                    if (index == 0) {
                                        Text(when {
                                            state.helpUsed -> stringResource(R.string.complete_writing_supported_only)
                                            finalBatch -> "根据中文连续写出全部重点句。英文已隐藏。"
                                            state.phase == CompleteWritingPhase.AUDIBLE_SINGLE -> stringResource(R.string.complete_writing_audible)
                                            else -> stringResource(R.string.complete_writing_silent)
                                        }, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp, lineHeight = 21.sp, color = RlColor.TextSecondary)
                                    }
                                    if (showAnswer) StudyHint(sentence.textEn, Modifier.testTag("learning-english-$id"))
                                    StudyAnswerField(
                                        value = if (finalBatch) state.finalInputs[id].orEmpty() else state.input,
                                        onValueChange = {
                                            onAction(if (finalBatch) CompleteWritingAction.FinalInputChanged(id, it)
                                                else CompleteWritingAction.InputChanged(it))
                                        },
                                        modifier = Modifier.onFocusChanged { if (it.isFocused) activeIndex = index }
                                            .testTag(if (finalBatch) "complete-writing-input-$id" else "complete-writing-input-single"),
                                        enabled = !state.saving && !state.attemptFinished && state.finalResult == null,
                                        compact = compact,
                                    )
                                }
                            }
                        }
                        CompleteWritingStatus(state, onAction)
                        if (finalBatch) {
                            state.chapter.sentences.filterNot { it.isFocus }.forEach { context ->
                                Text(context.textEn, Modifier.testTag("learning-english-${context.sentenceId}"),
                                    color = RlColor.TextSecondary, fontFamily = RlFont.Brand, fontSize = 14.sp, lineHeight = 19.sp)
                                Text(context.textZh, Modifier.testTag("learning-chinese-${context.sentenceId}"),
                                    color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompleteWritingActions(
    state: CompleteWritingUiState,
    activeId: String?,
    showAnswer: Boolean,
    onToggleAnswer: () -> Unit,
    onAction: (CompleteWritingAction) -> Unit,
) {
    val finalBatch = state.phase == CompleteWritingPhase.FINAL_BATCH
    if (state.finalResult == null) {
        if (!finalBatch || state.focusSentences.size == 1) {
            LearningAction(
                if (state.audioPlaying) "停止播放" else stringResource(R.string.learning_pronounce),
                {
                    onAction(if (finalBatch && !state.audioPlaying && activeId != null) CompleteWritingAction.FinalAudioRequested(activeId)
                        else CompleteWritingAction.AudioToggled)
                },
                Modifier.testTag("complete-writing-audio"),
                enabled = !state.saving,
            )
        }
        if (state.phase != CompleteWritingPhase.AUDIBLE_SINGLE) {
            LearningAction(if (showAnswer) "收起原句" else stringResource(R.string.complete_writing_view),
                onToggleAnswer, enabled = !state.saving)
        }
        if (state.attemptFinished) {
            LearningAction(stringResource(R.string.complete_writing_retry),
                { onAction(CompleteWritingAction.RetryCurrentRequested) }, enabled = !state.saving)
        } else {
            StudySkipAction(enabled = !state.saving, onSkip = if (finalBatch) null else {
                { onAction(CompleteWritingAction.SkipSingleRequested) }
            })
        }
    }
    val label = when {
        state.finalResult != null -> LocalStudyNextLabel.current ?: stringResource(R.string.complete_writing_continue)
        state.attemptFinished -> stringResource(R.string.complete_writing_next)
        else -> stringResource(R.string.audio_dictation_submit)
    }
    LearningAction(label, {
        onAction(when {
            state.finalResult != null -> CompleteWritingAction.ContinueRequested
            state.attemptFinished -> CompleteWritingAction.NextRequested
            else -> CompleteWritingAction.SubmitRequested
        })
    }, enabled = !state.saving, primary = true)
}

@Composable
private fun CompleteWritingStatus(state: CompleteWritingUiState, onAction: (CompleteWritingAction) -> Unit) {
    val error = when {
        state.evaluationUnavailable -> R.string.complete_writing_evaluation_unavailable
        state.saveFailed -> R.string.complete_writing_save_failed
        state.emptySubmission -> R.string.complete_writing_empty
        else -> null
    }
    val result = when {
        state.saving -> R.string.complete_writing_saving
        state.currentAttemptCorrect == true -> R.string.complete_writing_correct
        state.currentAttemptCorrect == false -> R.string.complete_writing_needs_work
        state.finalResult is FinalWritingBatchResult.Valid -> R.string.complete_writing_final_recorded
        state.finalResult == FinalWritingBatchResult.SupportedLearningOnly -> R.string.complete_writing_final_supported
        else -> null
    }
    if (error == null && result == null && !state.audioFailed) return
    val reveal = remember { BringIntoViewRequester() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(reveal).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.audioFailed) {
            Text(stringResource(R.string.learning_audio_failed), color = RlColor.Error, fontSize = 14.sp, lineHeight = 20.sp)
            LearningAction("重新生成发音（重新计费）", { onAction(CompleteWritingAction.RegenerateAudioRequested) },
                enabled = !state.saving && state.finalResult == null)
        }
        if (error != null) Text(stringResource(error), color = RlColor.Error, fontSize = 14.sp, lineHeight = 21.sp)
        if (result != null) Text(stringResource(result), fontFamily = EditorialFont.Serif,
            fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 21.sp,
            color = if (state.currentAttemptCorrect == false) RlColor.Error else Color(0xFF50664A))
    }
    LaunchedEffect(error, result, state.audioFailed) {
        withFrameNanos { }
        reveal.bringIntoView()
    }
}

internal fun CompleteWritingUiState.tutorHint(showAnswer: Boolean = false): ExerciseHint = when {
    saving -> waitingHint("正在同步书写进度。")
    audioPlaying -> listeningHint("仔细听，留意每个词的顺序。")
    evaluationUnavailable -> encouragement("这次没法判断，检查一下再提交。")
    saveFailed -> encouragement("进度没能同步，请再试一次。")
    emptySubmission -> ExerciseHint("还有空着的地方，写完整再提交。")
    finalResult == FinalWritingBatchResult.SupportedLearningOnly -> ExerciseHint("这轮用过提示，可以继续了。")
    finalResult is FinalWritingBatchResult.Valid -> encouragement("这轮写完了，继续往下练吧！")
    currentAttemptCorrect == true -> praise("这句写对了，真棒！")
    currentAttemptCorrect == false -> encouragement("看看有没有漏词，可以再写一次。")
    showAnswer -> ExerciseHint("看清楚后，收起原句试着写。")
    audioFailed -> encouragement("发音没播出来，试着看中文写。")
    phase == CompleteWritingPhase.FINAL_BATCH -> ExerciseHint("看中文写出每句英文，再一起提交。")
    phase == CompleteWritingPhase.SILENT_SINGLE -> ExerciseHint("这遍看中文，试着凭记忆写。")
    else -> ExerciseHint("把听到的整句写下来。")
}
