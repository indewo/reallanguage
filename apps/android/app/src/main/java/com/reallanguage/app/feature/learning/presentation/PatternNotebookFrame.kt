package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.feature.learning.domain.LockedSpeakingPattern
import com.reallanguage.app.feature.learning.domain.PatternPracticeExample
import com.reallanguage.app.feature.learning.domain.SelfAssessmentAbility
import com.reallanguage.app.feature.learning.domain.SelfAssessmentTarget

private val PatternRule = Color(0x9CC9B99E)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val PatternFormulaFont = FontFamily(
    Font(R.font.source_serif_4_variable, weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

internal val PatternSpeakingUiState.promptExample: PatternPracticeExample?
    get() = if (stage == PatternSpeakingStage.READING) {
        examples.firstOrNull { it.exampleId == (readingExampleId ?: feedbackExampleId) }
            ?: examples.firstOrNull { it.exampleId !in completedReadingExampleIds }
            ?: examples.lastOrNull()
    } else currentResponseExample

@Composable
internal fun PatternNotebookFrame(
    state: PatternSpeakingUiState,
    scroll: ScrollState,
    onBack: (() -> Unit)?,
    targetAssessment: @Composable (LockedSpeakingPattern) -> Unit,
    footer: @Composable RowScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    StudySheet(stringResource(R.string.pattern_speaking_title), onBack,
        backEnabled = !state.submitting && !state.recording, tutorBesideTask = true, footer = footer) {
        if (LocalTutor.current != null) {
            GuidedPatternExercise(state, scroll, targetAssessment, content)
        } else {
            PatternColumns(state, scroll, targetAssessment, content)
        }
    }
}

@Composable
private fun GuidedPatternExercise(
    state: PatternSpeakingUiState, scroll: ScrollState,
    targetAssessment: @Composable (LockedSpeakingPattern) -> Unit, content: @Composable () -> Unit,
) {
    val pattern = state.currentPattern
    val example = state.promptExample
    val reading = state.stage == PatternSpeakingStage.READING
    val index = if (reading) state.completedReadingExampleIds.size else state.responseIndex + 1
    val stage = if (reading) "例句指读" else "具体回应"
    Column(Modifier.fillMaxSize().testTag("pattern-exercise-paper")) {
        if (state.recording || state.submitting && example != null) PracticeRecordingStatus(state.recording)
        Column(Modifier.fillMaxWidth().weight(1f).testTag("pattern-exercise-content")
            .verticalScroll(scroll).padding(horizontal = 4.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
            if (example != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    StudyLabel("$stage  |  $index / ${state.examples.size}", Modifier.testTag("pattern-speaking-scene-progress"))
                    Spacer(Modifier.weight(1f))
                    if (pattern != null) Column(Modifier.fillMaxWidth(.47f)) { targetAssessment(pattern) }
                }
            }
            if (pattern != null) {
                FlowRow(Modifier.fillMaxWidth().testTag("learning-focus-${state.currentFocusSentenceId}"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(pattern.structure, fontFamily = PatternFormulaFont, fontWeight = FontWeight.Bold,
                        color = Color(0xFF435F77), fontSize = 16.sp, lineHeight = 22.sp)
                    Text(pattern.explanationZh, fontFamily = EditorialFont.Serif,
                        color = RlColor.TextSecondary, fontSize = 13.sp, lineHeight = 22.sp)
                }
            }
            if (example != null) {
                Column(Modifier.fillMaxWidth().testTag("pattern-scene-scroll")) {
                    if (example.aiPromptEn.isNotBlank()) Text(example.aiPromptEn,
                        color = RlColor.Ink, fontFamily = RlFont.Brand, fontSize = 14.sp, lineHeight = 18.sp)
                    if (example.sceneZh.isNotBlank()) Text(example.sceneZh,
                        color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 18.sp)
                }
                HorizontalDivider(color = PatternRule)
            }
            content()
        }
    }
}

@Composable
private fun BoxWithConstraintsScope.PatternColumns(
    state: PatternSpeakingUiState, scroll: ScrollState,
    targetAssessment: @Composable (LockedSpeakingPattern) -> Unit, content: @Composable () -> Unit,
) {
    val pattern = state.currentPattern
    val compact = maxWidth < 550.dp || maxHeight < 190.dp
    val formulaMaxHeight = maxHeight * .34f
    val reading = state.stage == PatternSpeakingStage.READING
    val current = state.promptExample
    val promptFraction = .42f
    val contextScroll = key(pattern?.patternId, state.stage, current?.exampleId) { rememberScrollState() }
    Column(Modifier.fillMaxSize().testTag("pattern-exercise-paper")) {
        if (pattern != null) {
            key(pattern.patternId) {
                Row(
                    Modifier.fillMaxWidth().heightIn(max = formulaMaxHeight)
                        .verticalScroll(rememberScrollState()).height(IntrinsicSize.Min)
                        .testTag("learning-focus-${state.currentFocusSentenceId}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(pattern.structure, Modifier.weight(.47f).padding(end = 14.dp),
                        fontFamily = PatternFormulaFont, color = Color(0xFF435F77), fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 16.sp else 17.sp, lineHeight = 22.sp)
                    VerticalDivider(color = PatternRule)
                    Text(pattern.explanationZh, Modifier.weight(.53f).padding(start = 18.dp),
                        fontFamily = EditorialFont.Serif, color = RlColor.Ink,
                        fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                        style = TextStyle(lineBreak = LineBreak.Heading))
                }
            }
            HorizontalDivider(Modifier.padding(top = 4.dp, bottom = if (compact) 5.dp else 9.dp), color = PatternRule)
        }
        if (state.recording || state.submitting && current != null) {
            PracticeRecordingStatus(state.recording)
        }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            if (current != null) {
                BoxWithConstraints(Modifier.weight(promptFraction).fillMaxHeight().padding(end = if (compact) 10.dp else 17.dp)) {
                    val gap = if (compact || maxHeight < 170.dp) 4.dp else 6.dp
                    val assessmentLimit = maxHeight - minOf(42.dp, maxHeight * .32f)
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val viewportHeight = maxHeight
                            Column(Modifier.fillMaxSize()
                                .testTag("pattern-scene-scroll").verticalScroll(contextScroll)) {
                                Column(Modifier.fillMaxWidth().heightIn(min = viewportHeight),
                                    verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically)) {
                                    val number = if (reading) state.completedReadingExampleIds.size else state.responseIndex + 1
                                    val stage = if (reading) "例句指读" else "具体回应"
                                    StudyLabel("$stage  |  $number / ${state.examples.size}", Modifier.testTag("pattern-speaking-scene-progress"))
                                    Text(current.aiPromptEn.ifBlank { current.sceneZh }, color = RlColor.Ink,
                                        fontFamily = if (current.aiPromptEn.isBlank()) EditorialFont.Serif else RlFont.Brand,
                                        fontWeight = FontWeight.Medium, fontSize = if (compact) 14.sp else 15.sp,
                                        lineHeight = if (compact) 18.sp else 19.sp, letterSpacing = (-.15).sp)
                                }
                                if (current.aiPromptEn.isNotBlank() && current.sceneZh.isNotBlank()) {
                                    Text(current.sceneZh, Modifier.padding(top = 6.dp), color = RlColor.TextSecondary,
                                        fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 20.sp)
                                }
                            }

                        }
                        // Reserve space before measuring the prompt. Even a long failure notice stays reachable.
                        if (pattern != null) key(pattern.patternId) {
                            Column(Modifier.fillMaxWidth().heightIn(max = assessmentLimit)
                                .verticalScroll(rememberScrollState())) { targetAssessment(pattern) }
                        }
                    }
                }
                VerticalDivider(color = PatternRule)
            }
            Column(
                Modifier.weight(1f - promptFraction).fillMaxHeight().padding(start = if (current == null) 0.dp else if (compact) 10.dp else 20.dp)
                    .testTag("pattern-exercise-content").verticalScroll(scroll),
                verticalArrangement = Arrangement.Center,
            ) {
                content()
            }

        }
    }
}

