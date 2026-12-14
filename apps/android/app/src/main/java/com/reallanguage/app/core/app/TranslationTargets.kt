package com.reallanguage.app.core.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.*
import com.reallanguage.app.feature.formation.domain.*
import com.reallanguage.app.feature.formation.presentation.*

@Composable
private fun TranslationStudyPage(
    title: String, pageTag: String, backTag: String, busy: Boolean, back: () -> Unit,
    sentence: EnglishSentenceDraft, selected: String?,
    english: @Composable (String) -> AnnotatedString,
    content: @Composable ColumnScope.(Boolean) -> Unit,
) {
    val pair = TranslationPair(sentence.candidates.firstOrNull { it.candidateId == selected }?.textEn.orEmpty(), sentence.textZh)
    RlPaperBackground(Modifier.testTag(pageTag), showCornerCollage = false) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val compact = maxHeight < 400.dp || maxWidth < 700.dp
            val bandHeight = (maxHeight * .18f).coerceIn(55.dp, 88.dp)
            Column(Modifier.fillMaxSize().padding(horizontal = (maxWidth * .031f).coerceIn(12.dp, 42.dp))) {
                EditorialPageHeader(title, back, Modifier.height(if (compact) 50.dp else 63.dp),
                    backEnabled = !busy, backTestTag = backTag)
                TranslationBand(pair, compact, Modifier.fillMaxWidth().height(bandHeight),
                    Modifier.testTag(pageTag.removeSuffix("_page") + "_chinese")) { modifier, font, line ->
                    Text(english(pair.english), modifier.testTag(pageTag.removeSuffix("_page") + "_english"),
                        fontFamily = EditorialFont.Serif, color = RlColor.Ink, fontSize = font.sp, lineHeight = line.sp)
                }
                Spacer(Modifier.height(if (compact) 6.dp else 14.dp))
                content(compact)
            }
        }
    }
}

// Some analyses include the separator in the following slot, others as its own part.
// Only normalize the display. The original parts are used when confirming the chapter.
internal fun displayTargetStructure(parts: List<String>): String =
    parts.map { it.trim().trimStart('+', '＋').trim().removeSuffix(" +").removeSuffix(" ＋").trimEnd() }
        .filter(String::isNotEmpty)
        .joinToString(" + ")

@Composable
private fun StudyPaper(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier) {
        Image(painterResource(R.drawable.rl_practice_paper), null, Modifier.matchParentSize()
            .graphicsLayer { scaleX = 1.035f; scaleY = 1.055f }, contentScale = ContentScale.FillBounds)
        Column(Modifier.fillMaxSize().padding(horizontal = 17.dp, vertical = 10.dp)
            .scrollableExplanation(), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically), content = content)
    }
}

@Composable
private fun LearningTarget.Category() {
    when (type) {
        LearningTargetType.WORD -> DeskTape("单词", TranslationBlue)
        LearningTargetType.FIXED_EXPRESSION -> DeskTape("固定搭配", TranslationSage)
        LearningTargetType.PATTERN -> DeskTape("句式", TranslationRed)
    }
}

