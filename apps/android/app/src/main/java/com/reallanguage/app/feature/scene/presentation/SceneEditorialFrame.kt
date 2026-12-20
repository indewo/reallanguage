package com.reallanguage.app.feature.scene.presentation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.learning.presentation.LearningOverflowScrollbar
import com.reallanguage.app.feature.learning.presentation.LearningRibbon
import com.reallanguage.app.feature.learning.presentation.StudySheet

/** One notebook spread, including on short screens. Only the task on the right scrolls. */
@Composable
internal fun SceneEditorialFrame(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backEnabled: Boolean = true,
    footer: @Composable RowScope.() -> Unit,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    StudySheet(
        title = title,
        onBack = onBack,
        modifier = modifier,
        progress = null,
        onExit = null,
        backEnabled = backEnabled,
        tutorBesideTask = true,
        footer = footer,
        content = content,
    )
}

@Composable
internal fun SceneScroll(
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    rowGap: Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(end = 9.dp).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(rowGap), content = content)
        if (scroll.maxValue in 1 until Int.MAX_VALUE) {
            LearningOverflowScrollbar(scroll, Modifier.align(Alignment.CenterEnd))
        }
    }
}

/** Long free-form prompts can be reopened without pushing all choices below the fold. */
@Composable
internal fun SceneTopic(
    label: String,
    topic: String,
    modifier: Modifier = Modifier,
    labelModifier: Modifier = Modifier,
) {
    var expanded by remember(topic) { mutableStateOf(false) }
    var clipped by remember(topic) { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().then(if (expanded || clipped) Modifier.clickable { expanded = !expanded } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        LearningRibbon(label, color = RlColor.Secondary, textModifier = labelModifier)
        Text(topic, Modifier.weight(1f), fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Medium,
            color = RlColor.TextSecondary, fontSize = 14.sp, lineHeight = 21.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) clipped = it.hasVisualOverflow })
        if (expanded || clipped) {
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                if (expanded) "收起场景" else "展开场景", Modifier.size(22.dp), tint = RlColor.Ink)
        }
    }
}
