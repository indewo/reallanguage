package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.reallanguage.app.R
import com.reallanguage.app.core.app.chapterModuleLabels
import com.reallanguage.app.core.app.chapterPlanFor
import com.reallanguage.app.core.app.chapterStudyPhases
import com.reallanguage.app.core.app.defaultPracticeCounts
import com.reallanguage.app.core.app.practiceDurations
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.learning.domain.FixedLearningChapter
import com.reallanguage.app.feature.learning.domain.normalizedEnglishTypography

/** Keep the guide out of the chapter's scroll containers and the full-width actions. */
@Composable
internal fun ChapterTutorBody(modifier: Modifier, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    if (LocalTutor.current == null) {
        BoxWithConstraints(modifier, content = content)
    } else {
        Row(modifier) {
            TutorPane(Modifier.fillMaxHeight().fillMaxWidth(.315f).familiarDivider().padding(end = 10.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp), content = content)
        }
    }
}

@Composable
private fun PreparationPaper(modifier: Modifier, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    RetellPaper(modifier.testTag("learning-context-paper")) {
        ChapterTutorBody(Modifier.fillMaxSize().padding(start = 27.dp, top = 7.dp, end = 14.dp, bottom = 7.dp),
            content = content)
    }
}

@Composable
fun ChapterEntryScreen(
    state: ChapterEntryUiState,
    onAction: (ChapterEntryAction) -> Unit,
    planReady: Boolean = true,
    onRetryPlan: (() -> Unit)? = null,
    patternCount: Int = 1,
    counts: Map<String, Int> = defaultPracticeCounts,
    editable: Boolean = true,
    edited: Set<String> = emptySet(),
    onRepetitionChange: (String, Int) -> Unit = { _, _ -> },
    onPracticeSettings: (() -> Unit)? = null,
) {
    var detail by rememberSaveable(state.chapter?.chapterId) { mutableStateOf(false) }
    ExerciseTutor(when {
        state.failed -> encouragement("章节没打开，点「重试」。")
        onRetryPlan != null -> encouragement("练习安排没加载好，点「重试」。")
        state.loading || state.chapter == null || !planReady -> waitingHint("正在准备这一章的练习。")
        !editable -> ExerciseHint("按上次的安排接着练。", TutorPose.Rest)
        detail -> ExerciseHint("点次数就能改，只对这一章生效。")
        edited.isNotEmpty() -> encouragement("本章的安排改好了，点「开始学习」。")
        else -> ExerciseHint("点卡片上的「调整」，选这次练几遍。", TutorPose.Wave)
    })
    LearningPage {
        val fontScale = LocalDensity.current.fontScale
        val compact = maxHeight < 400.dp * fontScale
        val narrow = maxWidth < 590.dp * fontScale
        val headerSettings = maxWidth >= 520.dp * fontScale
        val settingsButton: (@Composable () -> Unit)? = onPracticeSettings?.let { open ->
            {
                Row(Modifier.heightIn(min = 40.dp).border(1.dp, RlColor.Border, RoundedCornerShape(6.dp))
                    .testTag("chapter_entry_practice_settings").clickable(role = Role.Button, onClick = open)
                    .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Settings, null, Modifier.size(17.dp), tint = RlColor.Ink)
                    Spacer(Modifier.width(6.dp))
                    PracticeText("练习设置")
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = maxWidth * .032f, vertical = if (compact) 2.dp else 6.dp)
            .testTag("chapter_entry_fixed_page"), verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)) {
            LearningHeading("学习准备", onBack = { onAction(ChapterEntryAction.BackRequested) },
                trailing = settingsButton.takeIf { headerSettings })
            val failed = state.failed || onRetryPlan != null
            when {
                failed || state.loading || state.chapter == null || !planReady ->
                    PreparationPaper(Modifier.weight(1f).fillMaxWidth()) {
                        if (failed) Column(
                            Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            PracticeText(if (state.failed) "无法读取已确认章节" else "无法读取练习安排")
                            LearningAction("重试", onRetryPlan ?: { onAction(ChapterEntryAction.RetryRequested) }, primary = true)
                        } else CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }
                else -> {
                    val chapter = state.chapter
                    val estimate = remember(chapter, patternCount) {
                        { values: Map<String, Int> -> practiceDurations(chapter, patternCount, values) }
                    }
                    val steps = chapterPlanFor(counts, patternCount > 0).modules.size
                    val time = durationText(estimate(counts).sum())
                    if (detail) PracticeDialog(
                        "本章练习次数", time, { detail = false }, maxWidth = 760.dp,
                        footer = {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                PracticeText(if (editable) "仅本章生效" else "本章已开始", Modifier.weight(1f), RlColor.TextSecondary, 13)
                                LearningAction("完成", { detail = false }, Modifier.width(100.dp).testTag("chapter_counts_done"), primary = true)
                            }
                        },
                    ) {
                        PracticeArrangement(counts, editable, onRepetitionChange, patternCount > 0, estimate,
                            modifier = Modifier.fillMaxWidth())
                    }
                    PreparationPaper(Modifier.weight(1f).fillMaxWidth()) {
                        val guided = LocalTutor.current != null
                        val stackCards = if (guided) maxWidth < 390.dp * fontScale else narrow
                        val focusMin = if (guided && maxWidth < 525.dp * fontScale) 63.dp else 48.dp
                        val focusHeight = (maxHeight * .22f).coerceIn(focusMin * fontScale, 95.dp * fontScale)
                        val gap = if (compact) 4.dp else 10.dp
                        val cardHeight = (maxHeight - focusHeight - gap)
                            .coerceIn(145.dp * fontScale, 300.dp * fontScale)
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(gap)) {
                            if (!headerSettings) settingsButton?.invoke()
                            FocusStrip(chapter, Modifier.fillMaxWidth().height(focusHeight))
                            val area = if (stackCards) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().height(cardHeight)
                            PracticeArrangement(counts, editable, onRepetitionChange, patternCount > 0, estimate,
                                showCards = true, edited = edited, modifier = area.testTag("chapter_entry_stages"))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (narrow) 6.dp else 16.dp)) {
                        Column(Modifier.weight(1f)) {
                            Row(Modifier.testTag("chapter_entry_detail").clickable(role = Role.Button) { detail = true }
                                .heightIn(min = if (narrow) 32.dp else 44.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Tune, null,
                                    Modifier.size(18.dp), tint = practiceInks[1])
                                Spacer(Modifier.width(6.dp))
                                PracticeText(if (editable) "调整练习次数" else "查看练习次数", color = practiceInks[1], bold = true)
                            }
                            if (narrow) PracticeText("共 $steps 步 · $time", color = RlColor.TextSecondary, size = 13)
                        }
                        if (!narrow) PracticeText("共 $steps 步 · $time", color = RlColor.TextSecondary)
                        SheetAction("开始学习", { onAction(ChapterEntryAction.StartRequested) },
                            Modifier.testTag("chapter_entry_start"),
                            enabled = chapter.sentences.any { it.isFocus }, primary = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusStrip(chapter: FixedLearningChapter, modifier: Modifier) {
    val sentences = remember(chapter) { chapter.sentences.filter { it.isFocus } }
    var index by rememberSaveable(chapter.chapterId) { mutableIntStateOf(0) }
    val current = sentences.getOrNull(index) ?: sentences.firstOrNull() ?: return
    BoxWithConstraints(modifier.testTag("chapter_entry_sentences")) {
        val compact = maxWidth < 745.dp * LocalDensity.current.fontScale
        val stacked = maxWidth < 525.dp * LocalDensity.current.fontScale
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 18.dp)) {
            LearningRibbon(if (sentences.size == 1) "重点句" else "重点句 ${index + 1} / ${sentences.size}",
                Modifier.testTag("chapter_entry_focus_badge"), practiceInks[1])
            key(current.sentenceId) {
                val en = current.textEn.normalizedEnglishTypography()
                if (stacked) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        PracticeText(en, size = 16)
                        PracticeText(current.textZh, size = 14)
                    }
                } else {
                    PracticeText(en, Modifier.weight(1.4f).verticalScroll(rememberScrollState()),
                        size = if (compact) 16 else 20)
                    Box(Modifier.fillMaxHeight(.54f).width(1.dp).background(RlColor.Border))
                    PracticeText(current.textZh, Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        size = if (compact) 14 else 16)
                }
            }
            if (sentences.size > 1) Box(Modifier.size(44.dp).testTag("chapter_entry_next_focus")
                .clickable(role = Role.Button) { index = (index + 1) % sentences.size }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.ChevronRight, "下一重点句", tint = RlColor.Ink)
            }
        }
    }
}

