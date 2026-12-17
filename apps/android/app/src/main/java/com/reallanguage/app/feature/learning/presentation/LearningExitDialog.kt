package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlImmersiveDialogWindow

private data class ExitChoice(
    val title: Int, val detail: Int, val art: Int, val action: LearningExitAction, val tag: String,
)

private val choices = listOf(
    ExitChoice(R.string.learning_exit_continue, R.string.learning_exit_continue_explanation,
        R.drawable.rl_learning_exit_continue_v2, LearningExitAction.ContinueLearningRequested, "learning-exit-continue"),
    ExitChoice(R.string.learning_exit_pause, R.string.learning_exit_pause_explanation,
        R.drawable.rl_learning_exit_pause_v2, LearningExitAction.PauseLearningRequested, "learning-exit-pause"),
    ExitChoice(R.string.learning_exit_abandon, R.string.learning_exit_abandon_explanation,
        R.drawable.rl_v73_learning_abandon_papers, LearningExitAction.AbandonChapterRequested, "learning-exit-abandon"),
)

@Composable
fun LearningExitDialog(state: LearningExitUiState, onAction: (LearningExitAction) -> Unit) {
    Dialog(
        onDismissRequest = { if (!state.saving) onAction(LearningExitAction.ContinueLearningRequested) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        RlImmersiveDialogWindow()
        StudySheet(stringResource(R.string.learning_exit_page_title), null, progress = null, onExit = null) {
            val stacked = maxWidth < 480.dp * LocalDensity.current.fontScale
            val artHeight = (maxHeight * .28f).coerceIn(64.dp, 120.dp)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                Text(stringResource(R.string.learning_exit_explanation), color = RlColor.Ink, fontSize = 15.sp,
                    lineHeight = 21.sp, textAlign = TextAlign.Center)
                if (state.saveFailed) {
                    Text(stringResource(R.string.learning_exit_save_failed), color = RlColor.Error,
                        fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
                }
                if (stacked) {
                    choices.forEach {
                        ExitOption(it, artHeight, !state.saving, onAction, Modifier.fillMaxWidth(), stacked = true)
                    }
                } else {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        choices.forEachIndexed { index, choice ->
                            if (index > 0) VerticalDivider(color = RlColor.Border.copy(alpha = .65f))
                            ExitOption(choice, artHeight, !state.saving, onAction, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExitOption(
    choice: ExitChoice, artHeight: Dp, enabled: Boolean, onAction: (LearningExitAction) -> Unit, modifier: Modifier,
    stacked: Boolean = false,
) {
    Column(modifier.padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Image(painterResource(choice.art), null, Modifier.fillMaxWidth().height(artHeight)
            .testTag("${choice.tag}-art"), contentScale = ContentScale.Fit)
        // Stacked choices sit in an unbounded scroller. Measure their full description before the button.
        Text(stringResource(choice.detail), if (stacked) Modifier else Modifier.weight(1f), fontFamily = EditorialFont.Serif,
            color = RlColor.TextSecondary, textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 20.sp)
        val primary = choice.action == LearningExitAction.ContinueLearningRequested
        val warning = choice.action == LearningExitAction.AbandonChapterRequested
        val rust = Color(0xFFAC5037)
        val shape = RoundedCornerShape(6.dp)
        Box(Modifier.widthIn(max = 150.dp).fillMaxWidth().heightIn(min = 48.dp).testTag(choice.tag)
            .clickable(enabled = enabled, role = Role.Button) { onAction(choice.action) },
            contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().heightIn(min = 40.dp)
                .background(if (!enabled) RlColor.DisabledContainer else if (primary) rust else Color(0x60FFFAF1), shape)
                .border(1.dp, if (primary || warning) rust else Color(0xFFB7A990), shape).padding(5.dp),
                contentAlignment = Alignment.Center) {
                Text(stringResource(choice.title), color = when {
                    !enabled -> RlColor.TextSecondary
                    primary -> Color.White
                    warning -> rust
                    else -> RlColor.Ink
                }, fontFamily = EditorialFont.Serif, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    lineHeight = 20.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
