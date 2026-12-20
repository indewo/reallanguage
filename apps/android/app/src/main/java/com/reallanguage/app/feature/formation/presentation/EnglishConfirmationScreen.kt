package com.reallanguage.app.feature.formation.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.formation.domain.EnglishCandidate
import com.reallanguage.app.feature.formation.domain.EnglishSentenceDraft
import com.reallanguage.app.feature.learning.presentation.LearningOverflowScrollbar
import com.reallanguage.app.feature.learning.presentation.SheetAction
import com.reallanguage.app.feature.learning.presentation.StudySheet

@Composable
fun EnglishConfirmationScreen(
    state: EnglishConfirmationUiState,
    onAction: (EnglishConfirmationAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val back = { onAction(EnglishConfirmationAction.BackRequested) }
    StudySheet(
        title = "确认英语表达",
        onBack = back,
        backEnabled = !state.submitting,
        modifier = modifier,
        progress = null,
        onExit = null,
        tutorBesideTask = true,
        footerModifier = Modifier.testTag("english_confirmation_acceptance"),
        footer = {
            SheetAction("返回重点句选择", back, Modifier.widthIn(min = 146.dp).testTag("english_confirmation_back"),
                enabled = !state.submitting, primary = false)
            SheetAction("继续选择学习目标", { onAction(EnglishConfirmationAction.ContinueRequested) },
                Modifier.testTag("english_confirmation_continue"),
                enabled = state.continueEnabled && !state.submitting, primary = true)
        },
    ) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().padding(end = 6.dp).testTag("english_confirmation_ledger").verticalScroll(scroll)) {
            state.chapters.forEachIndexed { chapterIndex, chapter ->
                if (state.chapters.size > 1) {
                    FormationChapterBadge("第 ${chapterIndex + 1} 章", compact = true)
                }
                chapter.sentences.forEachIndexed { index, sentence ->
                    if (index > 0) HorizontalDivider(color = RlColor.Border.copy(alpha = .72f))
                    ConfirmationLedgerRow(sentence, state, onAction)
                }
            }
        }
        if (scroll.maxValue > 0) LearningOverflowScrollbar(scroll, Modifier.align(Alignment.CenterEnd))
    }
}

@Composable
private fun ConfirmationLedgerRow(
    sentence: EnglishSentenceDraft,
    state: EnglishConfirmationUiState,
    onAction: (EnglishConfirmationAction) -> Unit,
) {
    val alternatives = sentence.candidates.size > 1
    Column(Modifier.fillMaxWidth().testTag("english_confirmation_sentence_${sentence.unitId}").padding(vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (alternatives) Text("中文原句", color = RlColor.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            Text(sentence.textZh, Modifier.weight(1f),
                color = if (sentence.isFocus) RlColor.ActionVivid else RlColor.TextSecondary,
                fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 20.sp)
        }
        if (alternatives) {
            BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
                val density = LocalDensity.current
                val paired = sentence.candidates.size == 2 && maxWidth >= 372.dp * density.fontScale.coerceAtLeast(1f)
                val choice: @Composable (Int, EnglishCandidate, Modifier) -> Unit = { index, candidate, modifier ->
                    CandidateChoiceCard(
                        index, candidate.textEn,
                        selected = state.selectedCandidateIds[sentence.unitId] == candidate.candidateId,
                        enabled = !state.submitting,
                        modifier = modifier.testTag("english_candidate_${sentence.unitId}_${candidate.candidateId}"),
                        onClick = { onAction(EnglishConfirmationAction.CandidateSelected(sentence.unitId, candidate.candidateId)) },
                    )
                }
                if (paired) {
                    // Use equal physical widths; let the longer option determine their common height.
                    val width = with(density) { ((constraints.maxWidth - 8.dp.roundToPx()) / 2).toDp() }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        sentence.candidates.forEachIndexed { index, candidate ->
                            choice(index, candidate, Modifier.width(width).fillMaxHeight())
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sentence.candidates.forEachIndexed { index, candidate ->
                            choice(index, candidate, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        } else {
            sentence.candidates.singleOrNull()?.let { candidate ->
            Text(candidate.textEn, color = RlColor.Ink, fontFamily = EditorialFont.English,
                    fontWeight = if (sentence.isFocus) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 16.sp, lineHeight = 22.sp)
            }
        }
    }
}

@Composable
private fun CandidateChoiceCard(
    index: Int,
    text: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        color = if (selected) RlColor.SecondaryContainer.copy(alpha = .55f) else RlColor.Background.copy(alpha = .5f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (selected) RlColor.Secondary else RlColor.Border),
    ) {
        Column(Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RadioButton(selected, onClick = null, enabled = enabled, colors = RadioButtonDefaults.colors(
                    selectedColor = RlColor.Secondary, unselectedColor = RlColor.BorderStrong))
                Text("表达 ${index + 1}", color = if (selected) RlColor.Secondary else RlColor.TextSecondary,
                    fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Text(text, color = RlColor.Ink, fontFamily = EditorialFont.English, fontSize = 15.sp, lineHeight = 21.sp)
        }
    }
}