private val stageArt = listOf(R.drawable.rl_practice_book, R.drawable.rl_practice_mic, R.drawable.rl_practice_write)
private val stageSummary = chapterModuleLabels + mapOf("LR-02" to "讲解", "LR-04" to "抄写", "LR-05" to "听写")

@Composable
internal fun PracticeCards(
    counts: Map<String, Int>, patternAvailable: Boolean, enabled: Boolean, times: List<Int>,
    edited: Set<String>, modifier: Modifier, onEdit: (Int) -> Unit,
) {
    val active = chapterPlanFor(counts, patternAvailable).modules
    val scale = LocalDensity.current.fontScale
    val card: @Composable (Int, Modifier) -> Unit = { index, area ->
        val phase = chapterStudyPhases[index]
        val labels = phase.modules.filter { it in active }.map { stageSummary.getValue(it) }
        val changed = phase.modules.any { it in edited && (it != "LR-07" || patternAvailable) }
        BoxWithConstraints(area.testTag("chapter_entry_phase_$index").clickable(enabled, role = Role.Button) { onEdit(index) }) {
            val small = maxHeight < 190.dp * scale || maxWidth < 228.dp * scale
            // Keep the summaries on one baseline across the three cards. On very narrow
            // stacked cards wrap between module names, not in the middle of “听写”.
            val compactSummary = maxWidth < 154.dp * scale
            val summary = when {
                maxWidth < 125.dp * scale -> labels.chunked(if (labels.all { it.length <= 2 }) 2 else 1)
                    .joinToString("\n") { it.joinToString(" · ") }
                compactSummary -> labels.joinToString("·")
                else -> labels.joinToString(" · ")
            }
            Image(painterResource(R.drawable.rl_practice_paper), null, Modifier.matchParentSize(),
                contentScale = ContentScale.FillBounds)
            Image(painterResource(R.drawable.rl_practice_tape), null,
                Modifier.align(Alignment.TopCenter).fillMaxWidth(.28f).height(maxHeight * .095f)
                    .rotate(when (index) { 0 -> -3f; 1 -> 2f; else -> -1f }).alpha(.65f),
                colorFilter = ColorFilter.tint(practiceInks[index], BlendMode.Modulate), contentScale = ContentScale.FillBounds)
            val inset = maxWidth * (if (maxWidth < 134.dp * scale) .05f else .07f)
            Column(Modifier.fillMaxSize().padding(horizontal = inset, vertical = maxHeight * .098f),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (small) 3.dp else 6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PracticeText(durationText(times[index]), Modifier.weight(1f),
                        if (changed) practiceInks.last() else RlColor.TextSecondary, if (small) 12 else 13, bold = changed)
                    if (enabled) {
                        PracticeText("调整", color = practiceInks[1], size = if (small) 13 else 15, bold = true)
                        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = practiceInks[1])
                    }
                }
                Image(painterResource(stageArt[index]), null,
                    Modifier.weight(1f).fillMaxWidth(.85f).alpha(if (summary.isEmpty()) .55f else 1f),
                    contentScale = ContentScale.Fit)
                PracticeText(phase.label, color = if (summary.isEmpty()) RlColor.TextSecondary else RlColor.Ink,
                    size = if (small) 18 else 22, bold = true)
                PracticeText(summary.ifEmpty { if (enabled) "重新加入" else "已跳过" },
                    color = RlColor.TextSecondary, size = if (small) 12 else 14, centered = true)
            }
        }
    }
    BoxWithConstraints(modifier) {
        if (constraints.hasBoundedHeight) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(maxWidth * .014f)) {
                chapterStudyPhases.indices.forEach { card(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        } else {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                chapterStudyPhases.indices.forEach { card(it, Modifier.widthIn(max = 370.dp * scale).fillMaxWidth().height(205.dp * scale)) }
            }
        }
    }
}