@Composable
internal fun TranslationTargets(state: LearningTargetUiState, onAction: (LearningTargetAction) -> Unit) {
    val sentence = state.currentSentence ?: return
    val selected = state.selectedCandidateIds[sentence.unitId]
    val cards = state.currentTargets
    val chosen = state.selectedTargetIds
    val busy = state.generating || state.submitting
    var extras by remember { mutableStateOf(false) }
    val request: (QueryableExpression) -> Unit = {
        if (!busy) onAction(LearningTargetAction.ExpressionRequested(sentence.unitId, it.expressionId))
    }
    TranslationStudyPage("选择学习目标", "learning_targets_page", "learning_targets_back", busy,
        { onAction(LearningTargetAction.BackRequested) }, sentence, selected, { text ->
            buildAnnotatedString {
                append(text)
                cards.filter { it.targetId in chosen }.forEach { card ->
                    val marked = card.sourceEvidence?.let { it.startUtf16 until it.endUtf16 }
                        ?: text.translationTermRange(card.display)
                    fun mark(range: IntRange?): Boolean {
                        if (range == null || range.first < 0 || range.last >= text.length || range.isEmpty() ||
                            text.removeRange(range).none(Char::isLetterOrDigit)) return false
                        addStyle(SpanStyle(background = Color(0xFFEFDCAD)), range.first, range.last + 1)
                        return true
                    }
                    if (!mark(marked) && card.type == LearningTargetType.PATTERN) {
                        val related = card.relatedVocabularyItems.orEmpty().filter {
                            it.itemRef in card.relatedVocabularyItemRefs.orEmpty() && it.unitId == card.unitId
                        }.maxByOrNull { it.display.length }
                        if (!mark(related?.sourceEvidence?.let { it.startUtf16 until it.endUtf16 })) {
                            card.structureParts.sortedByDescending { it.length }.any { mark(text.translationTermRange(it)) }
                        }
                    }
                }
                if (!busy) sentence.wordExpressions(selected).forEach { word ->
                    val start = word.expressionId.substringAfter(':').toInt()
                    addLink(LinkAnnotation.Clickable(word.expressionId,
                        TextLinkStyles(style = SpanStyle(color = RlColor.Ink, textDecoration = TextDecoration.None))) {
                        request(word)
                    }, start, start + word.display.length)
                }
            }
        }) { compact ->
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val columns = if (maxWidth >= 590.dp) 3 else 2
            val height = maxHeight.coerceAtLeast(146.dp)
            if (cards.isEmpty()) Text("点选英文中的词，添加学习目标", Modifier.align(Alignment.Center)
                .testTag("learning_targets_empty"), color = RlColor.TextMuted, fontFamily = EditorialFont.Serif)
            else Column(Modifier.fillMaxSize().scrollableExplanation(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                cards.chunked(columns).forEach { group ->
                    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 19.dp)) {
                        group.forEach { target -> key(target.targetId) {
                            val checked = target.targetId in chosen
                            StudyPaper(Modifier.weight(1f).fillMaxHeight().testTag("learning_target_" + target.targetId)
                                .toggleable(value = checked, enabled = !busy, role = Role.Checkbox) {
                                    onAction(LearningTargetAction.TargetToggled(target.targetId))
                                }) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    target.Category()
                                    Spacer(Modifier.weight(1f))
                                    Box(Modifier.size(23.dp).border(1.dp, if (checked) TranslationSage else TranslationRule, CircleShape)
                                        .background(if (checked) TranslationSage else Color.Transparent, CircleShape),
                                        contentAlignment = Alignment.Center) {
                                        if (checked) Icon(Icons.Outlined.Check, null, Modifier.size(17.dp), tint = TranslationCream)
                                    }
                                }
                                Text(target.display, color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                                    fontWeight = FontWeight.Bold, fontSize = if (compact) 19.sp else 23.sp, lineHeight = if (compact) 24.sp else 29.sp)
                                Text(target.explanationZh, color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                                    fontSize = if (compact) 14.sp else 16.sp, lineHeight = if (compact) 19.sp else 22.sp)
                                target.candidateExample?.let { example ->
                                    Text(example.textEn, color = RlColor.TextMuted, fontFamily = EditorialFont.Serif,
                                        fontSize = if (compact) 14.sp else 16.sp, lineHeight = if (compact) 19.sp else 22.sp)
                                    Text(example.textZh, color = RlColor.TextMuted, fontFamily = EditorialFont.Serif,
                                        fontSize = 13.sp, lineHeight = 18.sp)
                                }
                                val structure = displayTargetStructure(target.structureParts)
                                if (structure.isNotBlank() && structure != target.display) {
                                    Text(structure, color = TranslationBlue, fontFamily = EditorialFont.Serif,
                                        fontSize = 13.sp, lineHeight = 18.sp)
                                }
                                val related = target.relatedVocabularyItems.orEmpty().filter {
                                    it.itemRef in target.relatedVocabularyItemRefs.orEmpty() && it.unitId == target.unitId
                                }
                                if (related.isEmpty() && target.relatedVocabulary.isNotEmpty()) {
                                    Text(target.relatedVocabulary.joinToString("、"), color = TranslationBlue,
                                        fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 18.sp)
                                }
                                related.forEach {
                                    Text(it.display + "  " + it.senseZh, color = TranslationBlue, fontFamily = EditorialFont.Serif,
                                        fontSize = 13.sp, lineHeight = 18.sp)
                                }
                            }
                        } }
                        if (cards.size > columns && group.size < columns) Spacer(Modifier.weight((columns - group.size).toFloat()))
                    }
                }
            }
        }
        if (state.generating) LinearProgressIndicator(Modifier.fillMaxWidth(), color = TranslationSage)
        if (state.generationFailed) Text("没能添加这个词，请重新点选", color = TranslationRed, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 48.dp else 62.dp), verticalAlignment = Alignment.CenterVertically) {
            val all = cards.isNotEmpty() && cards.all { it.targetId in chosen }
            if (cards.isNotEmpty()) DeskAction(if (all) "全部取消" else "全选", {
                if (all) onAction(LearningTargetAction.ClearAllRequested)
                else cards.filterNot { it.targetId in chosen }.forEach { onAction(LearningTargetAction.TargetToggled(it.targetId)) }
            }, !busy, color = TranslationBlue, compact = compact)
            if (state.currentExpressions.isNotEmpty()) {
                Spacer(Modifier.width(16.dp))
                DeskAction("其他词组", { extras = true }, !busy, color = TranslationBlue, compact = compact, arrow = true)
            }
            Spacer(Modifier.weight(1f))
            Text(if (chosen.isEmpty()) "只学整句" else "已选 " + chosen.size + " 项",
                color = RlColor.TextMuted, fontFamily = EditorialFont.Serif, fontSize = 14.sp)
            Spacer(Modifier.width(14.dp))
            DeskAction("下一步", { onAction(LearningTargetAction.ContinueRequested) },
                !busy && state.continueEnabled, color = TranslationCream, background = TranslationRed,
                arrow = true, compact = compact, modifier = Modifier.testTag("learning_targets_continue"))
        }
    }
    if (extras) Dialog(onDismissRequest = { extras = false }) {
        Surface(color = TranslationCream, shape = RoundedCornerShape(9.dp)) {
            Column(Modifier.widthIn(max = 500.dp).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("其他可添加词或词组", Modifier.weight(1f), fontFamily = EditorialFont.Serif,
                        fontWeight = FontWeight.Bold, fontSize = 18.sp, color = RlColor.Ink)
                    IconButton({ extras = false }) { Icon(Icons.Outlined.Close, "关闭") }
                }
                Column(Modifier.scrollableExplanation()) {
                    state.currentExpressions.forEach { expression ->
                        HorizontalDivider(color = TranslationRule)
                        Text(listOfNotNull(expression.display, expression.explanationZh).joinToString("    "),
                            Modifier.fillMaxWidth().clickable { extras = false; request(expression) }.padding(vertical = 13.dp),
                            color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TranslationConfirmationPage(state: FinalFixUiState, onAction: (FinalFixAction) -> Unit) {
    val sentence = state.chapters.flatMap { it.sentences }.single { it.isFocus }
    val back = { onAction(FinalFixAction.BackRequested) }
    TranslationStudyPage("确认并固定", "final_fix_page", "final_fix_back", state.submitting, back, sentence,
        state.selectedCandidateIds[sentence.unitId], { AnnotatedString(it) }) { compact ->
        StudyPaper(Modifier.fillMaxWidth().weight(1f)) {
            if (state.selectedTargets.isEmpty()) Text("只学整句", Modifier.align(Alignment.CenterHorizontally),
                color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 18.sp)
            state.selectedTargets.forEachIndexed { index, target ->
                if (index != 0) HorizontalDivider(color = TranslationRule)
                Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 41.dp else 59.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.width(92.dp)) { target.Category() }
                    Text(target.display, Modifier.weight(.52f), color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                        fontWeight = FontWeight.Bold, fontSize = if (compact) 17.sp else 21.sp, lineHeight = if (compact) 23.sp else 28.sp)
                    Text(target.explanationZh, Modifier.weight(.48f), color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End, fontSize = if (compact) 14.sp else 16.sp,
                        lineHeight = if (compact) 19.sp else 23.sp)
                }
            }
        }
        if (state.submitting) LinearProgressIndicator(Modifier.fillMaxWidth(), color = TranslationSage)
        if (state.fixFailed) Text("暂时无法固定，请重试", color = TranslationRed, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 48.dp else 62.dp), verticalAlignment = Alignment.CenterVertically) {
            DeskAction("调整学习目标", back, !state.submitting, color = TranslationBlue, arrow = true, compact = compact)
            Spacer(Modifier.weight(1f))
            DeskAction("确认并固定", { onAction(FinalFixAction.ConfirmRequested) }, state.confirmEnabled && !state.submitting,
                color = TranslationCream, background = TranslationRed, arrow = true, compact = compact,
                modifier = Modifier.testTag("final_fix_confirm"))
        }
    }
}
