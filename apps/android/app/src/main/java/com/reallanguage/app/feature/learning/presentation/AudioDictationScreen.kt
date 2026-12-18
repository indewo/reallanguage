package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor

@Composable
fun AudioDictationScreen(
    state: AudioDictationUiState,
    onAction: (AudioDictationAction) -> Unit,
) {
    val sentence = state.chapter.sentences.first { it.sentenceId == state.currentFocusSentenceId }
    ExerciseTutor(state.tutorHint())
    StudySheet(
        title = stringResource(R.string.audio_dictation_title),
        onBack = { onAction(AudioDictationAction.BackRequested) },
        footer = {
            LearningAction(
                text = if (state.audioFailed) "重新生成发音\n（重新计费）"
                    else stringResource(if (state.audioLooping) R.string.learning_mute else R.string.learning_pronounce),
                onClick = {
                    onAction(if (state.audioFailed) AudioDictationAction.RegenerateAudioRequested else AudioDictationAction.AudioToggled)
                },
                enabled = !state.submitting,
            )
            LearningAction(
                text = if (state.hintExpanded) "收起提示" else stringResource(R.string.audio_dictation_hint),
                onClick = { onAction(AudioDictationAction.HintToggled) },
                enabled = !state.submitting,
            )
            if (!state.correct) StudySkipAction(enabled = !state.submitting)
            LearningAction(
                text = stringResource(if (state.correct) R.string.audio_dictation_continue else R.string.audio_dictation_submit),
                enabled = !state.submitting, primary = true,
                onClick = { onAction(if (state.correct) AudioDictationAction.ContinueRequested else AudioDictationAction.SubmitRequested) },
            )
        },
    ) {
        FamiliarIllustratedContent(
            chapter = state.chapter, focusId = sentence.sentenceId,
            illustration = { modifier ->
                StudyIllustration(
                    R.drawable.rl_v73_learning_cassette,
                    if (state.audioLooping) "慢速播放中 · 共 ${state.playbackCount} 遍" else "播放已停止",
                    modifier,
                    imageModifier = Modifier.testTag("learning-english-${sentence.sentenceId}").clickable(
                        enabled = !state.submitting,
                        onClickLabel = if (state.audioLooping) "停止播放" else "点击播放，听写当前句",
                    ) { onAction(AudioDictationAction.AudioToggled) },
                    labelModifier = Modifier.testTag("audio-dictation-loop-status"),
                )
            },
        ) {
            val feedback = when {
                state.saveFailed -> R.string.audio_dictation_save_failed
                state.emptySubmission -> R.string.audio_dictation_empty
                state.correct -> R.string.audio_dictation_correct
                state.incorrect -> R.string.audio_dictation_incorrect
                else -> null
            }
            val compact = state.hintExpanded || maxHeight < 172.dp
            val titleSize = if (maxWidth < 360.dp) 18.sp else 21.sp
            val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val scroll = rememberScrollState()
            LaunchedEffect(feedback, state.audioFailed) {
                if (feedback != null || state.audioFailed) scroll.scrollTo(scroll.maxValue)
            }
            Column(
                Modifier.fillMaxSize().testTag("audio-dictation-input-panel")
                    .then(if (keyboardVisible) Modifier.testTag("learning-keyboard-context") else Modifier)
                    .verticalScroll(scroll).testTag("learning-focus-${sentence.sentenceId}"),
                verticalArrangement = Arrangement.spacedBy(
                    if (state.hintExpanded && feedback != null) 4.dp else 8.dp, Alignment.CenterVertically,
                ),
            ) {
                Text(
                    sentence.textZh, Modifier.fillMaxWidth().testTag("learning-chinese-${sentence.sentenceId}"),
                    fontFamily = EditorialFont.Serif, color = RlColor.Ink, fontWeight = FontWeight.Bold,
                    fontSize = titleSize, lineHeight = 30.sp,
                )
                Text(
                    "请连续输入完整英文，大小写差异不算错。",
                    color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif,
                    fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium,
                )
                if (state.hintExpanded) {
                    StudyHint(
                        if (state.lockedHintItems.isEmpty()) "本句暂无提示。"
                        else "本句已选学习内容 · " + state.lockedHintItems.joinToString(" · "),
                        Modifier.testTag("audio-dictation-hint-panel"),
                    )
                }
                val punctuation = sentence.textEn.trimEnd().lastOrNull()?.takeIf { !it.isLetterOrDigit() }
                StudyAnswerField(
                    value = state.input, onValueChange = { onAction(AudioDictationAction.InputChanged(it)) },
                    enabled = !state.submitting && !state.correct, compact = compact,
                    suffix = punctuation?.takeUnless { state.input.trimEnd().lastOrNull() == it }?.toString().orEmpty(),
                    modifier = Modifier.testTag("audio-dictation-answer"),
                    suffixModifier = Modifier.testTag("audio-dictation-punctuation"),
                )
                if (state.audioFailed) {
                    Text(stringResource(R.string.dictation_audio_failed), color = RlColor.Error,
                        fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 21.sp)
                }
                if (feedback != null) {
                    Text(stringResource(feedback), fontFamily = EditorialFont.Serif, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, lineHeight = 21.sp,
                        color = if (feedback == R.string.audio_dictation_correct) Color(0xFF50664A) else RlColor.Error)
                }
            }
        }
    }
}

internal fun AudioDictationUiState.tutorHint(): ExerciseHint = when {
    submitting -> waitingHint("正在处理听写进度。")
    audioLooping -> listeningHint("边听边写，先记下听清的词。")
    saveFailed -> encouragement("进度没能同步，请再提交一次。")
    correct -> praise("整句都写对了！")
    incorrect -> encouragement("和原句有点出入，接下来核对一下。")
    emptySubmission -> ExerciseHint("先输入听到的英文，再提交。")
    audioFailed -> encouragement("发音没播出来，可以先看中文。")
    hintExpanded && lockedHintItems.isNotEmpty() -> ExerciseHint("对照提示，补上没听清的地方。")
    input.isNotBlank() -> ExerciseHint("检查一下拼写，再提交。")
    else -> ExerciseHint("写下听到的整句，没听清可以重放。")
}