/** Pattern explanations already appear above both columns. Keep the two abilities independent. */
@Composable
internal fun PatternAssessmentActions(
    state: TargetSelfAssessmentUiState,
    targets: List<SelfAssessmentTarget>,
    enabled: Boolean,
    onAction: (TargetSelfAssessmentAction) -> Unit,
) {
    if (state.failed) {
        Text("自评未能保存或读取，请重试。", color = RlColor.Error, fontSize = 13.sp)
        LearningAction("重试自评", { onAction(TargetSelfAssessmentAction.Retry) }, enabled = enabled && !state.busy)
    }
    targets.forEach { target ->
        FlowRow(
            Modifier.fillMaxWidth(), maxItemsInEachRow = 2,
            horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            target.abilities.forEach { ability ->
                val assessed = ability in target.assessedAbilities
                val label = when (ability) {
                    SelfAssessmentAbility.MEANING_WRITING -> if (assessed) "暂定已会" else "会了"
                    SelfAssessmentAbility.PATTERN_WRITING -> if (assessed) "会写：暂定已会" else "我会写"
                    SelfAssessmentAbility.PATTERN_SPEAKING -> if (assessed) "会说：暂定已会" else "我会说"
                }
                val available = enabled && !state.busy && !state.failed && !assessed
                Box(
                    Modifier.weight(1f).widthIn(min = with(LocalDensity.current) { 39.sp.toDp() } + 10.dp)
                        .heightIn(min = 32.dp)
                        .border(1.dp, if (assessed) Color(0xFFB3C1A5) else Color(0xFFB7A990), RoundedCornerShape(5.dp))
                        .clickable(enabled = available, role = Role.Button) {
                            onAction(TargetSelfAssessmentAction.Mark(target.targetId, ability))
                        }.padding(horizontal = 4.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (assessed) Color(0xFF50664A) else Color(0xFF435F77).copy(alpha = if (available) 1f else .65f),
                        fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Decoration is selected only from bundled art; it never triggers image generation. */
internal fun learningThemeArtwork(text: String, templateId: String? = null): Int {
    val selected = templateId?.let { sceneArtworkPresets[it] }
    if (selected != null) return if (templateId == "shopping" && coffeeArtworkWords.containsMatchIn(text))
        R.drawable.rl_coffee_polaroid_20261124 else selected.first
    if (templateId != null) return R.drawable.rl_diary_open_notebook
    val matches = sceneArtworkPresets.values.filter { it.second.containsMatchIn(text) }
    return if (matches.size == 1) {
        if (coffeeArtworkWords.containsMatchIn(text)) R.drawable.rl_coffee_polaroid_20261124 else matches.single().first
    } else R.drawable.rl_diary_open_notebook
}
private val coffeeArtworkWords = Regex("(?i)\\b(coffee|café|cafe|latte|americano)\\b|咖啡|拿铁")

// Same eight preset IDs as PublicSceneTemplates. Ambiguous source text stays neutral.
internal val sceneArtworkPresets = linkedMapOf(
    "work" to (R.drawable.rl_scene_response_office to Regex("(?i)\\b(office|meeting|colleague|project|deadline)\\b|工作|会议|同事|项目")),
    "learning" to (R.drawable.rl_v73_learning_open_book to Regex("(?i)\\b(classroom|homework|assignment|study group)\\b|课堂|作业|学习小组")),
    "social" to (R.drawable.home_scene_collage_v2 to Regex("(?i)\\b(party|introduce myself|greeting)\\b|社交|自我介绍|聚会")),
    "planning" to (R.drawable.rl_daily_reminder_calendar_collage_v2 to Regex("(?i)\\b(reschedule|schedule|cancel|arrangement)\\b|改期|安排时间|取消计划")),
    "travel" to (R.drawable.rl_scene_travel_ephemera to Regex("(?i)\\b(hotel|airport|subway|train|taxi|ticket)\\b|酒店|机场|地铁|车票|旅行")),
    "shopping" to (R.drawable.rl_billing_receipt_20261124 to Regex("(?i)\\b(coffee|café|cafe|latte|americano|shopping|restaurant|purchase)\\b|咖啡|拿铁|购物|餐厅")),
    "help" to (R.drawable.home_scene_collage_v2 to Regex("(?i)\\b(ask for help|repeat that|confirm information)\\b|请求帮助|核对信息|请再说一遍")),
    "services" to (R.drawable.rl_billing_receipt_20261124 to Regex("(?i)\\b(repair|customer service|complaint)\\b|维修|客服|投诉")),
)
