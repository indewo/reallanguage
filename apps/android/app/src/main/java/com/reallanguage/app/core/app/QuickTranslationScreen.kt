package com.reallanguage.app.core.app

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.EditorialPageHeader
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlPaperBackground
import com.reallanguage.app.feature.diary.domain.DiaryDictationResult
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind
import com.reallanguage.app.feature.formation.domain.isPlausibleVocabularyDisplay
import com.reallanguage.app.feature.formation.domain.LearningTarget
import com.reallanguage.app.feature.formation.domain.LearningTargetType
import com.reallanguage.app.feature.formation.domain.LearningTargetExtractionResult
import com.reallanguage.app.feature.formation.domain.CandidateExample
import com.reallanguage.app.feature.safety.domain.SourceContentShape
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class QuickTranslationState {
    var input by mutableStateOf("")
    var result by mutableStateOf<QuickTranslationResult?>(null)
    fun reset() {
        input = ""
        result = null
    }
}

internal data class QuickTranslationResult(
    val english: String,
    val chinese: String,
    val kind: VocabularyKind?,
    val study: HomeDiaryRoute.LearningTargets? = null,
    val targets: List<LearningTarget> = emptyList(),
    val example: CandidateExample? = null,
    val saved: Boolean = false,
    val savedTargets: Set<String> = emptySet(),
)

