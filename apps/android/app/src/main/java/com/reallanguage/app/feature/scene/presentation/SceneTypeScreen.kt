package com.reallanguage.app.feature.scene.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.learning.presentation.SheetAction
import com.reallanguage.app.feature.scene.domain.SceneContentType

@Composable
fun SceneTypeScreen(state: SceneTypeUiState, onAction: (SceneTypeAction) -> Unit) {
    val back = { onAction(SceneTypeAction.BackRequested) }
    BackHandler(onBack = back)
    SceneEditorialFrame(stringResource(R.string.scene_type_title), back, footer = {
        SheetAction(stringResource(R.string.scene_type_continue), { onAction(SceneTypeAction.ContinueRequested) },
            Modifier.testTag("scene-type-continue"), enabled = state.selectedType != null, primary = true)
    }) {
        val stacked = maxWidth < 338.dp * LocalDensity.current.fontScale
        val choices = listOf(SceneContentType.DIALOGUE, SceneContentType.ARTICLE)
        SceneScroll {
            SceneTopic("场景", state.start.displayTopic())
            Spacer(Modifier.height(3.dp))
            if (stacked) {
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    choices.forEach { type ->
                        SceneTypeCard(type, state.selectedType == type, Modifier.fillMaxWidth(), true) {
                            onAction(SceneTypeAction.TypeSelected(type))
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    choices.forEach { type ->
                        SceneTypeCard(type, state.selectedType == type, Modifier.weight(1f).fillMaxHeight(), false) {
                            onAction(SceneTypeAction.TypeSelected(type))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SceneTypeCard(type: SceneContentType, selected: Boolean, modifier: Modifier, compact: Boolean, onClick: () -> Unit) {
    val dialogue = type == SceneContentType.DIALOGUE
    val tag = if (dialogue) "scene-type-dialogue" else "scene-type-article"
    val shape = RoundedCornerShape(8.dp)
    val tint = if (selected) RlColor.Secondary else RlColor.BorderStrong
    Column(modifier.testTag(tag).clip(shape)
        .background(RlColor.Secondary.copy(alpha = if (selected) .13f else .035f))
        .border(if (selected) 1.5.dp else 1.dp, tint, shape)
        .selectable(selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 13.dp, vertical = if (compact) 8.dp else 17.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 12.dp, Alignment.CenterVertically)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(if (dialogue) Icons.Outlined.Forum else Icons.Outlined.Description, null,
                Modifier.size(23.dp), tint = if (dialogue) RlColor.Secondary else RlColor.ActionVivid)
            Text(stringResource(if (dialogue) R.string.scene_type_dialogue else R.string.scene_type_article),
                Modifier.weight(1f).testTag("$tag-title"), color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 26.sp)
            Icon(if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null,
                Modifier.size(21.dp), tint = tint)
        }
        Text(if (dialogue) "练习一问一答" else "练习讲述一段经历", Modifier.testTag("$tag-summary"),
            color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 21.sp)
    }
}
