package com.reallanguage.app.feature.scene.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.*
import com.reallanguage.app.feature.learning.presentation.SheetAction
import com.reallanguage.app.feature.learning.presentation.TutorCue
import com.reallanguage.app.feature.learning.presentation.TutorPose
import com.reallanguage.app.feature.scene.domain.SceneContentType
import com.reallanguage.app.feature.scene.domain.SceneSpeaker

@Composable
fun SceneChineseReviewScreen(
    state: SceneChineseReviewUiState,
    onAction: (SceneChineseReviewAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    LaunchedEffect(state.error, state.issues) {
        if (state.error != null || state.issues.isNotEmpty()) scroll.scrollTo(0)
    }
    when {
        state.reviewing -> TutorCue("我来看看你改的地方。", TutorPose.Rest, quiet = true)
        state.error == SceneChineseReviewError.EMPTY_CONTENT -> TutorCue("还有空着的地方，写完整再提交。", TutorPose.Encourage)
        state.issues.isNotEmpty() -> TutorCue("看看标出来的地方，再改一下。", TutorPose.Point, quiet = true)
    }
    SceneEditorialFrame(
        stringResource(R.string.scene_review_title),
        { onAction(SceneChineseReviewAction.ReturnToQuestionsRequested) },
        modifier,
        backEnabled = !state.reviewing,
        footer = {
            SheetAction(stringResource(R.string.scene_review_regenerate),
                { onAction(SceneChineseReviewAction.RegenerateRequested) },
                Modifier.testTag("scene-review-regenerate"), enabled = !state.reviewing, primary = false)
            val confirm = when {
                state.reviewing -> "正在审核…"
                state.changedUnitIds.isEmpty() -> stringResource(R.string.scene_review_confirm)
                else -> stringResource(R.string.scene_review_ai_review)
            }
            SheetAction(confirm, { onAction(SceneChineseReviewAction.ConfirmRequested) },
                Modifier.testTag("scene-review-confirm"), enabled = !state.reviewing, primary = true)
        },
    ) {
        SceneScroll(Modifier.testTag("scene-review-editor"), scroll) {
            SceneTopic(if (state.session.contentType == SceneContentType.DIALOGUE) "对话" else "短文",
                state.session.start.displayTopic(), Modifier.testTag("scene-review-context"))
            if (state.issues.isNotEmpty()) {
                Text(stringResource(R.string.scene_review_issues_title), color = RlColor.Error, fontWeight = FontWeight.Bold)
                state.issues.forEach { Text("• ${it.explanationZh}", color = RlColor.Error) }
            }
            when (state.error) {
                SceneChineseReviewError.EMPTY_CONTENT -> Text(stringResource(R.string.scene_review_empty), color = RlColor.Error)
                SceneChineseReviewError.REVIEW_FAILED -> Text(stringResource(R.string.scene_review_failed), color = RlColor.Error)
                null -> Unit
            }
            state.units.forEach { unit ->
                key(unit.unitId) { AdaptiveReviewTextField(unit, state.reviewing, onAction) }
            }
        }
    }
}

@Composable
private fun AdaptiveReviewTextField(
    unit: com.reallanguage.app.feature.scene.domain.SceneDraftUnit,
    reviewing: Boolean,
    onAction: (SceneChineseReviewAction) -> Unit,
) {
    // Keep the same IME-safe editing state, but remove Material's floating label and
    // internal padding: the ruled manuscript grows to every actual line of the turn.
    val role = when (unit.speaker) {
        SceneSpeaker.USER -> "我"
        SceneSpeaker.OTHER -> "对方"
        null -> "段落"
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top) {
        Text("$role：", color = if (unit.speaker == SceneSpeaker.OTHER) RlColor.ActionVivid else RlColor.Primary,
            fontFamily = EditorialFont.Serif, fontSize = 15.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = 50.dp))
        RlKeyboardAwareBasicTextField(
            value = unit.textZh,
            onValueChange = { onAction(SceneChineseReviewAction.UnitChanged(unit.unitId, it)) },
            enabled = !reviewing,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 16.sp, lineHeight = 26.sp),
            cursorBrush = SolidColor(RlColor.Primary),
            minLines = 1,
            maxLines = Int.MAX_VALUE,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 26.dp)
                .semantics { contentDescription = "${role}的中文内容" }
                .testTag("scene-review-unit-${unit.unitId}"),
        )
    }
    HorizontalDivider(color = RlColor.Border.copy(alpha = .48f), thickness = .6.dp)
}
