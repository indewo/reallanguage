package com.reallanguage.app.feature.learning.presentation

import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.feature.learning.domain.SelfAssessmentAbility

@Composable
fun TargetSelfAssessmentControls(
    state: TargetSelfAssessmentUiState,
    onAction: (TargetSelfAssessmentAction) -> Unit,
    display: String? = null,
    targetId: String? = null,
    enabled: Boolean = true,
    cardAction: Boolean = false,
) {
    val targets = state.targets.filter {
        if (targetId != null) it.targetId == targetId
        else display != null && it.display.trim().equals(display.trim(), ignoreCase = true)
    }
    if (!cardAction && targetId != null) {
        PatternAssessmentActions(state, targets, enabled, onAction)
        return
    }
    if (state.failed) {
        Text("自评未能保存或读取，请重试。", color = RlColor.OnPrimary, fontSize = 12.sp)
        if (cardAction) {
            LearningAction(
                text = "重试自评",
                onClick = { onAction(TargetSelfAssessmentAction.Retry) },
                enabled = enabled && !state.busy,
                primary = true,
                modifier = Modifier.widthIn(min = 96.dp).testTag("expression_assessment_action"),
            )
        } else OutlinedButton(onClick = { onAction(TargetSelfAssessmentAction.Retry) }, enabled = enabled && !state.busy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = RlColor.OnPrimary)) { Text("重试自评") }
    }
    targets.forEach { target ->
        if (cardAction) {
            if (target.abilities.isNotEmpty()) Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                target.abilities.forEach { ability ->
                    val assessed = ability in target.assessedAbilities
                    val label = when (ability) {
                        SelfAssessmentAbility.MEANING_WRITING -> if (assessed) "暂定已会" else "会了"
                        SelfAssessmentAbility.PATTERN_WRITING -> if (assessed) "✓ 我会写" else "我会写"
                        SelfAssessmentAbility.PATTERN_SPEAKING -> if (assessed) "✓ 我会说" else "我会说"
                    }
                    val canMark = enabled && !state.busy && !state.failed && !assessed
                    Box(
                        Modifier.weight(1f).heightIn(min = 32.dp).testTag("expression_assessment_action")
                            .background(if (assessed) Color(0x29FFFBEC) else Color.Transparent, RoundedCornerShape(5.dp))
                            .border(1.dp, Color.White.copy(alpha = .6f), RoundedCornerShape(5.dp))
                            .clickable(enabled = canMark, role = Role.Button) {
                                onAction(TargetSelfAssessmentAction.Mark(target.targetId, ability))
                            }.padding(vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = Color.White.copy(alpha = if (canMark) 1f else .72f),
                            fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(target.explanationZh, color = RlColor.OnPrimary, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                target.abilities.forEach { ability ->
                    val assessed = ability in target.assessedAbilities
                    if (assessed) return@forEach
                    val label = when (ability) {
                        SelfAssessmentAbility.MEANING_WRITING -> if (assessed) "暂定已会" else "会了"
                        SelfAssessmentAbility.PATTERN_WRITING -> if (assessed) "会写：暂定已会" else "我会写"
                        SelfAssessmentAbility.PATTERN_SPEAKING -> if (assessed) "会说：暂定已会" else "我会说"
                    }
                    OutlinedButton(
                        onClick = { onAction(TargetSelfAssessmentAction.Mark(target.targetId, ability)) },
                        enabled = enabled && !state.busy && !state.failed && !assessed,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RlColor.OnPrimary,
                            disabledContentColor = RlColor.OnPrimary.copy(alpha = .72f)),
                    ) { Text(label, fontSize = 12.sp) }
                }
            }
        }
    }
}
