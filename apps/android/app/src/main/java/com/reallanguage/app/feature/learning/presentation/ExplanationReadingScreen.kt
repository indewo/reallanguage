package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.core.designsystem.RlShape
import com.reallanguage.app.core.designsystem.RlSpace

@Composable
fun ExplanationReadingScreen(state: ExplanationReadingUiState, onAction: (ExplanationReadingAction) -> Unit) {
    ExplanationReadingScreen(state, onAction, targetAssessment = {})
}

@Composable
fun ExplanationReadingScreen(
    state: ExplanationReadingUiState,
    onAction: (ExplanationReadingAction) -> Unit,
    targetAssessment: @Composable (String) -> Unit,
) {
    var confirmRegeneration by remember(state.selectedExpression?.expressionId) { mutableStateOf(false) }
    ExerciseTutor(state.tutorHint(confirmRegeneration))
    if (confirmRegeneration) com.reallanguage.app.core.designsystem.RlEditorialDialog(
        title = "重新获取词语解释？", onDismissRequest = { confirmRegeneration = false },
        body = { Text("将重新生成当前词语的讲解，产生新的 AI 调用费用；原结果会保留。", color = RlColor.Ink, fontFamily = EditorialFont.Serif) },
        primaryText = "重新获取", onPrimary = { confirmRegeneration = false; onAction(ExplanationReadingAction.RegenerateExplanationRequested) },
        secondaryText = "取消", onSecondary = { confirmRegeneration = false },
    )
    val sentence = state.chapter.sentences.first { it.sentenceId == state.currentFocusSentenceId }
    val activeId = state.activeExpressionId ?: state.selectedExpression?.expressionId
    StudySheet(
        title = stringResource(R.string.explanation_reading_title),
        onBack = { onAction(ExplanationReadingAction.BackRequested) },
        tutorBesideTask = true,
        footer = { ExplanationControls(state, onAction) },
    ) {
        val compact = maxWidth < 590.dp || maxHeight < 185.dp
        val guided = LocalTutor.current != null
        FamiliarBilingualContent(sentence, english = { modifier ->
            ExplanationSentence(sentence.textEn, state, activeId, compact, modifier, onAction)
        }) {
            val topicWidth = maxWidth * if (guided && compact) .375f else .43f
            val gap = maxWidth * if (compact) .024f else .034f
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                key(sentence.sentenceId, activeId) {
                    // With no expression to assess, give the whole page to the sentence explanation.
                    if (!guided || state.cardSubject() != null) {
                        ExplanationCard(state, activeId, Modifier.width(topicWidth).fillMaxHeight(), targetAssessment)
                    }
                    ExplanationText(state, compact, Modifier.weight(1f).fillMaxHeight(), onAction) {
                        confirmRegeneration = true
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun ExplanationSentence(
    english: String,
    state: ExplanationReadingUiState,
    activeId: String?,
    compact: Boolean,
    modifier: Modifier,
    onAction: (ExplanationReadingAction) -> Unit,
) {
    var layout by remember(english) { mutableStateOf<TextLayoutResult?>(null) }
    val selectable = remember(english, state.expressions) {
        state.expressions.filter { it.startOffset >= 0 && it.startOffset < it.endOffset && it.endOffset <= english.length }
    }
    // A locked phrase and its individual words may overlap. Keep the provider's hit
    // order, but draw one underline and apply the selected style last.
    val underlines = remember(selectable, activeId) {
        selectable.filter { item ->
            item.expressionId == activeId || selectable.none { other ->
                other.startOffset <= item.startOffset && other.endOffset >= item.endOffset &&
                    (other.startOffset < item.startOffset || other.endOffset > item.endOffset)
            }
        }.sortedBy { it.expressionId == activeId }
    }
    val sentence = remember(english, selectable, activeId) {
        buildAnnotatedString {
            append(english)
            selectable.forEach { expression ->
                addStringAnnotation("expression", expression.expressionId, expression.startOffset, expression.endOffset)
                addStyle(SpanStyle(color = Color(0xFF435F77)), expression.startOffset, expression.endOffset)
            }
            selectable.firstOrNull { it.expressionId == activeId }?.let { selected ->
                addStyle(SpanStyle(color = RlColor.Ink, background = Color(0xA6EDD699)),
                    selected.startOffset, selected.endOffset)
            }
        }
    }
    ClickableText(
        text = sentence,
        modifier = modifier.testTag("explanation-clickable-words").drawBehind {
            val text = layout ?: return@drawBehind
            val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))
            underlines.forEach { expression ->
                val color = if (expression.expressionId == activeId) Color(0xFFAE8143) else Color(0x9768869A)
                val first = text.getLineForOffset(expression.startOffset)
                val last = text.getLineForOffset(expression.endOffset - 1)
                for (line in first..last) {
                    val start = maxOf(expression.startOffset, text.getLineStart(line))
                    val end = minOf(expression.endOffset, text.getLineEnd(line, visibleEnd = true))
                    if (end <= start) continue
                    val y = text.getLineBottom(line) - .5.dp.toPx()
                    drawLine(color, Offset(text.getBoundingBox(start).left, y),
                        Offset(text.getBoundingBox(end - 1).right, y), 1.dp.toPx(), pathEffect = dash)
                }
            }
        },
        style = MaterialTheme.typography.bodyMedium.copy(
            color = RlColor.Ink, fontFamily = RlFont.Brand, letterSpacing = (-.45).sp,
            fontSize = if (compact) 18.sp else 21.sp, lineHeight = if (compact) 23.sp else 28.sp,
            fontWeight = FontWeight.Medium,
        ),
        onTextLayout = { layout = it },
        onClick = { offset ->
            sentence.getStringAnnotations("expression", offset, offset).firstOrNull()?.let {
                onAction(ExplanationReadingAction.ExpressionRequested(it.item))
            }
        },
    )
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val ExplanationTopicFont = FontFamily(
    Font(R.font.source_serif_4_variable, weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(620))),
)

@Composable
private fun ExplanationCard(
    state: ExplanationReadingUiState,
    activeId: String?,
    modifier: Modifier,
    targetAssessment: @Composable (String) -> Unit,
) {
    val subject = state.cardSubject()
    val guided = LocalTutor.current != null
    val phrase = subject?.display ?: stringResource(R.string.explanation_reading_title)
    val meaning = subject?.meaningZh?.takeIf { it.isNotBlank() }
        ?: if (activeId != null && state.loading) "正在获取当前词语解释…"
        else if (activeId != null && state.loadingFailed) "当前词语解释暂时不可用，请重新点击该词重试。"
        else null
    val shortWord = guided && phrase.length <= 12 && meaning.orEmpty().length <= 10
    BoxWithConstraints(modifier.clipToBounds()) {
        val compact = maxHeight < 122.dp || maxWidth < 235.dp
        Image(painterResource(R.drawable.rl_torn_blue), null,
            Modifier.matchParentSize(),
            contentScale = ContentScale.FillBounds)
        val assessmentHeight = if (guided) maxOf(40.dp, maxHeight * .4f).coerceAtMost(maxHeight * .55f)
            else maxHeight * .48f
        Column(
            Modifier.fillMaxSize().padding(horizontal = if (guided && compact) 7.dp else if (compact) 10.dp else 14.dp,
                vertical = if (compact) 4.dp else 8.dp).testTag("explanation_expression_card_content"),
            verticalArrangement = Arrangement.Center,
        ) {
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 5.dp)) {
                Text(
                    phrase, Modifier.fillMaxWidth().testTag("explanation_expression_card_display"),
                    color = RlColor.OnPrimary, fontFamily = if (subject == null) EditorialFont.Serif else ExplanationTopicFont,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-.25).sp,
                    textAlign = if (shortWord) androidx.compose.ui.text.style.TextAlign.Center else null,
                    fontSize = if (shortWord) 19.sp else if (compact) 15.sp else 16.sp, lineHeight = if (shortWord) 23.sp else if (compact) 19.sp else 21.sp,
                )
                if (meaning != null) {
                    Text(meaning, Modifier.fillMaxWidth().testTag("explanation_expression_card_meaning"),
                        color = Color(0xFFFFFBF1), fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Medium,
                        textAlign = if (shortWord) androidx.compose.ui.text.style.TextAlign.Center else null,
                        fontSize = if (compact) 12.sp else 13.sp, lineHeight = if (compact) 16.sp else 19.sp)
                }
            }
            Column(Modifier.fillMaxWidth().heightIn(max = assessmentHeight).verticalScroll(rememberScrollState())) {
                if (shortWord) Spacer(Modifier.height(6.dp))
                targetAssessment(phrase)
            }
        }
    }
}

