package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialBackAction
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.EditorialPageHeader
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlAlertDialog
import com.reallanguage.app.core.designsystem.RlKeyboardAwareBasicTextField
import com.reallanguage.app.core.designsystem.RlShape
import com.reallanguage.app.feature.learning.domain.SpeakingEvaluationDecision
import com.reallanguage.app.feature.learning.domain.SpeakingTrainingMode
import com.reallanguage.app.feature.learning.domain.ReadingFeedbackAspect
import com.reallanguage.app.feature.learning.domain.ReadingFeedbackDetail
import com.reallanguage.app.feature.learning.domain.ReadingFeedbackEvidence
import com.reallanguage.app.feature.learning.domain.normalizedEnglishTypography
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

private val TranslationInk = Color(0xFF425F72)
private val RetellRust = Color(0xFFAC5037)

private val FullSentenceSpeakingUiState.editingTranscript get() =
    isIndependentRetelling && transcriptReadyForConfirmation && finalDecision == null &&
        !practiceCompared && !evaluationReceived && !technicalRetryPending && !technicalRetryBlocked

@Composable
fun FullSentenceSpeakingScreen(
    state: FullSentenceSpeakingUiState,
    onAction: (FullSentenceSpeakingAction) -> Unit,
) {
    val sentence = state.chapter.sentences.first { it.sentenceId == state.currentFocusSentenceId }
    val english = sentence.textEn.normalizedEnglishTypography()
    val long = english.length > 64 || sentence.textZh.length > 25
    val back = { onAction(FullSentenceSpeakingAction.BackRequested) }
    val exit = LocalLearningExitAction.current
    val progress = LocalStudyProgress.current
    var pendingHelp by remember(state.currentFocusSentenceId, state.attemptIndex, state.submitting, state.recording) {
        mutableStateOf<FullSentenceSpeakingAction?>(null)
    }
    ExerciseTutor(state.tutorHint(confirmHelp = pendingHelp != null))
    val requestHelp: (FullSentenceSpeakingAction) -> Unit = { action ->
        if (state.isIndependentRetelling && !state.assisted) pendingHelp = action else onAction(action)
    }
    pendingHelp?.let { action ->
        val listen = action == FullSentenceSpeakingAction.AnswerAudioRequested
        RlAlertDialog(
            onDismissRequest = { pendingHelp = null },
            containerColor = RlColor.Surface,
            shape = RoundedCornerShape(10.dp),
            title = {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (listen) "要听原句吗？" else "要看英文译文吗？", Modifier.weight(1f),
                        fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold, fontSize = 21.sp,
                        lineHeight = 27.sp, color = RlColor.Ink)
                    IconButton(onClick = { pendingHelp = null }) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = RlColor.TextSecondary)
                    }
                }
            },
            text = {
                Text(if (listen) "听过原句后，本轮只算练习，重新录音也一样。"
                    else "看过译文后，本轮只算练习，重新录音也一样。",
                    color = RlColor.TextSecondary, fontSize = 15.sp, lineHeight = 22.sp)
            },
            dismissButton = { RetellButton("先自己试试", Modifier.width(113.dp)) { pendingHelp = null } },
            confirmButton = {
                RetellButton(if (listen) "听原句" else "看译文", Modifier.width(103.dp), primary = true) {
                    pendingHelp = null
                    onAction(action)
                }
            },
        )
    }
    LearningPage {
        val narrow = maxWidth < 560.dp
        val compact = maxHeight < 340.dp || long || LocalDensity.current.fontScale > 1.25f
        val guided = LocalTutor.current != null
        val stack = !guided && narrow && maxHeight > 370.dp
        val unit = (maxWidth / 100f).coerceIn(6.dp, 11.dp)
        val mode = when (state.trainingMode) {
            SpeakingTrainingMode.BILINGUAL_FOLLOW -> "中英跟读"
            SpeakingTrainingMode.ENGLISH_READING -> "英文朗读"
            null -> if (state.assisted) "复述练习" else "独立复述"
        }
        val round = if (state.plannedRounds == 1) null else "${state.currentRoundIndex + 1} / ${state.plannedRounds}"
        Column(Modifier.fillMaxSize().padding(horizontal = if (narrow) 10.dp else unit * 3.3f)) {
            Box(Modifier.fillMaxWidth().heightIn(min = unit * 8.6f).testTag("learning-page-heading"),
                contentAlignment = Alignment.Center) {
                EditorialPageHeader(
                    stringResource(R.string.full_sentence_speaking_title), exit ?: back,
                    backEnabled = !state.submitting,
                    backLabel = if (exit == null) "返回" else "退出学习",
                    backTestTag = if (exit == null) "editorial-page-back" else "learning-header-exit",
                    titleTestTag = "learning-heading-title",
                )
                if (progress != null) {
                    RetellProgress(progress, narrow, Modifier.align(Alignment.CenterEnd))
                }
            }
            RetellPaper(Modifier.weight(1f).fillMaxWidth().testTag("full-sentence-workspace")) {
                val contentPadding = if (compact) unit else unit * 1.6f
                val panels = Modifier.fillMaxSize().padding(start = unit * 2.65f, end = unit * 3.3f,
                    top = contentPadding, bottom = contentPadding)
                val body: @Composable (Modifier) -> Unit = { modifier ->
                    RetellContent(state, english, sentence.textZh, compact, onAction, requestHelp, modifier)
                }
                if (stack) {
                    Column(panels) {
                        RetellStage(mode, round, Modifier.fillMaxWidth().fillMaxHeight(.32f))
                        HorizontalDivider(color = RlColor.Border.copy(alpha = .55f))
                        body(Modifier.fillMaxWidth().weight(1f))
                    }
                } else {
                    Row(panels, verticalAlignment = Alignment.CenterVertically) {
                        RetellStage(mode, round, Modifier.fillMaxHeight().fillMaxWidth(if (guided) TutorFraction else if (compact && long) .2f else if (compact) .23f else .3f)
                            .padding(end = unit))
                        VerticalDivider(Modifier.fillMaxHeight(.77f), color = RlColor.Border.copy(alpha = .56f))
                        body(Modifier.fillMaxHeight().weight(1f).padding(start = unit * if (compact) 2.4f else 4f))
                    }
                }
            }
            RetellControls(state, onAction, requestHelp, showPrevious = exit != null, narrow = narrow,
                modifier = Modifier.fillMaxWidth().heightIn(min = unit * 9.3f))
        }
    }
}

