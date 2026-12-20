package com.reallanguage.app.feature.formation.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.formation.domain.LearningTarget
import com.reallanguage.app.feature.formation.domain.LearningTargetType
import com.reallanguage.app.feature.learning.presentation.FamiliarRule
import com.reallanguage.app.feature.learning.presentation.LearningRibbon
import com.reallanguage.app.feature.learning.presentation.SheetAction
import com.reallanguage.app.feature.learning.presentation.StudySheet
import kotlinx.coroutines.launch

@Composable
fun FinalFixScreen(
    state: FinalFixUiState,
    onAction: (FinalFixAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val back = { onAction(FinalFixAction.BackRequested) }
    StudySheet(
        title = stringResource(R.string.final_fix_title),
        onBack = back, onExit = null, progress = null, backEnabled = !state.submitting,
        modifier = modifier.testTag("final_fix_page"),
        tutorBesideTask = true,
        footer = {
            SheetAction("返回修改", back, Modifier.widthIn(min = 146.dp).testTag("final_fix_back"),
                !state.submitting, false)
            SheetAction(stringResource(if (state.submitting) R.string.final_fix_submitting else R.string.final_fix_confirm),
                { onAction(FinalFixAction.ConfirmRequested) }, Modifier.testTag("final_fix_confirm"),
                state.confirmEnabled && !state.submitting, true)
        },
    ) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val split = maxWidth >= 388.dp * scale && maxHeight >= (if (state.fixFailed) 172.dp else 130.dp) * scale
        // Stacked mode needs one shared scroll. Independent scrolling only makes sense for adjacent documents.
        Column(
            Modifier.fillMaxSize().then(if (split) Modifier else Modifier.verticalScroll(rememberScrollState())),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (state.fixFailed) Text(stringResource(R.string.final_fix_failed), color = RlColor.Error,
                fontSize = 13.sp, lineHeight = 19.sp)
            FinalFixSummary(
                state.chapters.sumOf { chapter -> chapter.sentences.count { it.isFocus } },
                state.chapters.size,
                Modifier.fillMaxWidth(),
            )
            if (split) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FinalSentenceDocument(state, Modifier.weight(1.2f).fillMaxHeight(), scrollable = true)
                    Box(Modifier.width(1.dp).fillMaxHeight().background(FamiliarRule))
                    FinalTargetDocument(state.selectedTargets, Modifier.weight(1f).fillMaxHeight(), scrollable = true)
                }
            } else {
                FinalSentenceDocument(state, Modifier.fillMaxWidth())
                DividerLine()
                FinalTargetDocument(state.selectedTargets, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun FinalFixSummary(focusCount: Int, chapterCount: Int, modifier: Modifier) {
    Text(
        buildAnnotatedString {
            append(focusCount.toString())
            addStyle(SpanStyle(color = RlColor.ActionVivid), 0, length)
            append(" 个重点句  ·  ")
            val chapterStart = length
            append(chapterCount.toString())
            addStyle(SpanStyle(color = RlColor.ActionVivid), chapterStart, length)
            append(" 个章节")
        },
        modifier.testTag("final_fix_summary"), color = RlColor.Ink,
        fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 20.sp,
    )
}

@Composable
private fun FinalSentenceDocument(state: FinalFixUiState, modifier: Modifier, scrollable: Boolean = false) {
    val sentences = state.chapters.flatMap { it.sentences }
    FinalDocumentPanel("英语表达", "final_fix_sentences", modifier, scrollable) {
        sentences.forEachIndexed { index, sentence ->
            val english = sentence.candidates.firstOrNull {
                it.candidateId == state.selectedCandidateIds[sentence.unitId]
            }?.textEn.orEmpty()
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (sentences.size > 1) Box(
                    Modifier.size(22.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)).background(if (sentence.isFocus) RlColor.Primary else RlColor.DisabledContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("${index + 1}", color = Color.White, fontSize = 11.sp, lineHeight = 14.sp) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        buildAnnotatedString {
                            append(english)
                            if (sentence.isFocus) state.selectedTargets.filter { it.unitId == sentence.unitId }.forEach { target ->
                                val expression = target.display.trim()
                                if (expression.isNotEmpty()) {
                                    // Only literal whole expressions are known here. Never infer an inflection or placeholder span.
                                    Regex("(?<![\\p{L}\\p{N}_'’\\-])${Regex.escape(expression)}(?![\\p{L}\\p{N}_'’\\-])", RegexOption.IGNORE_CASE)
                                        .findAll(english).forEach { match ->
                                            addStyle(SpanStyle(color = RlColor.ActionVivid), match.range.first, match.range.last + 1)
                                        }
                                }
                            }
                        },
                        color = RlColor.Ink,
                        fontFamily = EditorialFont.English,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        letterSpacing = 0.sp,
                    )
                    Text(sentence.textZh, color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = 0.sp)
                }
            }
            if (index < sentences.lastIndex) DividerLine()
        }
    }
}

@Composable
private fun FinalTargetDocument(targets: List<LearningTarget>, modifier: Modifier, scrollable: Boolean = false) {
    FinalDocumentPanel("学习目标", "final_fix_targets", modifier, scrollable) {
        if (targets.isEmpty()) {
            Text(stringResource(R.string.final_fix_sentence_learning_only), color = RlColor.TextSecondary,
                fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 20.sp)
        } else {
            targets.forEachIndexed { index, target ->
                val accent = when (target.type) {
                    LearningTargetType.WORD -> RlColor.Secondary
                    LearningTargetType.FIXED_EXPRESSION -> RlColor.NoteAccent
                    LearningTargetType.PATTERN -> RlColor.ActionVivid
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(target.display, color = accent, fontFamily = EditorialFont.Serif,
                        fontSize = 15.sp, lineHeight = 21.sp)
                    Text(target.explanationZh, color = RlColor.TextSecondary,
                        fontFamily = EditorialFont.Serif, fontSize = 12.sp, lineHeight = 18.sp)
                }
                if (index < targets.lastIndex) DividerLine()
            }
        }
    }
}

@Composable
private fun FinalDocumentPanel(
    title: String, tag: String, modifier: Modifier, scrollable: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var viewport by remember { mutableIntStateOf(0) }
    Column(modifier.testTag(tag), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
            LearningRibbon(title, Modifier.weight(1f, fill = false), RlColor.Secondary)
            if (scrollable) {
                if (scroll.canScrollBackward) IconButton(
                    onClick = { scope.launch { scroll.animateScrollBy(-viewport * .8f) } },
                    modifier = Modifier.size(34.dp).testTag("${tag}_up"),
                ) { Icon(Icons.Rounded.ArrowDropUp, "向上查看$title", tint = RlColor.Primary) }
                if (scroll.canScrollForward) IconButton(
                    onClick = { scope.launch { scroll.animateScrollBy(viewport * .8f) } },
                    modifier = Modifier.size(34.dp).testTag("${tag}_down"),
                ) { Icon(Icons.Rounded.ArrowDropDown, "向下查看$title", tint = RlColor.Primary) }
            }
        }
        Column(if (scrollable) Modifier.weight(1f).fillMaxWidth()
            .onSizeChanged { viewport = it.height }.verticalScroll(scroll).testTag("${tag}_scroll")
            else Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
    }
}

@Composable
private fun DividerLine() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(FamiliarRule))
}
