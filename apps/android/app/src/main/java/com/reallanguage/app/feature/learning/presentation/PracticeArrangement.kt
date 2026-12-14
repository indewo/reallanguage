package com.reallanguage.app.feature.learning.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.reallanguage.app.core.app.chapterModuleLabels
import com.reallanguage.app.core.app.chapterPracticeRepetitions
import com.reallanguage.app.core.app.chapterStudyPhases
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor

internal val practiceInks = listOf(Color(0xFF596647), Color(0xFF4D697F), Color(0xFFAD523B))
private val forest = practiceInks.first()
private val cream = Color(0xFFFCF8EF)
private val line = Color(0xFFD9CEBC)
private val rounded = RoundedCornerShape(6.dp)

internal fun durationText(halfMinutes: Int): String = when (halfMinutes) {
    0 -> "已跳过"
    1 -> "约半分钟"
    else -> "约 " + (halfMinutes / 2) + (if (halfMinutes % 2 == 1) ".5" else "") + " 分钟"
}

private fun practiceLabel(id: String) = when (id) {
    "LR-02" -> "原句示范"
    "LR-05" -> "听写播放"
    else -> chapterModuleLabels.getValue(id)
}

private fun valueLabel(id: String, n: Int): String = when {
    id == "LR-08" -> if (n > 0) "开启" else "跳过"
    n == 0 -> if (id == "LR-02") "不自动播" else "跳过"
    else -> "$n ${chapterPracticeRepetitions.getValue(id).unit}"
}

private fun practiceTip(id: String, n: Int, global: Boolean): String = when {
    n == 0 && id == "LR-02" -> "保留讲解，点发音可听原句。"
    n == 0 -> (if (global) "新章节" else "本章") + "跳过" + chapterModuleLabels.getValue(id) + "。"
    id == "LR-02" -> "讲解时，原句自动播放 $n 遍。"
    id == "LR-05" -> "听写和订正各播放 $n 遍。"
    id == "LR-06" || id == "LR-09" -> {
        val action = if (id == "LR-06") "复述" else "回应"
        if (n == 1) "每句直接独立$action。" else "每句先练 ${n - 1} 轮，再独立$action 1 轮。"
    }
    id == "LR-07" -> "每个句式最多 $n 个场景，先指读，再回应。"
    id == "LR-08" -> "最后写出全章重点句。"
    else -> "每个重点句" + practiceLabel(id) + " " + valueLabel(id, n) + "。"
}

