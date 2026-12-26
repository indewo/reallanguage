package com.reallanguage.app.feature.knowledge.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.EditorialPageHeader
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.core.designsystem.RlFont
import com.reallanguage.app.core.designsystem.RlPaperBackground
import com.reallanguage.app.core.designsystem.RlShape
import com.reallanguage.app.feature.knowledge.data.AndroidVocabularyDetailRepository
import com.reallanguage.app.feature.knowledge.data.VocabularyArtwork
import com.reallanguage.app.feature.knowledge.data.VocabularyDetail
import com.reallanguage.app.feature.knowledge.data.VocabularyDetailFailure
import com.reallanguage.app.feature.knowledge.data.VocabularyDetailResult
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind
import com.reallanguage.app.feature.knowledge.domain.VocabularySenseRecord
import kotlinx.coroutines.delay

@Composable
internal fun VocabularyDetailScreen(
    sense: VocabularySenseRecord,
    repository: AndroidVocabularyDetailRepository,
    onBack: () -> Unit,
    onSpeakWord: () -> Unit,
    onPronunciation: (String) -> Unit,
    pronunciationBusy: Boolean,
    pronunciationFailed: Boolean,
) {
    var detail by remember(sense.senseId) { mutableStateOf<VocabularyDetailResult<VocabularyDetail>?>(null) }
    var image by remember(sense.senseId) { mutableStateOf<VocabularyDetailResult<VocabularyArtwork>?>(null) }
    var textAttempt by remember(sense.senseId) { mutableIntStateOf(0) }
    var imageAttempt by remember(sense.senseId) { mutableIntStateOf(0) }
    var regenerate by remember(sense.senseId) { mutableStateOf(false) }
    val loaded = (detail as? VocabularyDetailResult.Ready)?.value
    LaunchedEffect(repository, sense.senseId, textAttempt) {
        val replace = regenerate
        detail = null
        image = null
        detail = waitForVocabularyOperation { firstAttempt ->
            repository.load(sense, regenerate = firstAttempt && replace)
        }
    }
    val commandId = loaded?.takeIf { it.memory != null }?.commandId
    LaunchedEffect(repository, commandId, imageAttempt) {
        image = null
        if (commandId != null) image = waitForVocabularyOperation { repository.loadImage(commandId) }
    }

    RlPaperBackground(showCornerCollage = false) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 6.dp)
            .testTag("vocabulary-learning-detail"),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val title = if (sense.kind == VocabularyKind.FIXED_EXPRESSION) "搭配详情" else "单词详情"
            EditorialPageHeader(title, onBack, backLabel = "词汇本", backTestTag = "vocabulary-learning-back")
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val compact = maxWidth < 540.dp || LocalDensity.current.fontScale > 1.35f
                val artHeight = (maxHeight - 108.dp).coerceAtLeast(146.dp)
                run {
                    val wordCard: @Composable () -> Unit = {
                        WordMemoryCard(sense, loaded, image, artHeight, onSpeakWord = onSpeakWord,
                            canPlayWord = !sense.pronunciationText.isNullOrBlank() && !pronunciationBusy,
                            onRetryImage = { imageAttempt++ },
                            onRefreshDetail = { regenerate = true; textAttempt++ },
                            pronunciationFailed = pronunciationFailed)
                    }
                    val explanationCard: @Composable () -> Unit = {
                        when (val result = detail) {
                            null -> DetailStatus("正在整理词条用法")
                            is VocabularyDetailResult.Failed -> DetailStatus(
                                result.reason.detailMessage,
                                retryLabel = when {
                                    result.reason.canRegenerate -> "重新生成"
                                    result.reason == VocabularyDetailFailure.RECONCILIATION -> "查询原请求"
                                    else -> "重试"
                                },
                                onRetry = { regenerate = result.reason.canRegenerate; textAttempt++ },
                            )
                            is VocabularyDetailResult.Ready -> UsageCard(result.value, pronunciationBusy) {
                                onPronunciation(result.value.exampleEn)
                            }
                        }
                    }
                    val usage: @Composable () -> Unit = {
                        val recall = sense.effectiveLearnedCount > 0 && loaded?.source?.saved == true
                        if (loaded != null && (recall || !loaded.source.saved)) SourceCard(loaded, sense.englishForm, true, recall)
                        explanationCard()
                        if (!recall && loaded?.source?.saved == true) SourceCard(loaded, sense.englishForm, true)
                    }
                    if (compact) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            wordCard()
                            usage()
                        }
                    } else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(.34f).verticalScroll(rememberScrollState())) { wordCard() }
                        Column(Modifier.weight(.66f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) { usage() }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceCard(detail: VocabularyDetail, target: String, compact: Boolean, recall: Boolean = false) {
    var revealed by remember(detail, recall) { mutableStateOf(false) }
    DetailPaper {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (recall) "试着用这个词说出原句" else if (detail.source.saved) "学习原句" else "示例语境", color = RlColor.SecondaryPressed,
                fontFamily = EditorialFont.Serif, fontSize = 12.sp)
            val english: @Composable () -> Unit = {
                Text(highlightTarget(detail.source.en, target), color = RlColor.Ink, fontFamily = RlFont.Brand,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
            }
            val chinese: @Composable () -> Unit = {
                Text(detail.source.zh, color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 21.sp)
            }
            if (recall) {
                chinese()
                if (revealed) english()
                TextButton({ revealed = !revealed }) { Text(if (revealed) "收起英文" else "看原句") }
            } else if (compact) {
                english()
                chinese()
            } else Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.weight(1.55f)) { english() }
                VerticalDivider(Modifier.fillMaxHeight(), color = RlColor.Divider)
                Box(Modifier.weight(1f)) { chinese() }
            }
        }
    }
}

