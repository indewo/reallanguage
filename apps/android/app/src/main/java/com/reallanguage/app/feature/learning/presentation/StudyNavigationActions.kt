package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor

internal data class StudyProgressState(val phaseLabel: String, val position: Int, val count: Int)

internal val LocalStudySkipAction = staticCompositionLocalOf<(() -> Unit)?> { null }
internal val LocalStudyPartialSkip = staticCompositionLocalOf<((() -> Unit) -> Unit)?> { null }
internal val LocalStudyProgress = staticCompositionLocalOf<StudyProgressState?> { null }
internal val LocalStudyNextLabel = staticCompositionLocalOf<String?> { null }

@Composable
internal fun StudySkipAction(modifier: Modifier = Modifier, enabled: Boolean = true, onSkip: (() -> Unit)? = null) {
    val advance = LocalStudySkipAction.current
    val partial = LocalStudyPartialSkip.current
    if (advance != null) {
        LearningAction("跳过本步", {
            if (onSkip == null) advance() else partial?.invoke(onSkip)
        }, modifier, enabled = enabled)
    }
}

@Composable
internal fun studyProgressTitleAccessory(): (@Composable () -> Unit)? {
    val progress = LocalStudyProgress.current ?: return null
    return { StudyProgress(progress) }
}

@Composable
private fun StudyProgress(progress: StudyProgressState) {
    Column(
        Modifier.testTag("study-progress"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            "${progress.phaseLabel}  ·  ${progress.position} / ${progress.count} 步",
            Modifier.testTag("study-progress-label"),
            color = RlColor.TextSecondary,
            fontFamily = EditorialFont.Serif,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center,
        )
        Row(Modifier.width(150.dp).height(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(progress.count) { index ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().background(
                        color = if (index + 1 == progress.position) RlColor.ActionVivid else RlColor.Border,
                        shape = CircleShape,
                    ),
                )
            }
        }
    }
}