@Composable
internal fun PracticeArrangement(
    counts: Map<String, Int>,
    enabled: Boolean,
    onChanged: (String, Int) -> Unit,
    patternAvailable: Boolean = true,
    estimate: ((Map<String, Int>) -> List<Int>)? = null,
    showCards: Boolean = false,
    edited: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
) {
    val global = estimate == null
    var phaseIndex by remember { mutableStateOf<Int?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    val times = estimate?.invoke(counts)
    if (showCards && times != null) {
        PracticeCards(counts, patternAvailable, enabled, times, edited, modifier) {
            phaseIndex = it
            selected = null
        }
    } else BoxWithConstraints(modifier) {
        val scale = LocalDensity.current.fontScale
        val twoColumns = maxWidth >= 455.dp * scale
        val sideTitle = maxWidth >= 340.dp * scale
        val compact = maxWidth < 600.dp * scale
        val size = if (compact) 14 else 16
        val controlWidth = (if (compact) 90.dp else 110.dp) * scale.coerceAtLeast(1f)
        Column(Modifier.fillMaxWidth()) {
            if (global) {
                Row(Modifier.fillMaxWidth().padding(bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    PracticeText("默认练习安排", Modifier.weight(1f), size = size + 3, bold = true)
                    PracticeText("用于新章节", color = RlColor.TextSecondary, size = size - 2)
                }
            }
            chapterStudyPhases.forEachIndexed { index, phase ->
                if (global || index > 0) HorizontalDivider(color = line)
                val heading: @Composable () -> Unit = {
                    Column(if (sideTitle) Modifier.width((if (compact) 94.dp else 125.dp) * scale)
                        else Modifier.padding(top = 8.dp)) {
                        PracticeText(phase.label, color = practiceInks[index], size = size, bold = true)
                        if (times != null) PracticeText(durationText(times[index]), color = RlColor.TextSecondary, size = size - 2)
                    }
                }
                if (!sideTitle) heading()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (sideTitle) heading()
                    Column(Modifier.weight(1f)) {
                        for (row in phase.modules.chunked(if (twoColumns) 2 else 1)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 36.dp)) {
                                row.forEach { id ->
                                    val n = counts.getValue(id)
                                    val missing = id == "LR-07" && !patternAvailable
                                    val available = enabled && !missing
                                    val tag = if (global) "settings-practice-count-$id" else "chapter_entry_stage_$id"
                                    Row(Modifier.weight(1f).heightIn(min = 46.dp).padding(vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        PracticeText(practiceLabel(id), Modifier.weight(1f),
                                            color = if (missing || n == 0) RlColor.TextSecondary else RlColor.Ink, size = size)
                                        val control = Modifier.width(controlWidth).heightIn(min = 40.dp).testTag(tag)
                                        when {
                                            missing -> PracticeText("无句式", control.wrapContentHeight(), RlColor.TextSecondary, size, centered = true)
                                            id == "LR-08" -> WritingSwitch(n, available, control) { onChanged(id, it) }
                                            else -> Row(control.background(Color(0xFFF0EDE2), rounded)
                                                .clickable(enabled = available, role = Role.Button) {
                                                    selected = id
                                                    phaseIndex = index
                                                }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                PracticeText(valueLabel(id, n), Modifier.weight(1f),
                                                    if (n == 0) RlColor.TextSecondary else forest, size, centered = true)
                                                if (available) Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = forest)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    phaseIndex?.takeIf { enabled }?.let { index ->
        PracticeEditor(index, selected, counts, estimate, patternAvailable, onDismiss = { phaseIndex = null }) { values ->
            // Never pin an untouched value to a chapter when saving its siblings.
            chapterStudyPhases[index].modules.forEach { id ->
                if (values[id] != counts[id]) onChanged(id, values.getValue(id))
            }
            phaseIndex = null
        }
    }
}

@Composable
private fun WritingSwitch(n: Int, enabled: Boolean, modifier: Modifier, onChanged: (Int) -> Unit) {
    Row(modifier.toggleable(n == 1, enabled, Role.Switch) { onChanged(if (it) 1 else 0) }
        .semantics { contentDescription = "完整书写" },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        PracticeText(valueLabel("LR-08", n), color = forest, size = 14)
        Box(Modifier.width(40.dp).height(23.dp).background(if (n == 1) forest else line, CircleShape).padding(3.dp)) {
            Box(Modifier.size(17.dp).align(if (n == 1) Alignment.CenterEnd else Alignment.CenterStart).background(cream, CircleShape))
        }
    }
}

@Composable
private fun PracticeEditor(
    index: Int, selected: String?, counts: Map<String, Int>, estimate: ((Map<String, Int>) -> List<Int>)?,
    patternAvailable: Boolean, onDismiss: () -> Unit, onDone: (Map<String, Int>) -> Unit,
) {
    val phase = chapterStudyPhases[index]
    val global = estimate == null
    var draft by remember { mutableStateOf(counts) }
    var picker by remember { mutableStateOf<String?>(null) }
    var highlighted by remember { mutableStateOf(selected) }
    fun apply(id: String, n: Int) {
        draft = draft + (id to n)
        highlighted = id
    }
    PracticeDialog(phase.label, estimate?.invoke(draft)?.get(index)?.let(::durationText), onDismiss,
        footer = {
            val tip = highlighted?.let { practiceTip(it, draft.getValue(it), global) }
                ?: if (global) "用于新章节" else "仅本章生效"
            Row(verticalAlignment = Alignment.CenterVertically) {
                PracticeText(tip, Modifier.weight(1f), RlColor.TextSecondary, 13)
                LearningAction("完成", { onDone(draft) }, Modifier.width(100.dp).testTag("practice-editor-done"), primary = true)
            }
        }) {
        phase.modules.forEach { id ->
            HorizontalDivider(color = line)
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                val n = draft.getValue(id)
                PracticeText(practiceLabel(id), Modifier.weight(1f), color = when {
                    highlighted == id -> practiceInks.last()
                    n == 0 -> RlColor.TextSecondary
                    else -> RlColor.Ink
                }, size = 16)
                val control = Modifier.width(174.dp).heightIn(min = 44.dp)
                when {
                    id == "LR-07" && !patternAvailable -> PracticeText("无句式", control.wrapContentHeight(), RlColor.TextSecondary, centered = true)
                    id == "LR-08" -> WritingSwitch(n, true, control.testTag("practice-editor-toggle")) { apply(id, it) }
                    else -> Row(control.background(Color(0xFFFFFDF8), rounded).border(1.dp, line, rounded),
                        verticalAlignment = Alignment.CenterVertically) {
                        for (step in -1..1) {
                            val allowed = n + step in 0..chapterPracticeRepetitions.getValue(id).maximum
                            val op = when (step) { -1 -> "减少"; 1 -> "增加"; else -> "选择" }
                            val text = when (step) { -1 -> "−"; 1 -> "+"; else -> valueLabel(id, n) }
                            val element = if (step == 0) Modifier.weight(1f) else Modifier.width(44.dp)
                            Box(element.heightIn(min = 44.dp).testTag("practice-editor-$id-$step")
                                .clickable(enabled = allowed, role = Role.Button) {
                                    if (step == 0) picker = id else apply(id, n + step)
                                }.semantics { contentDescription = op + practiceLabel(id) + "次数" },
                                contentAlignment = Alignment.Center) {
                                PracticeText(text, color = if (allowed) forest else line, size = if (step == 0) 15 else 23,
                                    centered = true)
                            }
                        }
                    }
                }
            }
        }
    }
    picker?.let { id ->
        val spec = chapterPracticeRepetitions.getValue(id)
        val prefix = if (global) "settings_practice_repeat" else "chapter_entry_repeat"
        val off = if (id == "LR-02") "关闭自动示范" else if (global) "默认跳过" else "本章跳过"
        PracticeDialog(practiceLabel(id) + when (spec.unit) {
            "轮" -> "轮数"; "遍" -> "遍数"; "个场景" -> "场景数"; else -> "次数"
        }, null, { picker = null }, maxWidth = 400.dp) {
            val choice: @Composable (Int, Modifier) -> Unit = { n, modifier ->
                val active = draft[id] == n
                Box(modifier.heightIn(min = 44.dp).background(if (active) forest else Color.White, rounded)
                    .border(1.dp, line, rounded).testTag("${prefix}_${id}_$n").clickable(role = Role.Button) {
                        apply(id, n)
                        picker = null
                    }, contentAlignment = Alignment.Center) {
                    PracticeText(if (n == 0) off else n.toString(), color = if (active) cream else RlColor.Ink)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (n in 1..spec.maximum) choice(n, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            choice(0, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PracticeDialog(
    title: String, duration: String?, onDismiss: () -> Unit, maxWidth: Dp = 486.dp,
    footer: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).widthIn(max = maxWidth).fillMaxWidth()
            .background(cream, RoundedCornerShape(10.dp)).border(1.dp, line, RoundedCornerShape(10.dp))
            .padding(horizontal = 19.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PracticeText(title, size = 19, bold = true)
                if (duration != null) PracticeText(duration, Modifier.padding(start = 14.dp), RlColor.TextSecondary, 14)
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, "取消调整", tint = RlColor.TextSecondary)
                }
            }
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()), content = content)
            footer?.invoke()
        }
    }
}

@Composable
internal fun PracticeText(text: String, modifier: Modifier = Modifier, color: Color = RlColor.Ink,
    size: Int = 15, bold: Boolean = false, centered: Boolean = false) {
    Text(text, modifier, color = color, fontFamily = EditorialFont.Serif, fontSize = size.sp,
        lineHeight = (size + 5).sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start)
}