@Composable
private fun ExplanationText(
    state: ExplanationReadingUiState,
    compact: Boolean,
    modifier: Modifier,
    onAction: (ExplanationReadingAction) -> Unit,
    regenerate: () -> Unit,
) {
    val scroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(state.audioFailed) { if (state.audioFailed) scroll.scrollTo(0) }
    val overflow by remember { derivedStateOf { scroll.maxValue > 0 } }
    val details = state.selectedExpression
    val guided = LocalTutor.current != null
    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(
        color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Medium, letterSpacing = 0.sp,
        fontSize = if (compact) 13.sp else 14.sp, lineHeight = if (compact) 20.sp else 23.sp,
    )
    val titleStyle = bodyStyle.copy(fontSize = if (compact) 14.sp else 16.sp, fontWeight = FontWeight.Bold)
    Box(modifier.testTag("learning-module-scroll-window")) {
        Column(
            Modifier.fillMaxSize().padding(end = 8.dp).verticalScroll(scroll, enabled = overflow)
                .testTag("learning-module-scroll-content"),
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                Modifier.fillMaxWidth().testTag("explanation_content"),
                verticalArrangement = Arrangement.spacedBy(if (details != null) 4.dp else 7.dp),
            ) {
                if (state.audioExpired) {
                    Text("发音已过期", color = RlColor.Error, style = bodyStyle)
                } else if (state.audioFailed) {
                    Text(stringResource(R.string.learning_audio_failed), color = RlColor.Error)
                    TextButton(onClick = { onAction(ExplanationReadingAction.RegenerateAudioRequested) },
                        enabled = state.voiceEnabled && !state.loading && !state.progressFailed) { Text("重新生成发音（重新计费）") }
                }
                if (!state.voiceEnabled) Text("语音已在设置中关闭，可继续阅读文字。", color = RlColor.TextSecondary)
                // Temporary reading hints are not the selected expression's usage or formula.
                state.currentIncrementalHint?.let {
                    Surface(color = RlColor.Secondary, shape = RlShape.Small) {
                        Text(it, modifier = Modifier.fillMaxWidth().padding(RlSpace.Space8),
                            color = RlColor.OnSecondary, fontFamily = EditorialFont.Serif,
                            fontSize = 14.sp, lineHeight = 18.sp)
                    }
                }
                if (details != null) {
                    val example = details.naturalExample
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("用法", Modifier.weight(1f), style = titleStyle)
                        if (example != null) {
                            Row(Modifier.heightIn(min = 28.dp).testTag("explanation_example_audio")
                                .clickable(enabled = state.voiceEnabled && !state.loading && !state.progressFailed,
                                    role = Role.Button) { onAction(ExplanationReadingAction.ExampleAudioRequested) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.AutoMirrored.Outlined.VolumeUp, null, Modifier.size(17.dp), tint = RlColor.PrimaryPressed)
                                Text("例句发音", style = bodyStyle.copy(fontSize = 13.sp, color = RlColor.PrimaryPressed))
                            }
                        }
                    }
                    Text(details.usageZh ?: stringResource(R.string.expression_usage_not_provided),
                        style = bodyStyle, color = if (details.usageZh != null) RlColor.Ink else RlColor.TextSecondary)
                    if (example != null) {
                        Text(example.textEn, style = bodyStyle.copy(fontFamily = RlFont.Brand))
                        Text(example.textZh, style = bodyStyle, color = RlColor.TextSecondary)
                    } else Text("此份讲解未包含例句。", style = bodyStyle, color = RlColor.TextSecondary)
                    details.expressionHintZh?.let { ExpressionUsageHint(it, stacked = guided && compact) }
                    if (state.regeneratingExplanation) Text("正在重新获取，当前仍显示上次结果。", color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif)
                    if (state.loadingFailed) Text("未取得新的解释，当前仍为上次结果。", color = RlColor.Error, fontFamily = EditorialFont.Serif)
                    if (state.canRegenerateExplanation) TextButton(
                        onClick = regenerate, enabled = !state.loading && !state.progressFailed,
                        modifier = Modifier.testTag("explanation-regenerate"),
                    ) { Text("重新获取词语解释") }
                }
                if (details == null && state.activeExpressionId == null && state.baseExplanationZh.isNotBlank()) {
                    Text(stringResource(R.string.explanation_reading_title), style = titleStyle)
                    Text(state.baseExplanationZh, style = bodyStyle)
                }
                if (state.loadingFailed) {
                    Text(
                        stringResource(R.string.explanation_loading_failed),
                        color = RlColor.Error,
                    )
                }
                if (state.progressFailed) {
                    Text(stringResource(R.string.learning_exit_save_failed), color = RlColor.Error)
                    TextButton(onClick = { onAction(ExplanationReadingAction.RetryProgressRequested) }) {
                        Text(stringResource(R.string.diary_retry))
                    }
                }
            }
        }
        if (overflow) LearningOverflowScrollbar(scroll, Modifier.align(Alignment.CenterEnd))
    }
}

