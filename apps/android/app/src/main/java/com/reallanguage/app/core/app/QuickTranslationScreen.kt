package com.reallanguage.app.core.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.reallanguage.app.core.designsystem.RlPaperBackground
import com.reallanguage.app.feature.capture.data.ScreenshotOcr
import com.reallanguage.app.feature.diary.domain.DiaryDictationResult
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind
import com.reallanguage.app.feature.learning.data.AndroidSentenceSpeaker
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal const val TranslationLimit = 1600

/** Kept at the signed-in desk, so going to a book or a learning session preserves the page. */
internal class QuickTranslationState {
    var input by mutableStateOf("")
        private set
    var result by mutableStateOf<QuickTranslationResult?>(null)
        private set
    var sourceEnglish by mutableStateOf(false)
        private set
    private var appliedDefault: Boolean? = null
    private var restoredEntryId: String? = null
    private val pages = mutableStateListOf<InsightRequest>()
    private val loaded = mutableMapOf<InsightRequest, TranslationInsight>()
    private val replacements = mutableMapOf<InsightRequest, String>()
    val page get() = pages.lastOrNull()
    val insight get() = loaded[page]
    fun applyDefault(english: Boolean) {
        if (appliedDefault != english) {
            appliedDefault = english
            setDirection(english)
        }
    }

    fun setDirection(english: Boolean) {
        sourceEnglish = english
        result?.let { input = it.pair.text(english) }
    }

    /** A recovered translation already has an accepted sentence. Never regenerate it or replace an open draft. */
    fun restore(route: HomeDiaryRoute.QuickTranslation) {
        val study = route.restoredStudy ?: return
        if (restoredEntryId == route.entryId) return
        restoredEntryId = route.entryId
        if (input.isNotBlank() || result != null) return
        val draft = study.chapters.flatMap { it.sentences }.singleOrNull { it.isFocus } ?: return
        val english = draft.candidates.singleOrNull { it.candidateId == study.selections[draft.unitId] }?.textEn ?: return
        input = study.text
        translated(QuickTranslationResult(TranslationPair(english, draft.textZh),
            study = study.copy(sourceReturnRoute = route.copy(restoredStudy = null))))
    }

    fun edit(value: String) {
        input = value
        result = null
        pages.clear()
        loaded.clear()
        replacements.clear()
    }

    fun translated(value: QuickTranslationResult) {
        result = value
        // If pasted/dictated content used the other language, match the actual bilingual pair.
        if (input.any { it in '\u4e00'..'\u9fff' }) sourceEnglish = false
        else if (input.any { it in 'A'..'Z' || it in 'a'..'z' }) sourceEnglish = true
    }

    fun selectDefinition(definition: TranslationDefinition) {
        val current = result ?: return
        if (definition !in current.definitions) return
        result = current.copy(pair = current.pair.copy(chinese = definition.chinese))
        if (!sourceEnglish) input = definition.chinese
    }

    fun insightEntry(request: InsightRequest, entry: String): String = replacements[request] ?: entry

    suspend fun show(request: InsightRequest, fetch: suspend () -> TranslationInsight) {
        if (loaded[request] == null) {
            try {
                val item = fetch()
                currentCoroutineContext().ensureActive()
                loaded[request] = item
            } catch (problem: TranslationProblem) {
                // Unknown network outcomes reuse the command. Only a confirmed invalid
                // generation needs a fresh key on the user's next explicit request.
                if (problem.rejectedOutput) replacements[request] = UUID.randomUUID().toString()
                throw problem
            }
        }
        val existing = pages.indexOf(request)
        if (existing < 0) pages.add(request)
        else while (pages.lastIndex > existing) back()
    }

    fun back() {
        if (pages.isNotEmpty()) pages.removeAt(pages.lastIndex)
    }

    fun reset() {
        edit("")
        appliedDefault = null
        restoredEntryId = null
        sourceEnglish = false
    }
}

internal data class TranslationCommands(
    val openBook: (Boolean) -> Unit,
    val study: () -> Unit,
    val save: () -> Unit,
    val inspect: (InsightRequest) -> Unit,
    val speak: (String, Boolean) -> Unit,
    val playing: String?,
    val saved: Boolean,
    val busy: Boolean,
)