@Composable
private fun RetellStage(mode: String, round: String?, modifier: Modifier) {
    Box(modifier.testTag("full-sentence-attempt-module")) {
        StudyIllustration(R.drawable.rl_practice_mic, mode, Modifier.fillMaxSize().testTag("full-sentence-attempt"), round)
    }
}

@Composable
internal fun RetellProgress(progress: StudyProgressState, narrow: Boolean, modifier: Modifier) {
    val phase = progress.phaseLabel.substringAfterLast('·').trim()
    val numbers = "${progress.position} / ${progress.count} 步"
    Column(modifier.testTag("study-progress"), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(if (narrow) numbers else "$phase   $numbers", Modifier.testTag("study-progress-label"),
            color = RlColor.Ink, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.width(if (narrow) 58.dp else 114.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(progress.count) { index ->
                val ink = when {
                    index + 1 == progress.position -> RetellRust
                    index + 1 < progress.position -> RlColor.Primary
                    else -> RlColor.Border
                }
                Spacer(Modifier.height(3.dp).weight(1f).background(ink, RoundedCornerShape(2.dp)))
            }
        }
    }
}

@Composable
private fun RetellContent(
    state: FullSentenceSpeakingUiState,
    english: String,
    chinese: String,
    compact: Boolean,
    onAction: (FullSentenceSpeakingAction) -> Unit,
    requestHelp: (FullSentenceSpeakingAction) -> Unit,
    modifier: Modifier,
) {
    val scroll = rememberScrollState()
    val feedback = state.feedbackZh != null || state.practiceCompared || state.finalDecision != null
    val busy = state.recording || state.submitting || state.editingTranscript || feedback ||
        state.technicalRetryPending || state.technicalRetryBlocked || state.answerPlaybackFailed
    val dense = compact && busy && (english.length > 64 || chinese.length > 25 || state.transcript.length > 64)
    val gap = if (dense) 3.dp else if (compact) 5.dp else if (busy) 7.dp else 11.dp
    LaunchedEffect(state.currentFocusSentenceId, state.attemptIndex, state.recording, state.editingTranscript, feedback) {
        scroll.scrollTo(0)
    }
    Column(modifier.testTag("full-sentence-scroll").verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically)) {
        if (state.progressFailed) Text(stringResource(R.string.full_sentence_speaking_progress_failed),
            color = RlColor.Error, fontSize = 14.sp, lineHeight = 19.sp)
        Column(Modifier.fillMaxWidth().testTag("learning-focus-${state.currentFocusSentenceId}"),
            verticalArrangement = Arrangement.spacedBy(gap)) {
            if (state.isIndependentRetelling) {
                val prompt = if (dense) 15 else if (compact) 17 else if (busy) 23 else 28
                val toggle: @Composable () -> Unit = {
                    TextButton(onClick = { requestHelp(FullSentenceSpeakingAction.TranslationToggled) },
                        contentPadding = PaddingValues(horizontal = 1.dp), modifier = Modifier.heightIn(min = 40.dp)) {
                        Icon(if (state.translationExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.Visibility,
                            contentDescription = null, tint = TranslationInk, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(if (state.translationExpanded) "收起译文" else "查看英文译文",
                            fontSize = 14.sp, lineHeight = 19.sp, color = TranslationInk)
                    }
                }
                val inline = state.canToggleTranslation && feedback && !compact
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(chinese, Modifier.weight(1f), color = RlColor.Ink, fontSize = prompt.sp,
                        lineHeight = (prompt * 1.38f).sp, fontWeight = FontWeight.Bold)
                    if (inline) toggle()
                }
                if (state.showEnglish) RetellEnglish(english, if (dense) 14 else if (compact) 16 else if (busy) 19 else 24, TranslationInk)
                if (state.canToggleTranslation && !inline) toggle()
            } else {
                RetellEnglish(english, if (compact) 18 else if (busy) 25 else 30)
                if (state.showChinese) Text(chinese, color = RlColor.TextSecondary, fontSize = if (compact) 15.sp else 18.sp,
                    lineHeight = if (compact) 20.sp else 26.sp)
            }
        }
        if (busy) HorizontalDivider(color = RlColor.Border)
        when {
            state.recording -> RecordingIndicator()
            state.submitting -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp, color = TranslationInk)
                Text("请稍候…", color = TranslationInk, fontSize = 15.sp)
            }
            state.editingTranscript -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("你说的", color = TranslationInk, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { onAction(FullSentenceSpeakingAction.RetryRequested) },
                        modifier = Modifier.testTag("full-sentence-rerecord").height(if (dense) 34.dp else 48.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)) {
                        Icon(Icons.Outlined.Refresh, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("重新录音")
                    }
                }
                RlKeyboardAwareBasicTextField(
                    value = state.transcript,
                    onValueChange = { onAction(FullSentenceSpeakingAction.TranscriptChanged(it)) },
                    modifier = Modifier.fillMaxWidth().testTag("full-sentence-transcript")
                        .background(RlColor.Surface, RlShape.Input).border(1.dp, RlColor.Border, RlShape.Input),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif,
                        fontSize = if (dense) 14.sp else if (compact) 16.sp else 18.sp,
                        color = RlColor.Ink, lineHeight = if (dense) 18.sp else if (compact) 21.sp else 24.sp),
                    decorationBox = { edit ->
                        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart) { edit() }
                    },
                )
                if (state.lowConfidenceSegments.isNotEmpty()) Text(
                    stringResource(R.string.full_sentence_speaking_low_confidence, state.lowConfidenceSegments.joinToString("、")),
                    color = RlColor.TextSecondary, fontSize = 13.sp)
            }
            state.practiceCompared || state.finalDecision != null -> RetellResult(state, english, compact)
            state.trainingMode != null && state.feedbackZh != null -> AiReadingFeedback(
                state.feedbackZh, state.feedbackDetails, state.feedbackTranscript)
            state.isIndependentRetelling && state.answerAudioPlayed ->
                Text(stringResource(R.string.full_sentence_speaking_answer_disqualifies), color = TranslationInk)
            state.translationViewed && !state.translationExpanded -> Text("本轮仅作练习。", color = TranslationInk)
        }
        if (state.isIndependentRetelling && !state.practiceCompared && state.finalDecision == null &&
            (!state.editingTranscript || state.submitting) && !state.recording) {
            if (state.transcript.isNotBlank()) RetellEnglish(state.transcript, 16)
            state.feedbackZh?.let { Text(it, color = RlColor.TextSecondary) }
        }
        if (!state.submitting) RetellNotices(state, onAction)
    }
}