@Composable
internal fun ExpressionUsageHint(text: String, stacked: Boolean = false) {
    if (stacked) {
        Text(stringResource(R.string.expression_usage_hint), color = RlColor.Ink,
            fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 18.sp)
        Surface(Modifier.fillMaxWidth(), color = RlColor.Secondary, shape = RlShape.Small) {
            Text(text, Modifier.padding(horizontal = 8.dp, vertical = 6.dp), color = RlColor.OnSecondary,
                fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 18.sp)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RlSpace.Space12),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(stringResource(R.string.expression_usage_hint), Modifier.width(82.dp), color = RlColor.Ink,
            fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 18.sp)
        Surface(Modifier.weight(1f), color = RlColor.Secondary, shape = RlShape.Small) {
            Text(text, Modifier.padding(horizontal = 8.dp, vertical = 6.dp), color = RlColor.OnSecondary,
                fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
internal fun ExplanationDetailRow(title: String, example: Boolean, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(RlSpace.Space8),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        LearningSeal(if (example) Icons.Filled.FormatQuote else Icons.Outlined.Lightbulb,
            if (example) RlColor.ActionVivid else RlColor.Secondary, Modifier.size(28.dp))
        Text(title, modifier = Modifier.width(76.dp), color = RlColor.Ink,
            fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
        Column(Modifier.weight(1f)) { content() }
    }
    HorizontalDivider(color = RlColor.TextSecondary.copy(alpha = .35f))
}

@Composable
private fun ExplanationControls(
    state: ExplanationReadingUiState,
    onAction: (ExplanationReadingAction) -> Unit,
) {
    val enabled = !state.loading && !state.progressFailed
    var ask by remember(state.audioExpired, state.pronunciationText) { mutableStateOf(false) }
    if (ask) com.reallanguage.app.core.designsystem.RlEditorialDialog(
        title = "重新生成发音？", onDismissRequest = { ask = false },
        body = { Text("原音频已过期，重新生成会再次计费。", color = RlColor.Ink, fontFamily = EditorialFont.Serif) },
        primaryText = "生成并播放", onPrimary = { ask = false; onAction(ExplanationReadingAction.RegenerateAudioRequested) },
        secondaryText = "取消", onSecondary = { ask = false },
    )
    LearningAction(
        text = if (state.audioExpired) "重新生成" else stringResource(if (state.audioPlaying) R.string.learning_mute else R.string.learning_pronounce),
        onClick = { if (state.audioExpired) ask = true else onAction(ExplanationReadingAction.AudioToggled) },
        enabled = state.voiceEnabled && enabled,
        modifier = Modifier.testTag("explanation_audio_toggle"),
    )
    StudySkipAction(enabled = enabled)
    LearningAction(
        text = stringResource(R.string.explanation_understood),
        enabled = enabled,
        onClick = { onAction(ExplanationReadingAction.UnderstoodRequested) },
        modifier = Modifier.testTag("explanation_understood"), primary = true,
    )
}

internal fun ExplanationReadingUiState.tutorHint(confirmRegeneration: Boolean = false): ExerciseHint = when {
    confirmRegeneration -> waitingHint("先看看要不要重新获取讲解。")
    audioPlaying && voiceEnabled -> listeningHint("听听这些词怎么读。")
    loading || regeneratingExplanation -> waitingHint("正在准备讲解。")
    progressFailed -> encouragement("进度没能同步，点重试。")
    loadingFailed && activeExpressionId != null && selectedExpression == null ->
        encouragement("再点一下这个词，重新看讲解。")
    loadingFailed -> encouragement("讲解暂时没更新，可以先看原句。")
    audioExpired -> encouragement("发音已过期，点「重新生成」可以再听。")
    audioFailed -> encouragement("发音没播出来，可以先看文字。")
    selectedExpression != null -> ExerciseHint("把这个表达放回原句，试着自己读读。")
    expressions.isNotEmpty() -> ExerciseHint("点点划线的词，看看在这里怎么用。")
    else -> ExerciseHint("读懂了就点「我理解了」。")
}
