package com.reallanguage.app.feature.home.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.app.chapterModules
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.feature.home.domain.IncompleteLearningEntry
import com.reallanguage.app.feature.home.domain.OrdinarySourceType
import com.reallanguage.app.feature.home.domain.ResumeLearningKind
import com.reallanguage.app.feature.learning.presentation.FamiliarRule
import com.reallanguage.app.feature.learning.presentation.LearningAction
import com.reallanguage.app.feature.settings.presentation.FirstStepsAction

@Composable
fun IncompleteLearningScreen(state: IncompleteLearningUiState, onAction: (IncompleteLearningAction) -> Unit) {
    val back = { onAction(IncompleteLearningAction.ReturnHomeRequested) }
    BackHandler(onBack = back)
    val count = if (state.loading || state.loadFailed) null else state.entries.size
    val single = state.entries.singleOrNull()?.takeIf { count == 1 }
    // A fixed footer is unambiguous only with one item. Lists keep each resume action with its entry.
    IncompleteLearningFrame(count, back, footer = if (single == null) null else {
        { ResumeAction(single, onAction, 146.dp) }
    }) {
        val u = (maxWidth / 54).coerceIn(6.4.dp, 11.dp)
        when {
            state.loading -> IncompleteLearningStatus(
                title = stringResource(R.string.incomplete_learning_loading),
                description = "读取完成后会显示可以继续的学习内容。",
                tag = "incomplete-learning-loading", u = u, loading = true,
            )
            state.loadFailed -> IncompleteLearningStatus(
                title = "学习进度暂时无法读取",
                description = "请重试读取；如果仍未成功，可以返回首页后再进入。",
                tag = "incomplete-learning-load-failed", u = u,
                onRetry = { onAction(IncompleteLearningAction.RetryRequested) },
            )
            state.entries.isEmpty() -> IncompleteLearningStatus(
                title = "暂无未完成学习", description = stringResource(R.string.incomplete_learning_empty),
                tag = "incomplete-learning-empty", u = u,
            )
            else -> Column(Modifier.fillMaxSize().testTag("incomplete-learning-list")
                .verticalScroll(rememberScrollState()).padding(vertical = u),
                verticalArrangement = if (single != null) Arrangement.Center else Arrangement.spacedBy(u * 1.5f)) {
                state.entries.forEachIndexed { index, entry ->
                    key(entry.learningId) {
                        if (index > 0) HorizontalDivider(color = FamiliarRule)
                        IncompleteLearningRow(entry, onAction, u, single != null)
                    }
                }
            }
        }
    }
}

@Composable
private fun IncompleteLearningStatus(
    title: String, description: String, tag: String, u: Dp, loading: Boolean = false, onRetry: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxSize().testTag(tag).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(u * 1.6f, Alignment.CenterVertically)) {
        if (loading) CircularProgressIndicator(Modifier.size(28.dp), color = RlColor.Primary)
        val size = (u.value * 3.08f).coerceAtLeast(21f).sp
        val copy = (u.value * 2.21f).coerceAtLeast(17f).sp
        Text(title, color = RlColor.Ink, fontFamily = EditorialFont.Serif,
            fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size * 1.47f)
        Text(description, color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif,
            fontSize = copy, lineHeight = copy * 1.5f)
        if (onRetry != null) {
            LearningAction(stringResource(R.string.diary_retry), onRetry, Modifier.testTag("incomplete-learning-retry"))
        }
    }
}

@Composable
private fun IncompleteLearningRow(
    entry: IncompleteLearningEntry, onAction: (IncompleteLearningAction) -> Unit, u: Dp, single: Boolean,
) {
    val forming = entry.kind == ResumeLearningKind.FORMATION
    val steps = entry.plannedModules.ifEmpty { chapterModules }
    val currentStep = (steps.indexOf(entry.savedStepId) + 1).takeIf { !forming && it > 0 }
    val chapter = if (!forming && entry.chapterNumber != null) " · 第 ${entry.chapterNumber} 章" else ""
    val position = when {
        forming -> "${entry.savedStepLabelZh} · 尚未确认"
        entry.savedStepId == "LR-01" -> "学习准备"
        currentStep != null -> "${entry.savedStepLabelZh} · 第 $currentStep / ${steps.size} 步"
        else -> "${entry.savedStepLabelZh} · 进度待确认"
    }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("incomplete-learning-card")) {
        val small = (u.value * 1.78f).coerceAtLeast(14f).sp
        val latin = entry.sourceLabelZh.none { it.code in 0x3400..0x9FFF }
        val size = if (single && LocalDensity.current.fontScale <= 1.35f) {
            (u.value * if (latin) 3.52f else 3.08f).coerceAtLeast(20f).sp
        } else 17.sp
        val details: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(if (single) u * 1.6f else 4.dp)) {
                Text(entry.sourceType.label() + chapter, color = RlColor.TextSecondary,
                    fontFamily = EditorialFont.Serif, fontSize = small, lineHeight = small * 1.54f)
                Text(entry.sourceLabelZh, Modifier.fillMaxWidth(), color = RlColor.Ink,
                    fontFamily = if (latin) RlFont.Brand else EditorialFont.Serif, fontSize = size,
                    letterSpacing = if (latin) size * -.027f else 0.sp, lineHeight = size * 1.33f)
                if (single) HorizontalDivider(color = FamiliarRule)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(u)) {
                    Icon(Icons.Outlined.BookmarkBorder, null, Modifier.size(u * 2.2f), tint = Color(0xFF435F77))
                    Text(position, Modifier.weight(1f), color = Color(0xFF435F77), fontWeight = FontWeight.Medium,
                        fontFamily = EditorialFont.Serif, fontSize = small, lineHeight = small * 1.52f)
                }
                if (currentStep != null) {
                    LinearProgressIndicator(progress = { currentStep.toFloat() / steps.size },
                        modifier = Modifier.fillMaxWidth().height(3.dp).testTag("incomplete-learning-progress"),
                        color = RlColor.Secondary, trackColor = RlColor.Border.copy(alpha = .55f))
                }
            }
        }
        when {
            single -> details(Modifier.fillMaxWidth())
            maxWidth >= 410.dp && LocalDensity.current.fontScale <= 1.25f ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    details(Modifier.weight(1f))
                    ResumeAction(entry, onAction)
                }
            else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End) {
                details(Modifier.fillMaxWidth())
                ResumeAction(entry, onAction)
            }
        }
    }
}

@Composable
private fun ResumeAction(entry: IncompleteLearningEntry, onAction: (IncompleteLearningAction) -> Unit, width: Dp = 108.dp) {
    FirstStepsAction("继续", 8.dp, { onAction(IncompleteLearningAction.ResumeRequested(entry.learningId)) },
        Modifier.width(width).testTag("incomplete-learning-resume-${entry.learningId}"), arrow = true)
}

@Composable
private fun OrdinarySourceType.label(): String = stringResource(when (this) {
    OrdinarySourceType.TRANSLATION -> R.string.incomplete_source_translation
    OrdinarySourceType.DIARY -> R.string.today_review_source_diary
    OrdinarySourceType.QUICK_RECORDING -> R.string.today_review_source_recording
    OrdinarySourceType.AI_SCENE -> R.string.today_review_source_ai_scene
    OrdinarySourceType.SCREENSHOT -> R.string.incomplete_source_screenshot
    OrdinarySourceType.AUDIO_IMPORT -> R.string.incomplete_source_audio_import
})
