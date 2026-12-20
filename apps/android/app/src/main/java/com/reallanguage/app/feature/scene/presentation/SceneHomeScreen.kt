package com.reallanguage.app.feature.scene.presentation

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.learning.presentation.LearningRibbon
import com.reallanguage.app.feature.learning.presentation.SheetAction

@Composable
fun SceneHomeScreen(state: SceneHomeUiState, onAction: (SceneHomeAction) -> Unit) =
    SceneHomeScreen(state, onAction, onBack = {})

@Composable
fun SceneHomeScreen(state: SceneHomeUiState, onAction: (SceneHomeAction) -> Unit, onBack: () -> Unit) {
    SceneEditorialFrame(stringResource(R.string.scene_home_title), onBack, footer = {
        SheetAction("直接描述你的场景", { onAction(SceneHomeAction.DirectDescriptionRequested) },
            Modifier.testTag("scene-home-direct-panel"), enabled = true, primary = true)
    }) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = (maxWidth / (195.dp * fontScale)).toInt().coerceIn(1, 4)
        SceneScroll(Modifier.testTag("scene-home-choices"), rowGap = 3.dp) {
            if (state.showRecentSection) {
                LearningRibbon("最近推荐", Modifier.testTag("scene-home-recommendations"), color = RlColor.ActionVivid)
                SceneGrid(state.recommendations.size, columns, Modifier.testTag("scene-home-recommendation-grid")) { index, slot ->
                    val item = state.recommendations[index]
                    SceneTicket(item.shortTopicZh, slot.testTag("scene-home-recommendation-$index")) {
                        onAction(SceneHomeAction.RecommendationSelected(item.recommendationId))
                    }
                }
            }
            LearningRibbon("公开场景模板", Modifier.testTag("scene-home-templates"))
            SceneGrid(state.templates.size, columns) { index, slot ->
                val template = state.templates[index]
                SceneTicket(template.titleZh, slot.testTag("scene-home-template-${template.templateId}"),
                    templateIcon(template.templateId)) {
                    onAction(SceneHomeAction.TemplateSelected(template.templateId))
                }
            }
        }
    }
}

@Composable
private fun SceneGrid(
    count: Int,
    columns: Int,
    modifier: Modifier = Modifier,
    cell: @Composable (Int, Modifier) -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (start in 0 until count step columns) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(columns) { offset ->
                    val index = start + offset
                    if (index < count) cell(index, Modifier.weight(1f).fillMaxHeight())
                    else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SceneTicket(title: String, modifier: Modifier, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    Row(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(7.dp))
        .background(if (icon == null) RlColor.ActionVivid.copy(alpha = .075f) else RlColor.Secondary.copy(alpha = .08f))
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 9.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Image(painterResource(icon), null, Modifier.size(26.dp))
        Text(title, Modifier.weight(1f), color = RlColor.Ink, fontFamily = EditorialFont.Serif,
            fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
        if (icon == null) Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(17.dp), tint = RlColor.ActionVivid)
    }
}

@DrawableRes
private fun templateIcon(id: String): Int? = when (id) {
    // The original collage exports were named in a different order from the current templates.
    "work" -> R.drawable.rl_scene_template_icon_work_v2
    "learning" -> R.drawable.rl_scene_template_icon_services_v2
    "social" -> R.drawable.rl_scene_template_icon_planning_v2
    "planning" -> R.drawable.rl_scene_calendar
    "travel" -> R.drawable.rl_scene_template_icon_learning_v2
    "shopping" -> R.drawable.rl_scene_template_icon_social_v2
    "help" -> R.drawable.rl_scene_template_icon_restaurant_v2
    "services" -> R.drawable.rl_scene_template_icon_travel_v2
    else -> null
}