@Composable
private fun RetellEnglish(text: String, size: Int, color: Color = RlColor.Ink) {
    Text(text, color = color, fontFamily = EditorialFont.Serif, fontSize = size.sp,
        lineHeight = (size * 1.34f).sp, style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading))
}

@Composable
private fun RetellResult(state: FullSentenceSpeakingUiState, english: String, compact: Boolean) {
    val passed = state.finalDecision == SpeakingEvaluationDecision.PASS
    val onlyPractice = state.practiceCompared || state.answerAudioPlayed
    val different = state.transcript.isNotBlank() &&
        (!state.showEnglish || state.transcript.trim().normalizedEnglishTypography() != english.trim())
    val summary = state.feedbackZh?.trim()?.takeIf { it.isNotEmpty() }
    val title = when {
        passed -> "复述通过！"
        onlyPractice -> "本轮仅作练习。"
        else -> summary
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (different) Text("你说的", color = TranslationInk, fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 54.dp))
        if (title != null) {
            val ink = if (passed) RlColor.Primary else if (onlyPractice) TranslationInk else RetellRust
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                Icon(if (passed) Icons.Outlined.CheckCircleOutline else Icons.Outlined.Refresh,
                    null, modifier = Modifier.size(17.dp), tint = ink)
                Text(title, if (passed) Modifier.testTag("full-sentence-evaluation-passed") else Modifier,
                    color = ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (different) {
        val input = state.transcript
        val spoken = buildAnnotatedString {
            append(input)
            state.transcriptErrorRange?.takeIf { !it.isEmpty() && it.first >= 0 && it.last < input.length }?.let {
                addStyle(SpanStyle(color = RetellRust, background = Color(0x21D68140)), it.first, it.last + 1)
            }
        }
        Text(spoken, color = RlColor.Ink, fontFamily = FontFamily.Serif, fontSize = if (compact) 16.sp else 19.sp,
            lineHeight = if (compact) 21.sp else 25.sp)
        state.transcriptMeaningZh?.let { Text(it, color = RlColor.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp) }
    }
    if (summary != null && summary != title && !passed) Text(summary, color = RlColor.TextSecondary, fontSize = 14.sp)
}

@Composable
private fun RecordingIndicator() {
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = android.os.SystemClock.elapsedRealtime()
        while (true) {
            delay(112)
            elapsed = android.os.SystemClock.elapsedRealtime() - start
        }
    }
    Row(Modifier.fillMaxWidth().testTag("full-sentence-recording-status"),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Mic, null, tint = RetellRust, modifier = Modifier.size(19.dp))
        Text("录音中", color = RetellRust, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("%02d:%02d".format(elapsed / 60000, elapsed / 1000 % 60), color = RlColor.Ink, fontSize = 18.sp)
        Canvas(Modifier.widthIn(max = 154.dp).fillMaxWidth().height(24.dp)) {
            repeat(32) { i ->
                val x = (i + .5f) * size.width / 32
                val a = abs(sin(elapsed / 440.0 + i * .64) * sin(i * .3)).toFloat()
                val h = size.height * (.06f + a * .38f)
                drawLine(RetellRust, Offset(x, center.y - h), Offset(x, center.y + h), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun RetellNotices(state: FullSentenceSpeakingUiState, onAction: (FullSentenceSpeakingAction) -> Unit) {
    if (state.answerPlaybackFailed && state.canPlayAnswer) {
        Text(stringResource(R.string.full_sentence_speaking_answer_failed), color = RlColor.Error)
        TextButton(onClick = { onAction(FullSentenceSpeakingAction.RegenerateAnswerAudioRequested) }) {
            Text("重新生成示范发音（重新计费）")
        }
    }
    val notice = when {
        state.decisionSaveFailed -> R.string.full_sentence_speaking_decision_save_failed
        state.technicalRetryBlocked -> R.string.full_sentence_speaking_retry_blocked
        state.technicalRetryPending -> R.string.learning_audio_retry_pending
        state.needsNewRecording -> R.string.full_sentence_speaking_needs_recording
        state.captureFailed || state.finalDecision == SpeakingEvaluationDecision.INCONCLUSIVE ->
            R.string.full_sentence_speaking_retry_capture
        else -> null
    }
    if (notice != null) Text(stringResource(notice), color = RlColor.Error, fontSize = 14.sp, lineHeight = 20.sp)
}

private data class RetellCommand(val label: Int, val action: FullSentenceSpeakingAction)

private fun FullSentenceSpeakingUiState.primaryCommand() = when {
    evaluationReceived && finalDecision == null && !practiceCompared ->
        RetellCommand(R.string.full_sentence_speaking_retry_save, FullSentenceSpeakingAction.ConfirmTranscriptRequested)
    finalDecision == SpeakingEvaluationDecision.PASS && progressFailed ->
        RetellCommand(R.string.full_sentence_speaking_retry_save, FullSentenceSpeakingAction.RetryRequested)
    finalDecision == SpeakingEvaluationDecision.PASS ->
        RetellCommand(R.string.full_sentence_speaking_continue, FullSentenceSpeakingAction.ContinueAfterEvaluation)
    technicalRetryPending || finalDecision == SpeakingEvaluationDecision.INCONCLUSIVE ->
        RetellCommand(R.string.read_speak_retry, FullSentenceSpeakingAction.RetryRequested)
    technicalRetryBlocked -> RetellCommand(R.string.full_sentence_speaking_new_recording, FullSentenceSpeakingAction.StartRequested)
    practiceCompared || finalDecision == SpeakingEvaluationDecision.FAIL ->
        RetellCommand(R.string.full_sentence_speaking_retry, FullSentenceSpeakingAction.RetryRequested)
    editingTranscript -> RetellCommand(if (translationViewed) R.string.full_sentence_speaking_confirm_compare
        else R.string.full_sentence_speaking_confirm_transcript, FullSentenceSpeakingAction.ConfirmTranscriptRequested)
    trainingCanContinue -> RetellCommand(R.string.full_sentence_speaking_continue, FullSentenceSpeakingAction.ContinueTrainingRequested)
    recording -> RetellCommand(R.string.full_sentence_speaking_retell_finished, FullSentenceSpeakingAction.FinishedRequested)
    else -> RetellCommand(when (trainingMode) {
        SpeakingTrainingMode.BILINGUAL_FOLLOW -> R.string.full_sentence_speaking_start_follow
        SpeakingTrainingMode.ENGLISH_READING -> R.string.full_sentence_speaking_start_read
        null -> R.string.full_sentence_speaking_start_retell
    }, FullSentenceSpeakingAction.StartRequested)
}

@Composable
private fun RetellControls(
    state: FullSentenceSpeakingUiState,
    onAction: (FullSentenceSpeakingAction) -> Unit,
    requestHelp: (FullSentenceSpeakingAction) -> Unit,
    showPrevious: Boolean,
    narrow: Boolean,
    modifier: Modifier,
) {
    val command = state.primaryCommand()
    val skip = LocalStudySkipAction.current
    val partial = LocalStudyPartialSkip.current
    val canSkip = skip != null && !state.recording && !state.submitting && !state.practiceCompared &&
        !state.evaluationReceived && state.finalDecision == null && !state.trainingCanContinue
    val canListen = state.canPlayAnswer && !state.editingTranscript
    val failed = state.finalDecision == SpeakingEvaluationDecision.FAIL
    val enabled = !state.submitting && (!state.editingTranscript || state.transcript.isNotBlank())
    val actionIcon = when (command.action) {
        FullSentenceSpeakingAction.StartRequested -> Icons.Outlined.Mic
        FullSentenceSpeakingAction.ConfirmTranscriptRequested -> Icons.Outlined.CheckCircleOutline
        FullSentenceSpeakingAction.RetryRequested -> Icons.Outlined.Refresh
        else -> null
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (narrow) 4.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (showPrevious) EditorialBackAction(
            onClick = { onAction(FullSentenceSpeakingAction.BackRequested) },
            modifier = Modifier.testTag("full-sentence-previous"), enabled = !state.submitting && !state.recording,
            label = if (narrow) "返回" else "上一步",
        )
        Spacer(Modifier.weight(1f))
        val secondary = Modifier.width(when {
            narrow -> 80.dp
            LocalDensity.current.fontScale > 1.5f -> 130.dp
            else -> 107.dp
        })
        if (canListen) RetellButton(
            if (state.answerPlaybackActive) "停止播放" else stringResource(R.string.full_sentence_speaking_play_answer),
            secondary.testTag("full-sentence-listen"),
            icon = if (state.answerPlaybackActive) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
        ) {
            if (state.answerPlaybackActive) onAction(FullSentenceSpeakingAction.StopAnswerAudio)
            else requestHelp(FullSentenceSpeakingAction.AnswerAudioRequested)
        }
        if (canSkip) RetellButton("跳过本步", secondary) {
            if (state.isIndependentRetelling || partial == null) skip?.invoke()
            else partial { onAction(FullSentenceSpeakingAction.SkipTrainingRequested) }
        }
        if (failed || state.practiceCompared) RetellButton(stringResource(R.string.full_sentence_speaking_stop),
            secondary, enabled = !state.submitting) {
            if (state.practiceCompared) {
                if (skip != null) skip() else onAction(FullSentenceSpeakingAction.BackRequested)
            } else onAction(FullSentenceSpeakingAction.StopPractisingRequested)
        }
        RetellButton(if (state.submitting) "处理中" else stringResource(command.label), Modifier.width(if (narrow) 108.dp else 146.dp),
            primary = true, icon = actionIcon, enabled = enabled) { onAction(command.action) }
    }
}

@Composable
internal fun RetellButton(
    label: String,
    modifier: Modifier,
    primary: Boolean = false,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(6.dp)
    val ink = if (!enabled) RlColor.TextSecondary else if (primary) Color.White else RlColor.Ink
    val fill = if (!enabled) RlColor.DisabledContainer else if (primary) RetellRust else Color(0x60FFFAF1)
    val showIcon = LocalDensity.current.fontScale <= 1.16f
    val touch = remember { MutableInteractionSource() }
    // Keep the larger touch target while clipping feedback to the painted button.
    Box(modifier.heightIn(min = 48.dp).clickable(touch, indication = null, enabled = enabled,
        role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(shape).background(fill)
            .indication(touch, ripple())
            .border(1.dp, if (primary && enabled) RetellRust else Color(0xFFB7A990), shape)
            .padding(horizontal = 5.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            if (icon != null && showIcon) Icon(icon, null, Modifier.size(17.dp), tint = ink)
            Text(label, modifier = if (icon == null || !showIcon) Modifier.fillMaxWidth() else Modifier,
                color = ink, fontSize = if (primary) 15.sp else 14.sp, lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun AiReadingFeedback(
    summary: String,
    details: List<ReadingFeedbackDetail>,
    transcript: String? = null,
) {
    var expanded by remember(summary, transcript) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("full-sentence-ai-feedback"),
        color = Color.Transparent,
        shape = RlShape.Small,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "本次练习",
                    color = RlColor.Ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                )
            }
            Text(
                summary,
                modifier = Modifier.testTag("full-sentence-ai-summary"),
                color = RlColor.Ink,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            transcript?.let { recognized ->
                Text(
                    "本次识别（可能有误）：${recognized.ifBlank { "未识别到文字" }}",
                    modifier = Modifier.testTag("full-sentence-recognized-text"),
                    color = RlColor.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
            if (details.isNotEmpty()) TextButton(onClick = { expanded = !expanded },
                modifier = Modifier.testTag("reading-feedback-details-toggle")) {
                Text(if (expanded) "收起具体建议" else "查看具体建议")
            }
            if (expanded) {
                details.forEachIndexed { index, detail ->
                    if (index > 0) androidx.compose.material3.HorizontalDivider(color = RlColor.Divider)
                    Row(
                        modifier = Modifier.fillMaxWidth().testTag("full-sentence-ai-detail-${detail.aspect.name}"),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Surface(color = detail.aspect.accentColor(), shape = RlShape.Small) {
                            Text(
                                detail.aspect.label(),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                color = RlColor.Ink,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                detail.targetText?.let { target ->
                                    Text(
                                        "“$target”  ",
                                        color = RlColor.Primary,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    detail.observationZh,
                                    color = RlColor.Ink,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                )
                            }
                            Text(
                                "建议：${detail.suggestionZh}",
                                color = RlColor.TextSecondary,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                            )
                        }
                        Text(
                            detail.evidence.label(),
                            modifier = Modifier.width(52.dp),
                            color = RlColor.TextSecondary,
                            fontSize = 9.sp,
                            lineHeight = 13.sp,
                        )
                    }
                }
            }
        }
    }
}

private fun ReadingFeedbackAspect.label() = when (this) {
    ReadingFeedbackAspect.WORD_OR_PHRASE -> "词/短语"
    ReadingFeedbackAspect.RHYTHM -> "节奏"
    ReadingFeedbackAspect.COMPLETENESS -> "完整度"
}

private fun ReadingFeedbackAspect.accentColor() = when (this) {
    ReadingFeedbackAspect.WORD_OR_PHRASE -> RlColor.PrimaryContainer
    ReadingFeedbackAspect.RHYTHM -> RlColor.NoteContainer
    ReadingFeedbackAspect.COMPLETENESS -> RlColor.SecondaryContainer
}

private fun ReadingFeedbackEvidence.label() = when (this) {
    ReadingFeedbackEvidence.AUDIO -> "原音依据"
    ReadingFeedbackEvidence.TRANSCRIPT -> "识别文本"
    ReadingFeedbackEvidence.GENERAL -> "练习建议"
}

internal fun FullSentenceSpeakingUiState.tutorHint(confirmHelp: Boolean = false): ExerciseHint = when {
    recording -> listeningHint("说完这句，点「录完了」。")
    submitting -> waitingHint("稍等一下。")
    answerPlaybackActive -> listeningHint("听听整句话的节奏。")
    confirmHelp -> waitingHint("看过或听过原句，这轮只作练习。")
    progressFailed || decisionSaveFailed -> encouragement("进度没能同步，请再试一次。")
    technicalRetryPending -> encouragement("录音还在，点重试继续检查。")
    technicalRetryBlocked || needsNewRecording -> encouragement("这段录音没法用，请重新录一遍。")
    practiceCompared -> ExerciseHint("对照原句，看看哪儿说得不一样。")
    finalDecision == SpeakingEvaluationDecision.INCONCLUSIVE -> encouragement("这次没法判断，点重试。")
    finalDecision == SpeakingEvaluationDecision.PASS && !assisted -> praise("自己说出来了，真棒！")
    finalDecision != null && assisted -> ExerciseHint("这轮只作练习，可以再说一遍。")
    finalDecision == SpeakingEvaluationDecision.FAIL -> encouragement("看看反馈，补上没说清的地方。")
    editingTranscript && transcript.isBlank() -> ExerciseHint("先补全转写，或者重新录音。")
    editingTranscript && lowConfidenceSegments.isNotEmpty() -> ExerciseHint("核对一下没听清的词，再确认。")
    editingTranscript -> ExerciseHint("看看转写和你说的一不一样。")
    trainingCanContinue && feedbackDetails.isNotEmpty() -> encouragement("看看这次的建议，再继续练。")
    trainingCanContinue -> ExerciseHint("看完反馈，点「继续」。")
    captureFailed -> encouragement("这次没录好，重新录一遍吧。")
    answerPlaybackFailed -> encouragement("示范没播出来，也可以直接开口。")
    translationExpanded -> ExerciseHint("看完英文，收起来再试着复述。")
    isIndependentRetelling -> ExerciseHint("看中文，用英文复述。", TutorPose.Listen)
    trainingMode == SpeakingTrainingMode.BILINGUAL_FOLLOW -> ExerciseHint("先看懂这句话，再跟着读。")
    else -> ExerciseHint("看着英文，把整句连起来读。", TutorPose.Rest)
}
