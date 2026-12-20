package com.reallanguage.app.feature.formation.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.formation.domain.LearningTarget
import com.reallanguage.app.feature.formation.domain.LearningTargetType
import com.reallanguage.app.feature.formation.domain.QueryableExpression
import com.reallanguage.app.feature.formation.domain.wordExpressions
import com.reallanguage.app.feature.learning.presentation.FamiliarRule
import com.reallanguage.app.feature.learning.presentation.LearningOverflowScrollbar
import com.reallanguage.app.feature.learning.presentation.LearningRibbon
import com.reallanguage.app.feature.learning.presentation.LocalTutor
import com.reallanguage.app.feature.learning.presentation.SheetAction
import com.reallanguage.app.feature.learning.presentation.StudySheet
import kotlin.math.max
import kotlin.math.min

@Composable
fun LearningTargetScreen(
    state: LearningTargetUiState,
    onAction: (LearningTargetAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val busy = state.generating || state.submitting
    val sentence = state.currentSentence
    val focusCount = state.focusSentences.size
    StudySheet(
        title = "选择学习目标",
        onBack = { onAction(LearningTargetAction.BackRequested) },
        onExit = null, progress = null, backEnabled = !busy,
        modifier = modifier.testTag("learning_targets_page"),
        tutorBesideTask = true,
        footerModifier = Modifier.testTag("learning_targets_footer"),
        footer = {
            if (state.targets.isNotEmpty()) Text(
                "已选 ${state.selectedTargetIds.size} / ${state.targets.size}",
                Modifier.padding(end = 6.dp).testTag("learning_targets_count"),
                fontFamily = EditorialFont.Serif, fontSize = 13.sp, color = RlColor.Secondary,
            )
            if (state.targets.isNotEmpty()) SheetAction("全部取消", { onAction(LearningTargetAction.ClearAllRequested) },
                Modifier.testTag("learning_targets_clear"), !busy && state.selectedTargetIds.isNotEmpty(), false)
            SheetAction("继续", { onAction(LearningTargetAction.ContinueRequested) },
                Modifier.testTag("learning_targets_continue"), !busy && state.continueEnabled, true)
        },
    ) {
        val readableWidth = maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f)
        key(sentence?.unitId, state.selectedCandidateIds[sentence?.unitId]) {
            val scroll = rememberScrollState()
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (state.generating || state.generationFailed) TargetGenerationStatus(state.generating)
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(scroll).padding(end = 10.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().testTag("learning_targets_header")) {
                            if (focusCount > 1) {
                                val chapter = state.chapters.indexOfFirst { draft ->
                                    draft.sentences.any { it.unitId == sentence?.unitId }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (chapter >= 0 && state.chapters.size > 1) Text(
                                        "第 ${chapter + 1} 章", Modifier.testTag("formation_chapter_badge"),
                                        color = RlColor.Secondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("重点句 ${state.focusSentenceIndex + 1} / $focusCount",
                                        color = RlColor.TextSecondary, fontSize = 12.sp)
                                }
                            }
                            LearningSentencePanel(state, onAction, sideBySide = readableWidth >= 560.dp)
                        }
                        LearningTargetCards(state, onAction, columns = when {
                            readableWidth >= 680.dp -> 3
                            readableWidth >= 400.dp -> 2
                            else -> 1
                        })
                        AdditionalExpressionSection(state, onAction, readableWidth >= 360.dp)
                    }
                    if (scroll.maxValue > 0) LearningOverflowScrollbar(scroll, Modifier.align(Alignment.CenterEnd))
                }
            }
        }
    }
}