@Composable
internal fun QuickTranslationScreen(
    graph: ProductionAppGraph,
    route: HomeDiaryRoute.QuickTranslation,
    state: QuickTranslationState,
    onBack: () -> Unit,
    onBook: (Boolean) -> Unit,
    onStudy: (HomeDiaryRoute.LearningTargets) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dictation = remember(graph, route) { graph.translationVoice() }
    val vocabulary = remember(graph, route) { graph.personalVocabulary() }
    var busy by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    DisposableEffect(dictation) { onDispose { dictation.cancel() } }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        recording = granted && dictation.start()
        if (!recording) message = "无法录音，请检查麦克风权限"
    }
    fun toggleVoice() {
        if (!recording) {
            permission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        recording = false
        busy = true
        scope.launch {
            try {
                when (val recognized = dictation.finish(UUID.randomUUID().toString())) {
                    is DiaryDictationResult.Recognized -> confirmation = recognized.transcript.take(1000)
                    DiaryDictationResult.Failed -> message = "未能识别语音，请重试"
                }
            } finally { busy = false }
        }
    }
    fun translate() {
        val input = state.input.trim()
        if (input.isEmpty() || busy || recording) return
        message = null
        busy = true
        scope.launch {
            try {
                val local = graph.lookupTranslationTerm(input)
                val result = if (local != null) {
                    QuickTranslationResult(local.display, local.meaningZh,
                        if (local.itemType == "FIXED_EXPRESSION") VocabularyKind.FIXED_EXPRESSION else VocabularyKind.WORD)
                } else {
                    val passages = graph.capturePassages(route.entryId, input, CaptureOrigin.DIARY, SourceContentShape.ARTICLE, route)
                    val english = passages.paragraphs.joinToString("\n") { it.textEn }
                    val chinese = passages.paragraphs.joinToString("\n") { it.textZh }
                    val sentence = passages.paragraphs.flatMap { it.sentences }.singleOrNull()
                    val study = sentence?.let {
                        passages.copy(
                            selected = setOf(it.id),
                            paragraphs = passages.paragraphs.map { paragraph ->
                                paragraph.copy(sentences = paragraph.sentences.map { aligned ->
                                    aligned.copy(textEn = english, textZh = chinese)
                                })
                            },
                        ).learningTargets().copy(sourceReturnRoute = route)
                    }
                    val extracted = study?.let { graph.translationTargets(it) } as? LearningTargetExtractionResult.Extracted
                    val lexical = extracted?.targets.orEmpty().filter { it.type != LearningTargetType.PATTERN }
                    val exact = lexical.firstOrNull { it.display.trim().equals(english.trim(), ignoreCase = true) }
                    val kind = when {
                        exact != null -> VocabularyKind.valueOf(exact.type.name)
                        english.isPlausibleVocabularyDisplay() && english.matches(Regex("[a-zA-Z]+(?:[-'’][a-zA-Z]+)*")) -> VocabularyKind.WORD
                        else -> null
                    }
                    QuickTranslationResult(english, chinese, kind, study, lexical.take(3), exact?.candidateExample)
                }
                state.result = result
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = failure.message ?: "翻译失败，请重试"
            } finally {
                busy = false
            }
        }
    }
    RlPaperBackground(showCornerCollage = false) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            val compact = maxWidth < 560.dp
            val notebookButtons: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TranslationButton("词汇本", { onBook(false) }, enabled = !busy && !recording)
                    TranslationButton("句式本", { onBook(true) }, enabled = !busy && !recording)
                }
            }
            Column(Modifier.widthIn(max = 820.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EditorialPageHeader("随手翻译", onBack, trailing = if (compact) null else notebookButtons)
                if (compact) Box(Modifier.align(Alignment.End)) { notebookButtons() }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        state.input, { state.input = it.take(1000) }, Modifier.weight(1f).testTag("quick-translation-input"),
                        enabled = !busy && !recording, placeholder = { Text("输入想翻译的内容") },
                        maxLines = 3,
                    )
                    if (!compact) {
                        TranslationButton(if (recording) "结束录音" else "语音输入", ::toggleVoice, enabled = !busy)
                        TranslationButton("翻译", ::translate, primary = true, enabled = !busy && !recording && state.input.isNotBlank())
                    }
                }
                if (compact) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TranslationButton(if (recording) "结束录音" else "语音输入", ::toggleVoice, enabled = !busy)
                    TranslationButton("翻译", ::translate, primary = true, enabled = !busy && !recording && state.input.isNotBlank())
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(it, color = RlColor.Error) }
                state.result?.let { result ->
                    Surface(color = Color(0xFFF9F1E3), shape = MaterialTheme.shapes.small) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            result.kind?.let { Text(if (it == VocabularyKind.WORD) "单词" else "固定搭配", color = RlColor.Secondary) }
                            Text(result.english, color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 24.sp)
                            Text(result.chinese, color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 17.sp)
                            result.example?.let {
                                Text(it.textEn, color = RlColor.Ink, fontFamily = EditorialFont.Serif)
                                Text(it.textZh, color = RlColor.Secondary, fontFamily = EditorialFont.Serif)
                            }
                            if (result.kind == null) result.targets.forEach { target ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text("${target.display} · ${target.explanationZh}", Modifier.weight(1f))
                                    if (target.targetId in result.savedTargets) {
                                        TranslationButton("在词汇本查看", { onBook(false) }, enabled = !busy)
                                    } else TranslationButton("加入词汇本", {
                                        busy = true
                                        scope.launch {
                                            try {
                                                if (vocabulary.save(target.display, target.explanationZh, VocabularyKind.valueOf(target.type.name))) {
                                                    state.result = result.copy(savedTargets = result.savedTargets + target.targetId)
                                                } else message = "词条保存失败，请重试"
                                            } finally { busy = false }
                                        }
                                    }, enabled = !busy && !recording)
                                }
                            }
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                if (result.kind != null) {
                                    if (result.saved) {
                                        Text("已加入词汇本", Modifier.padding(end = 8.dp))
                                        TranslationButton("在词汇本查看", { onBook(false) }, enabled = !busy)
                                    } else TranslationButton("加入词汇本", {
                                        busy = true
                                        scope.launch {
                                            try {
                                                if (vocabulary.save(result.english, result.chinese, result.kind)) {
                                                    state.result = result.copy(saved = true)
                                                } else message = "词条保存失败，请重试"
                                            } finally { busy = false }
                                        }
                                    }, primary = true, enabled = !busy && !recording)
                                } else result.study?.let { study ->
                                    if (result.english.isPlausibleVocabularyDisplay() && result.english.lastOrNull() !in setOf('.', '?', '!')) {
                                        if (result.saved) {
                                            TranslationButton("在词汇本查看", { onBook(false) }, enabled = !busy)
                                        } else TranslationButton("存为固定搭配", {
                                            busy = true
                                            scope.launch {
                                                try {
                                                    if (vocabulary.save(result.english, result.chinese, VocabularyKind.FIXED_EXPRESSION)) {
                                                        state.result = result.copy(saved = true)
                                                    } else message = "词条保存失败，请重试"
                                                } finally { busy = false }
                                            }
                                        }, enabled = !busy && !recording)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    TranslationButton("用这句开始学习", { onStudy(study) },
                                        primary = true, enabled = !busy && !recording)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    confirmation?.let { text ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text("确认识别结果") },
            text = { OutlinedTextField(text, { confirmation = it.take(1000) }, label = { Text("识别结果") }) },
            confirmButton = {
                TextButton({ state.input = text; confirmation = null; translate() }, enabled = text.isNotBlank()) { Text("确认并翻译") }
            },
            dismissButton = { TextButton({ confirmation = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun TranslationButton(label: String, onClick: () -> Unit, primary: Boolean = false, enabled: Boolean = true) {
    if (primary) Button(onClick, Modifier.heightIn(min = 44.dp), enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA94F39)), shape = MaterialTheme.shapes.small) {
        Text(label, fontFamily = EditorialFont.Serif)
    } else OutlinedButton(onClick, Modifier.heightIn(min = 44.dp), enabled = enabled, shape = MaterialTheme.shapes.small) {
        Text(label, fontFamily = EditorialFont.Serif)
    }
}
