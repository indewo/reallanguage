package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.app.chapterModuleLabels
import com.reallanguage.app.core.app.chapterStudyPhases
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor

@Composable
fun ChapterEntryScreen(
    state: ChapterEntryUiState,
    onAction: (ChapterEntryAction) -> Unit,
    selectedModules: Set<String>? = null,
    availableModules: Set<String> = emptySet(),
    onModuleToggle: (String) -> Unit = {},
    planReady: Boolean = true,
    patternUnavailable: Boolean = false,
) {
    LearningPage {
        val fontScale = LocalDensity.current.fontScale
        val wide = maxWidth >= 640.dp * fontScale.coerceAtMost(1.3f)
        val compactHeight = maxHeight < 460.dp * fontScale.coerceAtMost(1.25f)
        val sectionSpacing = if (compactHeight) 4.dp else 7.dp
        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 6.dp)
                .testTag("chapter_entry_fixed_page"),
            verticalArrangement = Arrangement.spacedBy(sectionSpacing),
        ) {
            LearningHeading("共同学习",
                onBack = { onAction(ChapterEntryAction.BackRequested) })
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(); Text("正在读取本机章节…")
                    }
                }
                state.failed -> {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("无法读取已确认章节")
                        LearningAction("重试", { onAction(ChapterEntryAction.RetryRequested) }, primary = true)
                        LearningAction("返回首页", { onAction(ChapterEntryAction.BackRequested) })
                    }
                }
                state.chapter != null -> {
                    val chapter = state.chapter
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = if (compactHeight) 22.dp else 25.dp)
                            .testTag("chapter_entry_focus_badge_row"),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LearningRibbon(
                            text = "重点句 ${chapter.sentences.count { it.isFocus }} / ${chapter.sentences.size}",
                            modifier = Modifier.width(if (fontScale > 1.2f) 150.dp else 122.dp)
                                .heightIn(min = if (compactHeight) 22.dp else 25.dp)
                                .testTag("chapter_entry_focus_badge"),
                            color = RlColor.Primary,
                        )
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).testTag("chapter_entry_sentence_space")) {
                        // Leave room for the paper edges and a wrapped focus line within the
                        // shorter viewport above the exercise plan.
                        val rowHeight = ((maxHeight - 42.dp) / chapter.sentences.size.coerceAtLeast(1))
                            .coerceIn(32.dp, 130.dp)
                        LearningSentenceLedger(chapter, chapter.sentences.firstOrNull { it.isFocus }?.sentenceId.orEmpty(),
                            Modifier.fillMaxWidth().align(Alignment.TopCenter)
                                .verticalScroll(rememberScrollState()).testTag("chapter_entry_sentences"),
                            preserveHoleAspect = true, uniformColumnGrid = true, compactRows = compactHeight,
                            overviewRowMinHeight = rowHeight)
                    }
                    ChapterExercisePlan(
                        singleRowPerPhase = wide,
                        selectedModules = selectedModules,
                        availableModules = availableModules,
                        patternUnavailable = patternUnavailable,
                        onModuleToggle = onModuleToggle,
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (compactHeight) 0.dp else 2.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        selectedModules?.let { Text("本次共 ${it.size} 步", Modifier.padding(end = 12.dp)) }
                        LearningAction(
                            "开始学习",
                            { onAction(ChapterEntryAction.StartRequested) },
                            Modifier.width(if (wide) 270.dp else 240.dp)
                                .height(48.dp)
                                .testTag("chapter_entry_start"),
                            enabled = planReady && chapter.sentences.any { it.isFocus },
                            primary = true,
                        )
                    }
                }
            }
        }
    }
}

private val chapterModuleIcons: Map<String, ImageVector> = mapOf(
    "LR-02" to Icons.AutoMirrored.Outlined.MenuBook,
    "LR-03" to Icons.AutoMirrored.Outlined.VolumeUp,
    "LR-04" to Icons.Outlined.Edit,
    "LR-05" to Icons.Outlined.Headphones,
    "LR-06" to Icons.Outlined.ChatBubbleOutline,
    "LR-07" to Icons.Outlined.FormatQuote,
    "LR-08" to Icons.Outlined.Edit,
    "LR-09" to Icons.Outlined.Place,
)

@Composable
private fun ChapterExercisePlan(
    singleRowPerPhase: Boolean,
    selectedModules: Set<String>?,
    availableModules: Set<String>,
    patternUnavailable: Boolean,
    onModuleToggle: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().testTag("chapter_entry_stages"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chapterStudyPhases.forEachIndexed { phaseIndex, phase ->
            val accent = when (phaseIndex) {
                0 -> RlColor.Secondary
                1 -> RlColor.ActionVivid
                else -> RlColor.Primary
            }
            val columns = if (singleRowPerPhase) phase.modules.size else (phase.modules.size + 1) / 2
            Column(
                Modifier.weight(columns.toFloat()).testTag("chapter_entry_phase_$phaseIndex"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        phase.label,
                        Modifier.semantics { heading() },
                        color = RlColor.Ink,
                        fontFamily = EditorialFont.Serif,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Box(Modifier.weight(1f).height(1.dp).background(accent.copy(alpha = .34f)))
                }
                phase.modules.chunked(columns).forEach { modules ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        modules.forEach { module ->
                            StageCard(
                                module = module,
                                accent = accent,
                                modifier = Modifier.weight(1f).testTag("chapter_entry_stage_$module"),
                                selected = selectedModules?.contains(module),
                                enabled = module != "LR-02" && module in availableModules,
                                unavailable = module == "LR-07" && patternUnavailable,
                                onToggle = { onModuleToggle(module) },
                            )
                        }
                        repeat(columns - modules.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StageCard(
    module: String,
    accent: Color,
    modifier: Modifier,
    selected: Boolean?,
    enabled: Boolean,
    unavailable: Boolean,
    onToggle: () -> Unit,
) {
    val shape = RoundedCornerShape(5.dp)
    val active = selected != false
    val foreground = if (active && !unavailable) accent else RlColor.TextSecondary
    val selection = if (selected == null) Modifier else Modifier.toggleable(
        value = selected,
        enabled = enabled && !unavailable,
        role = Role.Checkbox,
        onValueChange = { onToggle() },
    )
    Column(
        modifier.heightIn(min = 44.dp)
            .clip(shape)
            .background(if (active && !unavailable) accent.copy(alpha = .07f) else RlColor.Surface.copy(alpha = .3f))
            .border(1.dp, if (active && !unavailable) accent.copy(alpha = .32f) else RlColor.Divider, shape)
            .then(selection)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(chapterModuleIcons.getValue(module), null, Modifier.size(14.dp), tint = foreground)
            val marker = when {
                unavailable -> "无句式"
                module == "LR-02" && selected != null -> "必练"
                selected == true -> "✓"
                selected == false -> "○"
                else -> null
            }
            marker?.let { Text(it, color = foreground, fontSize = 10.sp, lineHeight = 12.sp) }
        }
        Text(
            chapterModuleLabels.getValue(module),
            color = if (active && !unavailable) RlColor.Ink else RlColor.TextSecondary,
            fontFamily = EditorialFont.Serif,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
        )
    }
}
