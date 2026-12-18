package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Color
import com.reallanguage.app.core.designsystem.RlFont
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.reallanguage.app.feature.learning.domain.ChapterArchiveSummary
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import com.reallanguage.app.core.designsystem.EditorialFont
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.learning.domain.ChapterResultCategory
import com.reallanguage.app.feature.learning.domain.ChapterResultSummaryItem

@Composable
fun ChapterResultScreen(state: ChapterResultUiState, onAction: (ChapterResultAction) -> Unit) {
    val summary = state.summary
    val pending = summary?.items.orEmpty().filter { it.completedCount < it.totalCount ||
        it.category == ChapterResultCategory.WRONG || it.category == ChapterResultCategory.INCOMPLETE }
    ExerciseTutor(when {
        state.archiveFailed -> encouragement("本章还没保存好，点「重试」。")
        state.archiving || summary == null -> waitingHint("正在保存这一章的练习记录。")
        summary.reinforcementItems.isNotEmpty() || pending.isNotEmpty() ->
            encouragement("右边列出的内容，下次可以再练练。")
        summary.hasNextChapter -> ExerciseHint("点「进入下一章」，选接下来练哪章。")
        summary.shortened -> ExerciseHint("这次的练习已保存，可以返回首页。")
        else -> praise("这一章练完了！辛苦了。")
    })
    StudySheet(stringResource(R.string.chapter_result_title), onBack = null, onExit = null, progress = null,
        footerModifier = Modifier.testTag("chapter-result-footer"), footer = {
            if (!state.archiving) {
                when {
                    state.archiveFailed -> LearningAction(stringResource(R.string.read_speak_retry),
                        { onAction(ChapterResultAction.RetryArchiveRequested) }, primary = true)
                    summary?.hasNextChapter == true -> {
                        LearningAction(stringResource(R.string.chapter_result_later), { onAction(ChapterResultAction.LearnLaterRequested) })
                        LearningAction(stringResource(R.string.chapter_result_next_chapter),
                            { onAction(ChapterResultAction.EnterNextChapterRequested) }, primary = true)
                    }
                    summary != null -> LearningAction(stringResource(R.string.review_return_home),
                        { onAction(ChapterResultAction.ReturnHomeRequested) }, primary = true)
                }
            }
        }) {
        ChapterTutorBody(Modifier.fillMaxSize()) {
            val scale = LocalDensity.current.fontScale
            val guided = LocalTutor.current != null
            val area = Modifier.fillMaxSize().testTag("chapter-result-summary")
            when {
                state.archiving -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = Color(0xFF50664A))
                    Text(stringResource(R.string.chapter_result_archiving))
                }
                state.archiveFailed -> Text(stringResource(R.string.chapter_result_failed), Modifier.align(Alignment.Center),
                    color = RlColor.Error)
                summary != null -> if (guided && maxWidth < 425.dp * scale) {
                    Column(area.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SummaryLedger(summary, Modifier.fillMaxWidth().testTag("chapter-result-scroll-viewport"))
                        HorizontalDivider(color = RlColor.Border.copy(alpha = .6f))
                        ReviewItems(summary, pending, Modifier.fillMaxWidth().testTag("chapter-result-reinforcement-paper"))
                    }
                } else {
                    val leftFraction = if (maxWidth < 540.dp * (if (guided) scale else 1f)) .38f else .32f
                    Row(area, verticalAlignment = Alignment.CenterVertically) {
                        SummaryLedger(summary, Modifier.fillMaxHeight().fillMaxWidth(leftFraction)
                            .padding(end = if (guided) 10.dp else 16.dp).testTag("chapter-result-scroll-viewport")
                            .verticalScroll(rememberScrollState()))
                        VerticalDivider(color = RlColor.Border.copy(alpha = .6f))
                        ReviewItems(summary, pending, Modifier.weight(1f).fillMaxHeight()
                            .padding(start = if (guided) 12.dp else 22.dp).testTag("chapter-result-reinforcement-paper")
                            .verticalScroll(rememberScrollState()))
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryLedger(summary: ChapterArchiveSummary, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(Icons.Outlined.CheckCircle, null, Modifier.size(19.dp), tint = Color(0xFF50664A))
            Text(if (summary.shortened) "本次练习已归档" else "本章已完成并归档",
                color = Color(0xFF50664A), fontFamily = EditorialFont.Serif, fontSize = 16.sp,
                lineHeight = 22.sp, fontWeight = FontWeight.Bold)
        }
        summary.items.forEach { SummaryLedgerRow(it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewItems(summary: ChapterArchiveSummary, pending: List<ChapterResultSummaryItem>, modifier: Modifier) {
    // One sentence can need several skills. Keep each sense and each source sentence distinct.
    val groups = summary.reinforcementItems.distinctBy { Triple(it.sentenceId, it.capabilityType, it.targetId) }
        .groupBy { Triple(it.sentenceId, it.display, it.explanationZh) }
    Column(modifier,
        verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
        if (groups.isEmpty() && pending.isEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                StudyLabel(if (summary.shortened) "本次练习已结束" else "本章已全部完成",
                    Modifier.widthIn(max = 190.dp).testTag("chapter-result-complete-ribbon"))
                Image(painterResource(R.drawable.rl_v73_learning_archive_seal), null,
                    Modifier.width(58.dp).height(68.dp).testTag("chapter-result-complete-seal"), contentScale = ContentScale.Fit)
            }
        } else {
            Text("需要继续巩固", color = Color(0xFF435F77), fontFamily = EditorialFont.Serif,
                fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp)
            if (groups.isEmpty()) pending.forEach { Text(it.labelZh, fontSize = 18.sp, color = RlColor.Ink) }
            groups.values.forEachIndexed { index, abilities ->
                val item = abilities.first()
                if (index > 0) HorizontalDivider(color = RlColor.Border.copy(alpha = .55f))
                Column(Modifier.fillMaxWidth().testTag("chapter-reinforcement-group-${item.sentenceId}-${item.targetId}"),
                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(item.display, color = RlColor.Ink, fontFamily = RlFont.Brand, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 25.sp)
                    item.explanationZh?.takeIf(String::isNotBlank)?.let {
                        Text(it, color = RlColor.TextSecondary, fontSize = 15.sp, lineHeight = 22.sp)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        abilities.forEach { ability ->
                            reinforcementCapabilityLabel(ability.capabilityType)?.let {
                                Text(stringResource(it), Modifier.testTag("chapter-reinforcement-${ability.sentenceId}-${ability.capabilityType}-${ability.targetId}"),
                                    color = Color(0xFF50664A), fontSize = 13.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun reinforcementCapabilityLabel(capability: String): Int? = when (capability) {
    "FULL_WRITING" -> R.string.review_module_complete_writing
    "FULL_SPEAKING" -> R.string.review_module_sentence_speaking
    "SCENE_RESPONSE" -> R.string.review_module_scene_response
    "MEANING_WRITING" -> R.string.review_module_word_meaning
    "PATTERN_WRITING" -> R.string.review_module_pattern_writing
    "PATTERN_SPEAKING" -> R.string.review_module_pattern_speaking
    else -> null
}

@Composable
private fun SummaryLedgerRow(item: ChapterResultSummaryItem) {
    val countOnly = item.category == ChapterResultCategory.WRONG || item.category == ChapterResultCategory.INCOMPLETE
    val ink = if (countOnly) RlColor.ActionVivid else RlColor.Ink
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).testTag("chapter-result-ledger-${item.category.name}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(item.labelZh, Modifier.weight(1f), color = ink, fontFamily = EditorialFont.Serif, fontSize = 15.sp, lineHeight = 21.sp)
        Text(when {
            item.category == ChapterResultCategory.CORRECTION -> "${item.totalCount} 次"
            countOnly -> "${item.totalCount} 项"
            else -> "${item.completedCount} / ${item.totalCount}"
        }, color = ink, fontFamily = EditorialFont.Serif, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
    }
}
