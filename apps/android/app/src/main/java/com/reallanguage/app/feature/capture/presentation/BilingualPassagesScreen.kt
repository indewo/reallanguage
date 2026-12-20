package com.reallanguage.app.feature.capture.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.reallanguage.app.core.app.rememberConnectionAwareSentenceSpeaker
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.SentenceCheck
import com.reallanguage.app.core.designsystem.SentenceSelectionCount
import com.reallanguage.app.feature.capture.domain.BilingualParagraph
import com.reallanguage.app.feature.learning.presentation.SheetAction
import com.reallanguage.app.feature.learning.presentation.StudySheet
import com.reallanguage.app.feature.learning.presentation.TutorCue
import com.reallanguage.app.feature.learning.presentation.TutorPose
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun BilingualPassagesScreen(
    paragraphs: List<BilingualParagraph>,
    selected: Set<String>,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val speaker = rememberConnectionAwareSentenceSpeaker()
    val owner = LocalLifecycleOwner.current
    var playback by remember { mutableStateOf<Job?>(null) }
    var playing by remember { mutableStateOf<String?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    DisposableEffect(speaker, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { playback?.cancel(); speaker.stop(); playing = null }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); playback?.cancel(); speaker.close() }
    }
    val speak: (String, String) -> Unit = { key, text ->
        playback?.cancel()
        speaker.stop()
        playing = key
        playbackError = null
        playback = scope.launch {
            if (!speaker.play(text)) playbackError = "暂时无法朗读，请检查设备的英语语音。"
            playing = null
        }
    }
    BackHandler(onBack = onBack)

    if (playing != null) TutorCue("听听这句怎么说。", TutorPose.Listen, quiet = true)
    val projection = remember(paragraphs) { paragraphs.map(::englishRows) }
    StudySheet(
        title = "选择学习短句",
        onBack = onBack,
        modifier = Modifier.testTag("bilingual_passages"),
        progress = null,
        onExit = null,
        tutorBesideTask = true,
        footer = {
            SentenceSelectionCount(selected.size)
            SheetAction("继续选择学习目标", onContinue, Modifier.testTag("bilingual_continue"),
                enabled = selected.size in 1..3, primary = true)
        },
    ) {
        val compact = maxWidth < 380.dp
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // Give each utterance its own scroll target, including on paragraphs taller than the sheet.
                LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(end = 5.dp).testTag("bilingual_scroll")) {
                    paragraphs.forEachIndexed { index, paragraph ->
                        item {
                            if (index > 0) HorizontalDivider(color = RlColor.Border.copy(alpha = .8f))
                            Text(paragraph.textZh, Modifier.padding(start = 36.dp, end = 6.dp, top = 7.dp, bottom = 2.dp),
                                color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif,
                                fontSize = 14.sp, lineHeight = 20.sp)
                        }
                        items(projection[index].size) { rowIndex ->
                            val row = projection[index][rowIndex]
                            val key = row.sentenceId ?: "context-$index-$rowIndex"
                            val checked = row.sentenceId in selected
                            EnglishRow(row, checked, checked || selected.size < 3, playing == key,
                                onToggle = { row.sentenceId?.let(onSelect) },
                                onSpeak = { speak(key, row.text) }, compact = compact)
                        }
                    }
                }
                CaptureScrollHint(list.scrollIndicatorState, list.isScrollInProgress,
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(3.dp))
            }
            playbackError?.let { error ->
                Text(error, color = RlColor.ActionVivid, fontSize = 13.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }
}

private data class EnglishRowContent(val sentenceId: String?, val text: String)
private val paragraphWhitespace = Regex("\\s+")

/** Preserve surrounding context when only part of a coherent English paragraph is eligible. */
private fun englishRows(paragraph: BilingualParagraph): List<EnglishRowContent> = buildList {
    val english = paragraph.textEn.trim().replace(paragraphWhitespace, " ")
    var position = 0
    for (sentence in paragraph.sentences) {
        val phrase = sentence.textEn.trim().replace(paragraphWhitespace, " ")
        if (phrase.isEmpty()) continue
        val match = english.indexOf(phrase, startIndex = position)
        if (match < 0) continue
        val before = english.substring(position, match).trim()
        if (before.isNotEmpty()) add(EnglishRowContent(null, before))
        add(EnglishRowContent(sentence.id, phrase))
        position = match + phrase.length
    }
    val remaining = english.substring(position).trim()
    if (remaining.isNotEmpty()) add(EnglishRowContent(null, remaining))
}


@Composable
private fun EnglishRow(row: EnglishRowContent, checked: Boolean, canSelect: Boolean, playing: Boolean,
    onToggle: () -> Unit, onSpeak: () -> Unit, compact: Boolean) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp))
        .background(if (checked) RlColor.SecondaryContainer.copy(alpha = .55f) else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically) {
        val selectable = row.sentenceId?.let {
            Modifier.toggleable(checked, enabled = canSelect, role = Role.Checkbox, onValueChange = { onToggle() })
                .testTag("bilingual_sentence_$it")
        } ?: Modifier
        Row(Modifier.weight(1f).then(selectable).heightIn(min = 48.dp)
            .padding(start = 7.dp, top = 5.dp, bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (row.sentenceId != null) SentenceCheck(checked, canSelect) else Spacer(Modifier.width(19.dp))
            Text(row.text, color = RlColor.Ink, fontFamily = EditorialFont.English, letterSpacing = 0.sp,
                fontSize = if (compact) 15.sp else 16.sp, lineHeight = if (compact) 20.sp else 22.sp)
        }
        IconButton(onClick = onSpeak, modifier = Modifier.size(48.dp)
            .testTag("bilingual_play_${row.sentenceId ?: row.text}")
            .semantics { stateDescription = if (playing) "正在朗读" else "可朗读" }) {
            Box(Modifier.size(27.dp).background(if (playing) RlColor.ActionVivid else Color(0xFF435F77), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, "朗读 ${row.text}", Modifier.size(17.dp), tint = Color.White)
            }
        }
    }
}
