package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor

data class ExplanationPreparationFailureDisplay(
    val detail: String? = null,
    val backLabel: String = "返回章节",
    val showRetry: Boolean = true,
    val title: String = "准备基础讲解",
    val supporting: String = "",
    val stageLabels: List<String> = listOf("确认当前句子", "整理用法与例句", "准备自然发音"),
)

@Composable
fun ExplanationPreparationScreen(
    state: ExplanationPreparationUiState,
    onAction: (ExplanationPreparationAction) -> Unit,
) {
    val display = ExplanationPreparationFailureDisplay()
    ExerciseTutor(if (state.failed) encouragement("讲解没能打开，点重试。")
        else waitingHint("正在准备这句的讲解。"))
    val back = { onAction(ExplanationPreparationAction.BackRequested) }
    StudySheet(display.title, onBack = back, footer = {
        if (state.failed) {
            LearningAction(display.backLabel, back)
            LearningAction("重试", { onAction(ExplanationPreparationAction.RetryRequested) }, primary = true)
        }
    }) {
        FamiliarIllustratedContent(illustration = { modifier ->
            StudyIllustration(R.drawable.rl_practice_book, "熟悉原句", modifier)
        }) {
            val compact = maxHeight < 180.dp
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                if (state.loading) {
                    Row(Modifier.fillMaxWidth().testTag("explanation-preparing-status"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = RlColor.PrimaryPressed,
                            trackColor = RlColor.Primary.copy(alpha = .2f), strokeWidth = 1.5.dp)
                        Text(state.loadingMessage, color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                            fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (state.failed) {
                    Text(state.failureMessage, color = RlColor.Error, fontFamily = EditorialFont.Serif,
                        fontSize = 16.sp, lineHeight = 22.sp)
                }
                Spacer(Modifier.height(if (compact) 4.dp else 12.dp))
                val icons = listOf(Icons.Outlined.CheckCircle, Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Outlined.VolumeUp)
                display.stageLabels.forEachIndexed { index, label ->
                    if (index > 0) HorizontalDivider(color = FamiliarRule)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = if (compact) 40.dp else 50.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icons[index], null, Modifier.size(21.dp), tint = Color(0xFF50664A))
                        Text(label, color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 17.sp,
                            lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

/** Custom failure and recovery gates are also used outside the chapter study flow. */
@Composable fun ExplanationPreparationScreen(
    state: ExplanationPreparationUiState,
    failureDisplay: ExplanationPreparationFailureDisplay,
    onAction: (ExplanationPreparationAction) -> Unit,
) {
    ExerciseTutor(when {
        !state.failed -> waitingHint("正在读取学习内容。")
        failureDisplay.showRetry -> encouragement("这次没能继续，点重试。")
        else -> ExerciseHint("点「${failureDisplay.backLabel}」重新进入。")
    })
    LearningPage {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LearningHeading(failureDisplay.title, onBack = { onAction(ExplanationPreparationAction.BackRequested) }, showPreviousInHeader = true)
            if (failureDisplay.supporting.isNotBlank()) Text(failureDisplay.supporting, Modifier.align(Alignment.CenterHorizontally),
                color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 15.sp, lineHeight = 21.sp)
            // The real state belongs above decorative art and generic stage labels,
            // especially when this presentation is reused for a save gate.
            if (state.loading) Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), color = RlColor.Secondary, strokeWidth = 2.dp)
                Text(state.loadingMessage, color = RlColor.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
            }
            if (state.failed) Text(state.failureMessage, Modifier.align(Alignment.CenterHorizontally), color = RlColor.Error,
                fontSize = 16.sp, lineHeight = 22.sp)
            }
            LearningPaper(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                    failureDisplay.stageLabels.forEachIndexed { index, label ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            LearningSeal(listOf(Icons.Outlined.Check, Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Outlined.VolumeUp)[index % 3], RlColor.Secondary)
                            Text(label, Modifier.weight(1f), fontFamily = EditorialFont.Serif, fontSize = 16.sp, lineHeight = 22.sp, color = RlColor.Ink)
                        }
                        if (index < failureDisplay.stageLabels.lastIndex) androidx.compose.material3.HorizontalDivider(color = RlColor.Border)
                    }
                    failureDisplay.detail?.let { LearningRibbon(it, Modifier.fillMaxWidth()) }
                }
          }
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.failed && failureDisplay.showRetry) {
                    LearningAction("重试", { onAction(ExplanationPreparationAction.RetryRequested) },
                        Modifier.weight(1f), primary = true)
                }
                if (state.failed) LearningAction(failureDisplay.backLabel, { onAction(ExplanationPreparationAction.BackRequested) },
                    Modifier.weight(1f))
            }
        }
    }
}
