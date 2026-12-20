package com.reallanguage.app.feature.formation.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.SentenceCheck
import com.reallanguage.app.core.designsystem.SentenceSelectionCount
import com.reallanguage.app.feature.learning.presentation.LearningOverflowScrollbar
import com.reallanguage.app.feature.learning.presentation.SheetAction
import com.reallanguage.app.feature.learning.presentation.StudySheet

@Composable
fun FocusSelectionScreen(
    state: FocusSelectionUiState,
    onAction: (FocusSelectionAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    StudySheet(
        title = stringResource(R.string.focus_selection_title),
        onBack = { onAction(FocusSelectionAction.BackRequested) },
        backEnabled = !state.submitting,
        modifier = modifier,
        progress = null,
        onExit = null,
        tutorBesideTask = true,
        footer = {
            SentenceSelectionCount(state.selectedUnitIds.size, Modifier.testTag("focus_counter"))
            SheetAction(
                stringResource(R.string.focus_confirm),
                { onAction(FocusSelectionAction.ConfirmRequested) },
                Modifier.testTag("focus_confirm"),
                enabled = state.confirmEnabled && !state.submitting,
                primary = true,
            )
        },
    ) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().padding(end = 6.dp).testTag("focus_sentence_list").verticalScroll(scroll)) {
            state.units.forEachIndexed { index, unit ->
                val selected = unit.unitId in state.selectedUnitIds
                val enabled = (selected || !state.selectionLimitReached) && !state.submitting
                if (index > 0) HorizontalDivider(color = RlColor.Border.copy(alpha = .72f))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp))
                        .background(if (selected) RlColor.SecondaryContainer.copy(alpha = .55f) else Color.Transparent)
                        .toggleable(selected, enabled = enabled, role = Role.Checkbox) {
                            onAction(FocusSelectionAction.UnitToggled(unit.unitId))
                        }
                        .testTag("focus_sentence_${unit.unitId}").heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SentenceCheck(selected, enabled)
                    Text(unit.textZh, Modifier.weight(1f), color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                        fontSize = 16.sp, lineHeight = 23.sp)
                    unit.recommendationReasonZh?.let { reason ->
                        Text("AI 推荐", Modifier.semantics { contentDescription = "AI 推荐：$reason" },
                            color = RlColor.ActionVivid, fontFamily = EditorialFont.Serif,
                            fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
        }
        if (scroll.maxValue > 0) LearningOverflowScrollbar(scroll, Modifier.align(Alignment.CenterEnd))
    }
}