@Composable
private fun TargetGenerationStatus(generating: Boolean) {
    Row(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
            .then(if (generating) Modifier.testTag("learning-target-generation-loading") else Modifier),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (generating) {
            CircularProgressIndicator(Modifier.size(16.dp), color = RlColor.Secondary, strokeWidth = 2.dp)
            Text("正在生成学习目标…", color = RlColor.Secondary, fontSize = 13.sp)
        } else {
            Text("学习目标生成失败", color = RlColor.Error, fontSize = 13.sp)
            Text("再点一次试试。", color = RlColor.TextSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun LearningSentencePanel(
    state: LearningTargetUiState,
    onAction: (LearningTargetAction) -> Unit,
    sideBySide: Boolean,
) {
    val sentence = state.currentSentence ?: return
    val selected = state.selectedCandidateIds[sentence.unitId]
    val english = sentence.candidates.firstOrNull { it.candidateId == selected }?.textEn.orEmpty()
    val original: @Composable (Modifier) -> Unit = { modifier ->
        HighlightedEnglishSentence(
            english, sentence.unitId, state.currentTargets, state.selectedTargetIds,
            sentence.wordExpressions(selected), !state.generating && !state.submitting, onAction,
            modifier.testTag("learning_targets_english"),
        )
    }
    val translation: @Composable (Modifier) -> Unit = { modifier ->
        Text(sentence.textZh, modifier.testTag("learning_targets_chinese"),
            color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 15.sp, lineHeight = 21.sp)
    }
    val panel = Modifier.fillMaxWidth().testTag("learning_targets_sentence").padding(vertical = 2.dp)
    if (sideBySide) Row(panel.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        original(Modifier.weight(1.4f))
        Box(Modifier.width(1.dp).fillMaxHeight().background(FamiliarRule))
        translation(Modifier.weight(1f))
    } else Column(panel, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        original(Modifier.fillMaxWidth())
        translation(Modifier.fillMaxWidth())
    }
}

@Composable
private fun HighlightedEnglishSentence(
    english: String,
    sentenceId: String,
    targets: List<LearningTarget>,
    selectedTargetIds: Set<String>,
    expressions: List<QueryableExpression>,
    enabled: Boolean,
    onAction: (LearningTargetAction) -> Unit,
    modifier: Modifier,
) {
    val marked = remember(english, sentenceId, targets, selectedTargetIds) {
        targets.filter { it.targetId in selectedTargetIds && (it.type != LearningTargetType.PATTERN || it.sourceEvidence != null) }.mapNotNull { target ->
            val literal = target.sourceEvidence?.surfaceForm
                ?: target.display.substringBefore(" + ").takeIf { english.contains(it, ignoreCase = true) }
                ?: target.structureParts.firstOrNull { english.contains(it, ignoreCase = true) }
                ?: return@mapNotNull null
            val evidence = target.sourceEvidence
            val start = if (evidence != null) {
                if (target.unitId != sentenceId || evidence.startUtf16 < 0 || evidence.endUtf16 > english.length ||
                    evidence.endUtf16 <= evidence.startUtf16 ||
                    !english.substring(evidence.startUtf16, evidence.endUtf16).equals(evidence.surfaceForm, ignoreCase = true)) return@mapNotNull null
                evidence.startUtf16
            } else english.indexOf(literal, ignoreCase = true)
            if (start < 0) null else Triple(start, start + literal.length, target.type)
        }
    }
    var layout by remember(english, sentenceId) { mutableStateOf<TextLayoutResult?>(null) }
    val text = buildAnnotatedString {
        append(english)
        expressions.forEach { expression ->
            val start = expression.expressionId.substringAfter("word:").toIntOrNull() ?: return@forEach
            val end = min(length, start + expression.display.length)
            if (start !in 0 until end) return@forEach
            addLink(
                LinkAnnotation.Clickable(
                    tag = expression.expressionId,
                    styles = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.None)),
                ) {
                    if (enabled) {
                        val existing = targets.firstOrNull { target ->
                            target.unitId == sentenceId && target.type != LearningTargetType.PATTERN &&
                                target.sourceEvidence?.let { it.startUtf16 == start && it.endUtf16 == end } == true
                        }
                        if (existing != null) onAction(LearningTargetAction.TargetToggled(existing.targetId))
                        else onAction(LearningTargetAction.ExpressionRequested(sentenceId, expression.expressionId))
                    }
                },
                start, end,
            )
        }
        marked.filter { (_, _, type) -> type == LearningTargetType.WORD }.forEach { (start, end, type) ->
            addStyle(
                SpanStyle(
                    color = targetAccent(type),
                    fontWeight = FontWeight.SemiBold,
                ),
                start,
                end,
            )
        }
    }
    Text(
        text,
        modifier.drawBehind {
            val result = layout ?: return@drawBehind
            marked.forEach { (start, end, type) ->
                val underlineOffset = when (type) {
                    LearningTargetType.WORD -> 2.dp
                    LearningTargetType.FIXED_EXPRESSION -> 4.5.dp
                    LearningTargetType.PATTERN -> 7.dp
                }.toPx()
                var current = start
                while (current < end && current < result.layoutInput.text.length) {
                    val line = result.getLineForOffset(current)
                    val lineEnd = min(end, result.getLineEnd(line, visibleEnd = true))
                    if (lineEnd > current) {
                        val first = result.getBoundingBox(current)
                        val last = result.getBoundingBox(lineEnd - 1)
                        val y = result.getLineBaseline(line) + underlineOffset
                        drawLine(
                            color = targetAccent(type),
                            start = Offset(first.left, y),
                            end = Offset(last.right, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    current = max(current + 1, lineEnd)
                }
            }
        },
        onTextLayout = { layout = it },
        color = RlColor.Ink,
        fontFamily = EditorialFont.English,
        fontSize = 17.sp,
        lineHeight = 26.sp,
        letterSpacing = (-.1).sp,
    )
}

@Composable
private fun LearningTargetCards(state: LearningTargetUiState, onAction: (LearningTargetAction) -> Unit, columns: Int) {
    val targets = state.currentTargets
    if (targets.isEmpty()) {
        if (LocalTutor.current == null) Text("点选原句里的词，就能加入练习。", Modifier.testTag("learning_targets_empty"),
            color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 21.sp)
        return
    }
    val count = min(columns, targets.size)
    targets.chunked(count).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { target ->
                LearningTargetCard(target, target.targetId in state.selectedTargetIds,
                    !state.generating && !state.submitting, onAction, Modifier.weight(1f).fillMaxHeight())
            }
            repeat(count - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun LearningTargetCard(
    target: LearningTarget,
    selected: Boolean,
    enabled: Boolean,
    onAction: (LearningTargetAction) -> Unit,
    modifier: Modifier,
) {
    val accent = targetAccent(target.type)
    val shape = RoundedCornerShape(6.dp)
    val prefix = "learning_target_${target.targetId}"
    Column(
        modifier.testTag(prefix)
            .background(if (selected) accent.copy(alpha = .055f) else Color.Transparent, shape)
            .border(1.dp, if (selected) accent.copy(alpha = .35f) else FamiliarRule, shape)
            .toggleable(selected, enabled, Role.Checkbox) { onAction(LearningTargetAction.TargetToggled(target.targetId)) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(end = 6.dp)) {
                LearningRibbon(targetLabel(target.type),
                    Modifier.heightIn(min = 26.dp).testTag("${prefix}_ribbon"), accent,
                    textModifier = Modifier.testTag("${prefix}_category"))
            }
            SelectionMark(selected, accent)
        }
        Text(target.display, Modifier.testTag("${prefix}_display"), color = accent,
            fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp)
        Text(target.explanationZh, Modifier.testTag("${prefix}_explanation"),
            color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 19.sp)
        target.candidateExample?.let { example ->
            Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).height(1.dp).background(FamiliarRule))
            Text("例  ${example.textEn}", Modifier.testTag("${prefix}_example_en"),
                color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 18.sp)
            Text(example.textZh, Modifier.testTag("${prefix}_example_zh"),
                color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 12.sp, lineHeight = 18.sp)
        } ?: Text("暂未提供候选例句。", color = RlColor.TextSecondary,
            fontFamily = EditorialFont.Serif, fontSize = 12.sp, lineHeight = 18.sp)
        if (target.structureParts.isNotEmpty()) {
            val structure = target.structureParts.map { it.trim(' ', '+', '＋') }
                .filter(String::isNotBlank).joinToString(" + ")
            if (structure.isNotEmpty()) Text("结构：$structure", Modifier.testTag("${prefix}_structure"),
                color = RlColor.TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
        }
        if (target.relatedVocabulary.isNotEmpty()) {
            Text("相关生词：${target.relatedVocabulary.joinToString("、")}", Modifier.testTag("${prefix}_related"),
                color = RlColor.TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            val items = target.relatedVocabularyItems.orEmpty().associateBy { it.itemRef }
            val currentItems = target.relatedVocabularyItemRefs.orEmpty().mapNotNull { ref ->
                items[ref]?.takeIf { it.unitId == target.unitId }
            }
            if (currentItems.isEmpty()) {
                Text("暂未提供关联词的本句词义说明。", color = RlColor.TextSecondary,
                    fontFamily = EditorialFont.Serif, fontSize = 12.sp, lineHeight = 18.sp)
            } else currentItems.forEach { item ->
                Text("${item.display}：${item.senseZh}", Modifier.fillMaxWidth(), color = RlColor.Ink,
                    fontFamily = EditorialFont.Serif, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun SelectionMark(selected: Boolean, accent: Color) {
    Box(
        Modifier.size(22.dp).then(
            if (selected) Modifier.background(accent, CircleShape)
            else Modifier.border(1.dp, accent, CircleShape),
        ),
        contentAlignment = Alignment.Center,
    ) { if (selected) Icon(Icons.Rounded.Check, "已选择", tint = Color.White, modifier = Modifier.size(16.dp)) }
}

@Composable
private fun AdditionalExpressionSection(state: LearningTargetUiState, onAction: (LearningTargetAction) -> Unit, wide: Boolean) {
    val expressions = state.currentExpressions
    if (expressions.isEmpty()) return
    Text("其他可添加词或词组", color = RlColor.Ink, fontFamily = EditorialFont.Serif,
        fontWeight = FontWeight.Bold, fontSize = 14.sp)
    expressions.chunked(if (wide) 2 else 1).forEach { group ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            group.forEach { expression ->
                Row(
                    Modifier.weight(1f).heightIn(min = 44.dp).border(1.dp, FamiliarRule, RoundedCornerShape(5.dp))
                        .testTag("learning_expression_${expression.expressionId}")
                        .clickable(enabled = !state.generating && !state.submitting, role = Role.Button) {
                            onAction(LearningTargetAction.ExpressionRequested(expression.unitId, expression.expressionId))
                        }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Add, null, tint = RlColor.Secondary, modifier = Modifier.size(18.dp))
                    Column(Modifier.weight(1f).padding(start = 6.dp)) {
                        Text(expression.display, color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                            fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp)
                        expression.explanationZh?.takeIf(String::isNotBlank)?.let {
                            Text(it, color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif,
                                fontSize = 12.sp, lineHeight = 17.sp)
                        }
                    }
                }
            }
            if (wide && group.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

private fun targetAccent(type: LearningTargetType) = when (type) {
    LearningTargetType.WORD -> RlColor.Secondary
    LearningTargetType.FIXED_EXPRESSION -> RlColor.NoteAccent
    LearningTargetType.PATTERN -> RlColor.ActionVivid
}

private fun targetLabel(type: LearningTargetType) = when (type) {
    LearningTargetType.WORD -> "词义"
    LearningTargetType.FIXED_EXPRESSION -> "固定搭配"
    LearningTargetType.PATTERN -> "句式"
}
