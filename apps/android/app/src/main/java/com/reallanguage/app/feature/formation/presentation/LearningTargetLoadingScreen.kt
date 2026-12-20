package com.reallanguage.app.feature.formation.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.learning.presentation.SheetAction
import com.reallanguage.app.feature.learning.presentation.StudySheet
import com.reallanguage.app.feature.learning.presentation.TutorCue
import com.reallanguage.app.feature.learning.presentation.TutorPose

@Composable
fun LearningTargetLoadingScreen(state: LearningTargetLoadingUiState, onAction: (LearningTargetLoadingAction) -> Unit) {
    val failed = state.failed || state.reconciliationRequired
    PaperProcessingScreen(
        title = if (failed) "学习目标整理失败" else "正在整理学习目标",
        stages = listOf(
            ProcessPaperStage("分析重点句", Icons.Outlined.Description),
            ProcessPaperStage("提取词汇与句式", Icons.AutoMirrored.Outlined.MenuBook),
            ProcessPaperStage("整理学习目标", Icons.Outlined.TrackChanges),
        ),
        active = state.stage?.ordinal,
        busy = state.processing,
        error = when {
            state.reconciliationRequired -> "费用待核对"
            state.failed -> "未能完成整理"
            else -> null
        },
        retryLabel = if (state.reconciliationRequired) "检查恢复状态" else "重试",
        backLabel = "返回修改表达",
        onRetry = { onAction(LearningTargetLoadingAction.RetryRequested) },
        onBack = { onAction(LearningTargetLoadingAction.BackRequested) },
    )
}

internal data class ProcessPaperStage(
    val title: String,
    val icon: ImageVector,
    val working: String = "正在整理",
    val completed: String = "已完成",
    val pending: String = "待处理",
)

/** Requests without progress events have one indeterminate indicator, never a simulated percentage. */
@Composable
internal fun PreparationWaitScreen(
    title: String, cue: String, error: String?, backLabel: String,
    onBack: () -> Unit, onRetry: () -> Unit,
) {
    if (error == null) TutorCue(cue, TutorPose.Rest, quiet = true)
    PaperProcessingScreen(title, emptyList(), null, error == null, error, "重试", backLabel,
        onRetry, onBack, progressTag = "preparation-progress")
}

@Composable
internal fun PaperProcessingScreen(
    title: String,
    stages: List<ProcessPaperStage>,
    active: Int?,
    busy: Boolean,
    error: String?,
    retryLabel: String,
    backLabel: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    topic: String? = null,
    progressTag: String = "target-loading-spinner",
) {
    if (error != null) TutorCue("刚才的内容还在，可以再试一次。", TutorPose.Encourage, quiet = true)
    StudySheet(title, onBack = null, modifier = modifier, progress = null, onExit = null,
        tutorBesideTask = true, footer = { if (error != null) {
            SheetAction(backLabel, onBack, Modifier, !busy, false)
            SheetAction(retryLabel, onRetry, Modifier, !busy, true)
        } }) {
        val compact = maxHeight < 206.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp, Alignment.CenterVertically)) {
            if (error != null) Text(error, color = RlColor.Error, fontFamily = EditorialFont.Serif,
                fontSize = 15.sp, lineHeight = 21.sp)
            if (active != null || !topic.isNullOrBlank()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (!topic.isNullOrBlank()) Text(topic, Modifier.weight(1f).padding(end = 12.dp),
                        color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold,
                        fontSize = 17.sp, lineHeight = 23.sp, maxLines = if (compact) 1 else 2,
                        overflow = TextOverflow.Ellipsis)
                    else Spacer(Modifier.weight(1f))
                    if (active != null) Text("${active + 1} / ${stages.size}",
                        fontFamily = EditorialFont.Serif, fontSize = 14.sp, color = RlColor.TextSecondary)
                }
            }
            if (busy && active == null) CircularProgressIndicator(
                Modifier.align(Alignment.CenterHorizontally).size(if (stages.isEmpty()) 37.dp else 23.dp)
                    .testTag(progressTag), color = RlColor.ActionVivid, strokeWidth = 2.dp)
            stages.forEachIndexed { index, stage ->
                if (index > 0) HorizontalDivider(thickness = .7.dp, color = RlColor.Border.copy(alpha = .6f))
                val current = index == active
                val done = active != null && (index < active || current && !busy && error == null)
                val color = when {
                    done -> RlColor.Primary
                    current -> RlColor.ActionVivid
                    else -> RlColor.TextSecondary
                }
                val status = when {
                    done -> stage.completed
                    current && error != null -> "未完成"
                    current && busy -> stage.working
                    else -> stage.pending
                }
                Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 36.dp else 45.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                        val icon = when {
                            done -> Icons.Outlined.CheckCircle
                            current && error != null -> Icons.Outlined.ErrorOutline
                            else -> stage.icon
                        }
                        if (current && busy) CircularProgressIndicator(Modifier.fillMaxSize().testTag(progressTag),
                            color = color, trackColor = color.copy(alpha = .15f), strokeWidth = 2.dp)
                        Icon(icon, null, Modifier.size(if (current && busy) 17.dp else 22.dp), tint = color)
                    }
                    Text(stage.title, Modifier.weight(1f), color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                        fontSize = 16.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
                    Text(status, color = color, fontFamily = EditorialFont.Serif, fontSize = 14.sp)
                }
            }
        }
    }
}