@Composable
internal fun QuickTranslationScreen(
    graph: ProductionAppGraph,
    route: HomeDiaryRoute.QuickTranslation,
    state: QuickTranslationState,
    defaultSourceEnglish: Boolean,
    header: @Composable () -> Unit,
    onBack: () -> Unit,
    onBook: (Boolean) -> Unit,
    onStudy: (HomeDiaryRoute) -> Unit,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dictation = remember(graph) { graph.translationVoice() }
    val vocabulary = remember(graph) { graph.personalVocabulary() }
    val english = remember(graph) { graph.remoteSentenceSpeaker(graph.playbackEligibility()) }
    val chinese = remember(graph) { lazy { AndroidSentenceSpeaker(context, graph.playbackEligibility()) } }
    var playing by remember { mutableStateOf<String?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }
    var task by remember { mutableStateOf<Job?>(null) }
    var recording by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var voiceConfirmation by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf<(() -> Unit)?>(null) }
    val result = state.result
    val page = state.page
    val detail = state.insight
    val lexical = detail as? TranslationInsight.Lexical
    val kind = lexical?.kind ?: result?.kind.takeIf { detail == null }
    // A generated explanation may paraphrase the selected dictionary meaning.
    // Use the same saved sense on both screens.
    val saveCandidate = when {
        kind == null -> null
        lexical == null || (result?.kind == kind && lexical.term.english == result.pair.english) -> result?.pair
        else -> lexical.term
    }
    var saved by remember(saveCandidate) { mutableStateOf(false) }
    LaunchedEffect(defaultSourceEnglish, route.entryId) {
        state.applyDefault(defaultSourceEnglish)
        state.restore(route)
    }
    LaunchedEffect(saveCandidate) {
        if (saveCandidate != null) {
            try {
                if (vocabulary.contains(saveCandidate.english, saveCandidate.chinese)) saved = true
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { failure = "无法读取词汇本，请重试。" }
        }
    }
    fun clearFailure() { failure = null; retry = null }
    fun stopSpeech() {
        playJob?.cancel()
        playing = null
        english.stop()
        if (chinese.isInitialized()) chinese.value.stop()
    }
    fun speak(text: String, isEnglish: Boolean) {
        val wasPlaying = text == playing
        stopSpeech()
        if (wasPlaying || busy || recording) return
        clearFailure()
        playing = text
        playJob = scope.launch {
            try {
                val ok = if (isEnglish) text.translationSpeechChunks().all { english.play(it) }
                    else chinese.value.play(text, locale = Locale.SIMPLIFIED_CHINESE)
                if (!ok) failure = "朗读失败，请重试。"
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { failure = "朗读失败，请重试。" }
            finally { if (playing == text) playing = null }
        }
    }
    fun stopCapture() {
        if (recording) dictation.cancel()
        recording = false
    }
    DisposableEffect(lifecycle, graph) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { stopCapture(); stopSpeech() }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            dictation.cancel()
            english.close()
            if (chinese.isInitialized()) chinese.value.close()
            cameraFile?.let { File(it).delete() }
        }
    }
    fun runTask(fallback: String, retryable: Boolean = false, block: suspend () -> Unit) {
        if (busy || recording) return
        focus.clearFocus()
        stopSpeech()
        clearFailure()
        busy = true
        task = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: IOException) {
                failure = error.message?.takeIf { it.any { ch -> ch in '\u4e00'..'\u9fff' } } ?: fallback
                if (retryable && error !is CaptureContentBlocked && (error !is TranslationProblem || error.canRetry)) {
                    retry = { runTask(fallback, true, block) }
                }
            }
            catch (_: Exception) {
                failure = fallback
                if (retryable) retry = { runTask(fallback, true, block) }
            }
            finally { busy = false }
        }
    }
    fun translate() {
        val input = state.input.trim()
        if (input.isEmpty()) return
        focus.clearFocus()
        if (state.result != null) return
        runTask("翻译失败，请重试。", retryable = true) {
            val translated = graph.translateText(input, route)
            currentCoroutineContext().ensureActive()
            state.translated(translated)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        recording = granted && dictation.start()
        if (!recording) failure = "无法录音，请检查麦克风权限。"
    }
    fun toggleVoice() {
        clearFailure()
        focus.clearFocus()
        stopSpeech()
        if (!recording) {
            permission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        recording = false
        runTask("未能识别语音，请重试。") {
            val recognized = dictation.finish(UUID.randomUUID().toString())
            if (recognized is DiaryDictationResult.Recognized) {
                voiceConfirmation = true
                confirmation = recognized.transcript
            } else failure = "未能识别语音，请重试。"
        }
    }
    fun uri(file: File) = FileProvider.getUriForFile(context, context.packageName + ".translation-photo", file)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = cameraFile?.let(::File)
        cameraFile = null
        if (file != null) {
            if (!ok) file.delete()
            else runTask("未识别到文字，请重新拍照。") {
                try {
                    val text = ScreenshotOcr.read(context.contentResolver, listOf(uri(file)))
                    voiceConfirmation = false
                    confirmation = text
                } catch (error: IOException) {
                    failure = "未识别到文字，请重新拍照。"
                } finally { file.delete() }
            }
        }
    }
    fun takePhoto() {
        clearFailure()
        focus.clearFocus()
        stopSpeech()
        try {
            val directory = File(context.cacheDir, "translation-photo").apply { mkdirs() }
            val file = File.createTempFile("photo-", ".jpg", directory)
            cameraFile = file.absolutePath
            camera.launch(uri(file))
        } catch (_: Exception) {
            cameraFile?.let { File(it).delete() }
            cameraFile = null
            failure = "无法打开相机，请检查设备。"
        }
    }
    fun back() {
        clearFailure()
        stopSpeech()
        when {
            recording -> stopCapture()
            busy -> task?.cancel()
            page != null -> state.back()
            else -> onBack()
        }
    }
    BackHandler(enabled = page != null || busy || recording, onBack = ::back)
    val commands = TranslationCommands(
        openBook = onBook,
        study = {
            result?.study?.let { study ->
                val owner = graph.currentSessionOwner()
                runTask("学习进度读取失败，请重试。") {
                    if (!graph.isSessionOwnerCurrent(owner)) return@runTask
                    val destination = study.translationDestination(context, requireNotNull(owner.accountId))
                    currentCoroutineContext().ensureActive()
                    if (state.result === result && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                        graph.isSessionOwnerCurrent(owner)) onStudy(destination)
                }
            }
        },
        save = {
            if (saveCandidate != null && kind != null) runTask("词条保存失败，请重试。") {
                if (vocabulary.save(saveCandidate.english, saveCandidate.chinese, kind)) saved = true
                else failure = "词条保存失败，请重试。"
            }
        },
        inspect = { request ->
            clearFailure()
            if (request.pair.english.length > 1800 || request.pair.chinese.length > 1800 ||
                (request.term?.length ?: 0) > 150) failure = "内容过长，请选择短一些的句子。"
            else runTask("暂时无法加载讲解，请重试。", retryable = true) {
                state.show(request) { graph.loadTranslationInsight(request, state.insightEntry(request, route.entryId)) }
            }
        },
        speak = ::speak, playing = playing, saved = saved, busy = busy || recording,
    )
    RlPaperBackground(showCornerCollage = false) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            val margin = (maxWidth * .031f).coerceIn(12.dp, 42.dp)
            val keyboard = maxHeight < 270.dp
            Column(Modifier.fillMaxSize().padding(horizontal = margin)) {
                if (page != null && detail != null && result != null) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        key(page) { TranslationDetails(result, page, detail, commands, ::back) }
                    }
                } else {
                    if (!keyboard) header()
                    TranslationNotebook(
                        state, commands, recording, ::takePhoto, ::toggleVoice, ::translate,
                        onEdit = {
                            clearFailure()
                            if (it.length > TranslationLimit) failure = "请缩短到 $TranslationLimit 字以内。"
                            else { if (playing != null) stopSpeech(); state.edit(it) }
                        },
                        onSwap = { clearFailure(); focus.clearFocus(); stopSpeech(); state.setDirection(!state.sourceEnglish) },
                        onDefinition = { clearFailure(); stopSpeech(); state.selectDefinition(it) },
                        onCopy = {
                            result?.pair?.text(!state.sourceEnglish)?.let {
                                context.getSystemService(ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("译文", it))
                                Toast.makeText(context, "已复制译文", Toast.LENGTH_SHORT).show()
                            }
                        },
                        keyboard = keyboard,
                    )
                }
                if (!busy) failure?.let { text ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(text, Modifier.weight(1f).testTag("translation-error"), color = TranslationRed,
                            fontSize = 14.sp, lineHeight = 18.sp)
                        retry?.let { action -> DeskAction("重试", action, color = TranslationBlue, compact = true) }
                        DeskAction("关闭", ::clearFailure, compact = true)
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = TranslationSage)
        }
    }
    confirmation?.let { text ->
        TranslationConfirmation(voiceConfirmation, text,
            onChange = { confirmation = it },
            onClose = { confirmation = null },
            onRetry = { confirmation = null; if (voiceConfirmation) toggleVoice() else takePhoto() },
            onConfirm = { state.edit(text); confirmation = null; translate() })
    }
}