@Composable
private fun WordMemoryCard(
    sense: VocabularySenseRecord,
    detail: VocabularyDetail?,
    image: VocabularyDetailResult<VocabularyArtwork>?,
    artHeight: androidx.compose.ui.unit.Dp,
    onSpeakWord: () -> Unit,
    canPlayWord: Boolean,
    onRetryImage: () -> Unit,
    onRefreshDetail: () -> Unit,
    pronunciationFailed: Boolean,
) = DetailPaper {
    Column {
        Column(Modifier.fillMaxWidth().background(Color(0xFF425D50)).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(sense.englishForm, Modifier.weight(1f), color = RlColor.Surface, fontFamily = RlFont.Brand,
                    fontWeight = FontWeight.Bold, fontSize = if (sense.englishForm.length > 8) 19.sp else 23.sp, lineHeight = 27.sp)
                PronunciationButton("听单词", onSpeakWord, canPlayWord, "vocabulary-detail-play-word")
            }
            val metadata = listOfNotNull(
                detail?.phonetic ?: sense.phonetic?.takeIf(String::isNotBlank),
                sense.partOfSpeech.takeIf(String::isNotBlank) ?: detail?.partOfSpeech,
            )
            Text(detail?.contextualMeaning ?: sense.meaningZh, color = RlColor.Surface, fontFamily = EditorialFont.Serif, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
            if (metadata.isNotEmpty()) Text(metadata.joinToString(" · "), color = RlColor.Surface,
                fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 19.sp)
            if (pronunciationFailed) Text("发音失败，请重试", color = RlColor.Surface, fontSize = 12.sp)
        }
        if (detail?.memory != null) {
            val illustrationSize = Modifier.height(artHeight)
            Box(Modifier.fillMaxWidth().then(illustrationSize).background(RlColor.NoteContainer), contentAlignment = Alignment.Center) {
                when (image) {
                    null -> Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = RlColor.Primary)
                        Text("正在绘制记忆插画", color = RlColor.TextSecondary, fontSize = 13.sp)
                    }
                    is VocabularyDetailResult.Ready -> Image(image.value.bitmap, contentDescription = image.value.memory.caption,
                        Modifier.fillMaxSize().testTag("vocabulary-mnemonic-image"), contentScale = ContentScale.Fit)
                    is VocabularyDetailResult.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(image.reason.imageMessage, color = RlColor.TextSecondary, fontSize = 13.sp)
                        when (image.reason) {
                            VocabularyDetailFailure.EXPIRED -> TextButton(onRefreshDetail) { Text("重新生成") }
                            VocabularyDetailFailure.RECONCILIATION -> TextButton(onRetryImage) { Text("查询原请求") }
                            VocabularyDetailFailure.UNAVAILABLE -> Unit
                            else -> TextButton(onRetryImage) { Text("重试插画") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageCard(detail: VocabularyDetail, busy: Boolean, onSpeak: () -> Unit) = DetailPaper {
    var notesExpanded by rememberSaveable(detail.commandId) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (detail.source.saved) "通用用法" else "用法", color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(detail.usagePattern, Modifier.fillMaxWidth().background(RlColor.SecondaryContainer)
            .padding(horizontal = 8.dp, vertical = 4.dp), color = RlColor.Ink, fontFamily = EditorialFont.Serif,
            fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp)
        Text(detail.usageZh, color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 13.sp, lineHeight = 19.sp)
        HorizontalDivider(color = RlColor.Divider)
        Text("例句", color = RlColor.SecondaryPressed, fontFamily = EditorialFont.Serif, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(detail.exampleEn, Modifier.weight(1f), color = RlColor.Ink, fontFamily = RlFont.Brand,
                fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 24.sp)
            PronunciationButton("听例句", onSpeak, !busy, "vocabulary-detail-play-example")
        }
        Text(detail.exampleZh, color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 21.sp)
        if (detail.notes.isNotEmpty()) {
            HorizontalDivider(color = RlColor.Divider)
            TextButton({ notesExpanded = !notesExpanded }, Modifier.testTag("vocabulary-detail-usage-notes")) {
                Icon(if (notesExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                    null, Modifier.size(18.dp), tint = RlColor.Ink)
                Text("词形和易错点", color = RlColor.Ink, fontFamily = EditorialFont.Serif)
            }
            if (notesExpanded) detail.notes.forEach {
                Text(it, color = RlColor.Ink, fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 21.sp)
            }
        }
    }
}

@Composable
private fun PronunciationButton(label: String, onSpeak: () -> Unit, enabled: Boolean, tag: String) {
    OutlinedButton(onSpeak, Modifier.testTag(tag), enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        border = BorderStroke(1.dp, RlColor.Border),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = RlColor.Surface,
            contentColor = RlColor.Ink, disabledContainerColor = RlColor.DisabledContainer)) {
        Icon(Icons.Outlined.VolumeUp, null, Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontFamily = EditorialFont.Serif, fontSize = 12.sp)
    }
}

@Composable
private fun DetailPaper(content: @Composable () -> Unit) =
    Surface(Modifier.fillMaxWidth(), shape = RlShape.Panel, color = RlColor.PaperWarm,
        border = BorderStroke(1.dp, RlColor.Border), content = content)

@Composable
private fun DetailStatus(message: String, retryLabel: String? = null, onRetry: (() -> Unit)? = null) =
    DetailPaper {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onRetry == null) CircularProgressIndicator(Modifier.size(23.dp), strokeWidth = 2.dp, color = RlColor.Primary)
            Text(message, color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif, fontSize = 14.sp)
            if (onRetry != null && retryLabel != null) TextButton(onRetry) { Text(retryLabel) }
        }
    }

private suspend fun <T> waitForVocabularyOperation(
    request: suspend (firstAttempt: Boolean) -> VocabularyDetailResult<T>,
): VocabularyDetailResult<T> {
    var result = request(true)
    repeat(6) {
        if ((result as? VocabularyDetailResult.Failed)?.reason != VocabularyDetailFailure.PROCESSING) return result
        delay(2_000)
        result = request(false)
    }
    return result
}

private val VocabularyDetailFailure.detailMessage get() = when (this) {
    VocabularyDetailFailure.RETRY -> "词条用法暂未加载，请重试"
    VocabularyDetailFailure.PROCESSING -> "词条用法仍在整理"
    VocabularyDetailFailure.EXPIRED -> "生成记录已过期"
    VocabularyDetailFailure.INVALID_RESULT -> "暂时没有可用的词条讲解"
    VocabularyDetailFailure.RECONCILIATION -> "这次生成的费用正在核对，可以稍后查询原请求。"
    VocabularyDetailFailure.BALANCE -> "余额不足，暂时无法生成用法"
    VocabularyDetailFailure.UNAVAILABLE -> "词条用法暂不可用"
}

private val VocabularyDetailFailure.imageMessage get() = when (this) {
    VocabularyDetailFailure.RETRY -> "记忆插画暂未加载"
    VocabularyDetailFailure.PROCESSING -> "记忆插画仍在绘制"
    VocabularyDetailFailure.EXPIRED -> "插画请求已过期"
    VocabularyDetailFailure.INVALID_RESULT -> "暂时没有可用的插画"
    VocabularyDetailFailure.RECONCILIATION -> "插画费用正在核对"
    VocabularyDetailFailure.BALANCE -> "余额不足，暂时无法绘制插画"
    VocabularyDetailFailure.UNAVAILABLE -> "记忆插画暂不可用"
}

private val VocabularyDetailFailure.canRegenerate get() =
    this == VocabularyDetailFailure.EXPIRED || this == VocabularyDetailFailure.INVALID_RESULT

private fun highlightTarget(sentence: String, target: String) = buildAnnotatedString {
    fun find(form: String) = Regex("(?<![\\p{L}\\p{N}])$form(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).find(sentence)
    val hit = find(Regex.escape(target)) ?: target.takeIf { it.matches(Regex("[a-zA-Z]{3,}")) }?.let {
        find("${Regex.escape(it)}(?:s|es|ed|ing)")
    }
    if (hit == null) append(sentence) else {
        append(sentence.take(hit.range.first))
        withStyle(SpanStyle(background = RlColor.ReadingWordHighlight, color = RlColor.ActionVividPressed)) {
            append(hit.value)
        }
        append(sentence.substring(hit.range.last + 1))
    }
}
