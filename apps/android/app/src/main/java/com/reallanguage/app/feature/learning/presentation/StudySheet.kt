package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.*

internal val LocalSheetActions = staticCompositionLocalOf<Boolean?> { null }

@Composable
internal fun StudySheet(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    progress: StudyProgressState? = LocalStudyProgress.current,
    onExit: (() -> Unit)? = LocalLearningExitAction.current,
    backEnabled: Boolean = true,
    footerModifier: Modifier = Modifier,
    tutorBesideTask: Boolean = false,
    footer: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    LearningPage(modifier) {
        val narrow = maxWidth < 560.dp
        val unit = (maxWidth / 100f).coerceIn(6.dp, 11.dp)
        val back = onExit ?: onBack
        val compact = maxHeight < 340.dp
        Column(Modifier.fillMaxSize().padding(horizontal = if (narrow) 10.dp else unit * 3.3f)) {
            Box(Modifier.fillMaxWidth().heightIn(min = if (compact) 48.dp else unit * 8.6f)
                .testTag("learning-page-heading"), contentAlignment = Alignment.Center) {
                if (back != null) {
                    EditorialPageHeader(title, back, backEnabled = backEnabled,
                        backLabel = if (onExit == null) "返回" else "退出学习",
                        backTestTag = if (onExit == null) "editorial-page-back" else "learning-header-exit",
                        titleTestTag = "learning-heading-title")
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, Modifier.testTag("learning-heading-title"), color = RlColor.Ink,
                            fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold,
                            fontSize = 22.sp, lineHeight = 29.sp)
                        Image(editorialUnderlinePainter(), null, Modifier.width(100.dp).height(5.dp),
                            contentScale = ContentScale.FillBounds)
                    }
                }
                progress?.let { RetellProgress(it, narrow, Modifier.align(Alignment.CenterEnd)) }
            }
            RetellPaper(Modifier.weight(1f).fillMaxWidth().testTag("learning-context-paper")) {
                val area = Modifier.fillMaxSize()
                    .padding(horizontal = unit * 3.3f, vertical = if (compact) 6.dp else unit * 1.3f)
                    .padding(start = unit)
                    .testTag("learning-page-scroll-viewport")
                if (tutorBesideTask && LocalTutor.current != null) {
                    Row(area) {
                        TutorPane(Modifier.fillMaxHeight().fillMaxWidth(TutorFraction).familiarDivider().padding(end = unit))
                        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(start = unit * 2f), content = content)
                    }
                } else BoxWithConstraints(area, content = content)
            }
            if (footer != null) {
                Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 52.dp else unit * 9.3f)
                    .testTag("learning-page-footer"), verticalAlignment = Alignment.CenterVertically) {
                    if (onExit != null && onBack != null) {
                        EditorialBackAction(onClick = onBack, modifier = Modifier.testTag("learning-previous-step"),
                            enabled = backEnabled, label = if (narrow) "返回" else "上一步")
                    }
                    CompositionLocalProvider(LocalSheetActions provides narrow) {
                        Row(Modifier.weight(1f).then(footerModifier)
                            .horizontalScroll(rememberScrollState(), reverseScrolling = true),
                            horizontalArrangement = Arrangement.spacedBy(if (narrow) 4.dp else 8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically, content = footer)
                    }
                }
            } else Spacer(Modifier.height(unit * 2))
        }
    }
}

@Composable
internal fun SheetAction(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, primary: Boolean) {
    val narrow = LocalSheetActions.current == true
    val symbol = when {
        text.startsWith("停止播放") || text in listOf("停止", "静音", "录完了", "回应完毕") -> Icons.Outlined.Stop
        text.startsWith("播放") || text in listOf("发音", "听原句", "听一遍", "重听") -> Icons.AutoMirrored.Outlined.VolumeUp
        text.endsWith("提示") -> Icons.Outlined.Lightbulb
        text == "重试" -> Icons.Outlined.Refresh
        text == "查看" -> Icons.Outlined.Visibility
        text.startsWith("收起") -> Icons.Outlined.VisibilityOff
        text in listOf("开始回应", "开始录音", "开始跟读", "开始朗读", "指读这一句") -> Icons.Outlined.Mic
        else -> null
    }
    val show = symbol.takeUnless { narrow }
    val base = if (primary) { if (narrow) 108 else 146 } else { if (narrow) 82 else 107 }
    val minimum = with(LocalDensity.current) {
        (if (primary) 15.sp else 14.sp).toDp() * text.lines().maxOf { it.length } + (if (show == null) 18.dp else 41.dp)
    }
    RetellButton(text, modifier.width(maxOf(base.dp, minimum)), primary, show, enabled, onClick)
}
