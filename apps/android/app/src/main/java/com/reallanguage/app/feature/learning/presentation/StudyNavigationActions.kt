package com.reallanguage.app.feature.learning.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.RlColor

internal val LocalStudySkipAction = staticCompositionLocalOf<(() -> Unit)?> { null }
internal val LocalStudyPartialSkip = staticCompositionLocalOf<((() -> Unit) -> Unit)?> { null }
internal val LocalStudyProgress = staticCompositionLocalOf<Pair<Int, Int>?> { null }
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
internal fun StudyProgress() {
    LocalStudyProgress.current?.let { (position, count) ->
        Text("$position / $count", color = RlColor.Secondary, fontSize = 12.sp)
    }
}
