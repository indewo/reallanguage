package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.app.chapterModuleLabels
import com.reallanguage.app.core.app.chapterModules
import com.reallanguage.app.core.app.chapterPracticeRepetitions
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
    repetitionCounts: Map<String, Int>? = null,
    onRepetitionChange: (String, Int) -> Unit = { _, _ -> },
    onPracticeSettings: (() -> Unit)? = null,
) {
    LearningPage {
        val fontScale = LocalDensity.current.fontScale
        val wide = maxWidth >= 640.dp * fontScale.coerceAtMost(1.3f)
        val compactHeight = maxHeight < 460.dp * fontScale.coerceAtMost(1.25f)
        val keepAdditionalExercisesInFooter = wide && compactHeight
        val scrollOverview = !wide || maxHeight < 300.dp * fontScale || (!compactHeight && maxHeight < 550.dp * fontScale)
        val sectionSpacing = if (compactHeight) 4.dp else 7.dp
        val settingsInHeader = maxWidth >= 600.dp * fontScale.coerceAtMost(1.25f)
        val settingsButton: (@Composable () -> Unit)? = onPracticeSettings?.let { open ->
            {
                OutlinedButton(
                    onClick = open,
                    modifier = Modifier.heightIn(min = 40.dp).testTag("chapter_entry_practice_settings"),
                    shape = RoundedCornerShape(5.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Icon(Icons.Outlined.Settings, null, Modifier.size(15.dp), tint = RlColor.Ink)
                    Spacer(Modifier.width(6.dp))
                    Text("练习设置", color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 13.sp)
                }
            }
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 6.dp)
                .testTag("chapter_entry_fixed_page"),
            verticalArrangement = Arrangement.spacedBy(sectionSpacing),
        ) {
            LearningHeading(
                "学习准备", onBack = { onAction(ChapterEntryAction.BackRequested) },
                trailing = settingsButton.takeIf { settingsInHeader },
            )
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
                    Column(
                        Modifier.fillMaxWidth().weight(1f)
                            .then(if (scrollOverview) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                        verticalArrangement = Arrangement.spacedBy(sectionSpacing),
                    ) {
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
                            if (!settingsInHeader && settingsButton != null) {
                                Spacer(Modifier.weight(1f))
                                settingsButton()
                            }
                        }
                        val sentenceSpace = if (scrollOverview) {
                            Modifier.heightIn(min = 90.dp, max = 205.dp)
                        } else Modifier.weight(1f)
                        BoxWithConstraints(Modifier.fillMaxWidth().then(sentenceSpace).testTag("chapter_entry_sentence_space")) {
                            // Leave room for the paper edges and a wrapped focus line within the
                            // shorter viewport above the exercise plan.
                            val rowHeight = ((maxHeight - 42.dp) / chapter.sentences.size.coerceAtLeast(1))
                                .coerceIn(32.dp, 130.dp)
                            LearningSentenceLedger(chapter, chapter.sentences.firstOrNull { it.isFocus }?.sentenceId.orEmpty(),
                                Modifier.fillMaxWidth().align(Alignment.TopCenter)
                                    .testTag("chapter_entry_sentences"),
                                preserveHoleAspect = true, uniformColumnGrid = true, compactRows = compactHeight,
                                overviewRowMinHeight = rowHeight, rowScrollState = rememberScrollState())
                        }
                        ChapterExercisePlan(
                            wide = wide,
                            compact = compactHeight,
                            showAdditionalExercises = !keepAdditionalExercisesInFooter,
                            selectedModules = selectedModules,
                            availableModules = availableModules,
                            patternUnavailable = patternUnavailable,
                            repetitionCounts = repetitionCounts,
                            onRepetitionChange = onRepetitionChange,
                            onModuleToggle = onModuleToggle,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (compactHeight) 0.dp else 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (keepAdditionalExercisesInFooter) {
                            Box(Modifier.weight(1f)) {
                                AdditionalExerciseCards(
                                    selectedModules, availableModules, onModuleToggle,
                                    Modifier.widthIn(max = 290.dp).fillMaxWidth(), compact = true,
                                )
                            }
                        }
                        selectedModules?.let { Text("本次共 ${it.size} 步", fontSize = 13.sp) }
                        LearningAction(
                            "开始学习",
                            { onAction(ChapterEntryAction.StartRequested) },
                            (if (wide) Modifier.width(204.dp) else Modifier.weight(1f, fill = false).widthIn(max = 204.dp))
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

@Composable
private fun ChapterExercisePlan(
    wide: Boolean,
    compact: Boolean,
    showAdditionalExercises: Boolean,
    selectedModules: Set<String>?,
    availableModules: Set<String>,
    patternUnavailable: Boolean,
    repetitionCounts: Map<String, Int>?,
    onRepetitionChange: (String, Int) -> Unit,
    onModuleToggle: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().testTag("chapter_entry_stages"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "练习安排", Modifier.semantics { heading() },
            color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold,
            fontSize = 14.sp, lineHeight = 18.sp,
        )
        val phaseCards: @Composable (Int, Modifier) -> Unit = { phaseIndex, modifier ->
            val phase = chapterStudyPhases[phaseIndex]
            Column(modifier.testTag("chapter_entry_phase_$phaseIndex"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(RlColor.Secondary.copy(alpha = .54f)))
                Text(
                    phase.label, Modifier.semantics { heading() },
                    color = RlColor.Primary, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, lineHeight = 17.sp,
                )
                val modules = phase.modules.filter { it !in additionalPracticeModules }
                modules.chunked(if (wide) 1 else 2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { module ->
                            StageCard(
                                module = module,
                                modifier = Modifier.weight(1f).testTag("chapter_entry_stage_$module"),
                                selected = selectedModules?.contains(module),
                                enabled = module != "LR-02" && module in availableModules,
                                unavailable = module == "LR-07" && patternUnavailable,
                                compact = compact,
                                repetition = repetitionCounts?.let { counts ->
                                    chapterPracticeRepetitions[module]?.let { counts[module] ?: it.defaultCount }
                                },
                                onRepetition = { onRepetitionChange(module, it) },
                                onToggle = { onModuleToggle(module) },
                            )
                        }
                    }
                }
                if (showAdditionalExercises && phase.modules.any(additionalPracticeModules::contains)) {
                    AdditionalExerciseCards(selectedModules, availableModules, onModuleToggle, compact = compact)
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chapterStudyPhases.indices.forEach { phaseCards(it, Modifier.weight(1f)) }
            }
        } else {
            chapterStudyPhases.indices.forEach { phaseCards(it, Modifier.fillMaxWidth()) }
        }
    }
}

private val additionalPracticeModules = listOf("LR-08", "LR-09")

@Composable
private fun AdditionalExerciseCards(
    selectedModules: Set<String>?,
    availableModules: Set<String>,
    onModuleToggle: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    compact: Boolean,
) {
    Row(modifier.testTag("chapter_entry_additional_practice"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        additionalPracticeModules.forEach { module ->
            StageCard(
                module = module,
                modifier = Modifier.weight(1f).testTag("chapter_entry_stage_$module"),
                selected = selectedModules?.contains(module),
                enabled = module in availableModules,
                unavailable = false,
                compact = compact,
                repetition = null,
                onRepetition = {},
                onToggle = { onModuleToggle(module) },
            )
        }
    }
}

@Composable
private fun StageCard(
    module: String,
    modifier: Modifier,
    selected: Boolean?,
    enabled: Boolean,
    unavailable: Boolean,
    compact: Boolean,
    repetition: Int?,
    onRepetition: (Int) -> Unit,
    onToggle: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val specification = chapterPracticeRepetitions[module]
    val label = chapterModuleLabels.getValue(module)
    val number = (chapterModules.indexOf(module) + 1).toString().padStart(2, '0')
    val count = if (repetition != null && specification != null) "$repetition ${specification.unit}" else null
    val marker = when {
        unavailable -> "无句式"
        count != null -> count
        module == "LR-02" && selected != null -> "必练"
        selected == true -> "✓"
        selected == false -> "跳过"
        else -> null
    }
    val shape = RoundedCornerShape(5.dp)
    val active = selected != false && repetition != 0 && !unavailable
    val foreground = if (active) RlColor.Secondary else RlColor.TextSecondary
    val selection = when {
        count != null -> Modifier
            .semantics {
                contentDescription = if (module == "LR-05") "听写播放遍数" else "${label}次数"
                stateDescription = when {
                    unavailable -> "无句式"
                    repetition == 0 -> "${count}，跳过"
                    else -> count
                }
            }
            .clickable(enabled = enabled && !unavailable, role = Role.Button) { expanded = true }
        selected != null -> Modifier.toggleable(
            value = selected, enabled = enabled && !unavailable, role = Role.Checkbox,
            onValueChange = { onToggle() },
        )
        else -> Modifier
    }
    Box(
        modifier.heightIn(min = if (compact) 36.dp else 44.dp)
            .clip(shape)
            .background(RlColor.Surface.copy(alpha = if (active) .90f else .45f))
            .border(1.dp, RlColor.Divider, shape)
            .then(selection)
            .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(number, color = foreground, fontSize = 10.sp, lineHeight = 13.sp)
            Text(
                label, Modifier.weight(1f),
                color = if (active) RlColor.Ink else RlColor.TextSecondary,
                fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Medium,
                fontSize = 12.sp, lineHeight = 16.sp,
            )
            marker?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(it, color = foreground, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 1)
                    if (count != null && !unavailable) {
                        Icon(Icons.Default.ArrowDropDown, null, Modifier.size(12.dp), tint = foreground)
                    }
                }
            }
        }
        if (count != null && enabled && !unavailable) {
            PracticeCountMenu(
                module, expanded, { expanded = false }, "chapter_entry_repeat", onRepetition,
            )
        }
    }
}

@Composable
internal fun PracticeCountMenu(
    module: String,
    expanded: Boolean,
    onDismiss: () -> Unit,
    testTagPrefix: String,
    onSelected: (Int) -> Unit,
) {
    val specification = chapterPracticeRepetitions.getValue(module)
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        (0..specification.maximum).forEach { option ->
            val suffix = if (option == 0) " · 跳过" else ""
            DropdownMenuItem(
                text = { Text("$option ${specification.unit}$suffix") },
                onClick = {
                    onDismiss()
                    onSelected(option)
                },
                modifier = Modifier.testTag("${testTagPrefix}_${module}_$option"),
            )
        }
    }
}
