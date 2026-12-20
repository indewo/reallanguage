package com.reallanguage.app.feature.knowledge.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.*
import com.reallanguage.app.feature.knowledge.domain.KnowledgeStatus
import com.reallanguage.app.feature.knowledge.domain.VocabularyEntry
import com.reallanguage.app.feature.knowledge.domain.VocabularySenseRecord
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull

private val alphabet = ('A'..'Z').toList()
private val vocabularySenseMinHeight = 42.dp
private val vocabularyStatusHeight = 36.dp
private val vocabularyRailWidth = 58.dp

@Composable
private fun vocabularyCardPainter(): BitmapPainter {
    val bitmap = ImageBitmap.imageResource(R.drawable.rl_vocabulary_card_paper_r11)
    return remember(bitmap) { BitmapPainter(bitmap, IntOffset(10, 25), IntSize(1746, 841)) }
}

@Composable
private fun vocabularyPaperPainter() : BitmapPainter {
    val bitmap = ImageBitmap.imageResource(R.drawable.rl_vocabulary_search_paper_r11)
    return remember(bitmap) { BitmapPainter(bitmap, IntOffset(8, 294), IntSize(1872, 256)) }
}

@Composable
private fun vocabularyTapePainter() : BitmapPainter {
    val bitmap = ImageBitmap.imageResource(R.drawable.rl_vocabulary_terracotta_tape_r11)
    return remember(bitmap) { BitmapPainter(bitmap, IntOffset(88, 210), IntSize(1818, 370)) }
}

@Composable
private fun vocabularyBeigeTapePainter(): BitmapPainter {
    val bitmap = ImageBitmap.imageResource(R.drawable.rl_vocabulary_beige_tape_r11)
    return remember(bitmap) { BitmapPainter(bitmap, IntOffset(92, 167), IntSize(1984, 382)) }
}

@Composable
private fun vocabularyUnderlinePainter(): BitmapPainter {
    val bitmap = ImageBitmap.imageResource(R.drawable.rl_vocabulary_underline_r11)
    return remember(bitmap) { BitmapPainter(bitmap, IntOffset(60, 318), IntSize(2054, 80)) }
}

@Composable
fun VocabularyBookScreen(state: VocabularyBookUiState, onAction: (VocabularyBookAction) -> Unit) {
    VocabularyBookContent(state, onAction, rememberLazyListState())
}

@Composable
internal fun VocabularyBookContent(
    state: VocabularyBookUiState,
    onAction: (VocabularyBookAction) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onOpenDetail: ((VocabularySenseRecord) -> Unit)? = null,
) {
    if (state.adding) PersonalVocabularyAddDialog(state, onAction)
    var visibleInitial by remember { mutableStateOf(state.selectedInitial) }
    LaunchedEffect(state.selectedInitial) { visibleInitial = state.selectedInitial }
    RlPaperBackground(showCornerCollage = false) {
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime))
            .background(Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 1480.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VocabularyBookHeader(state, onAction)
            if (state.mutationFailed && !state.adding) Text("词条保存失败，请重试", color = RlColor.Error)
            VocabularyPlaybackMessage(state, onAction)
            when {
                state.loading -> LoadingRow()
                state.loadFailed -> LoadFailure(onAction)
                state.entries.isEmpty() -> Text(
                    if (state.appliedQuery.isBlank()) stringResource(R.string.vocabulary_book_empty)
                    else stringResource(R.string.vocabulary_book_no_search_result, state.appliedQuery),
                )
                else -> Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        VocabularySenseList(
                            state, onAction, { visibleInitial = it },
                            Modifier.weight(1f).fillMaxWidth(),
                            listState, onOpenDetail,
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun VocabularyBookHeader(state: VocabularyBookUiState, onAction: (VocabularyBookAction) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 760.dp || LocalDensity.current.fontScale > 1.35f
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            com.reallanguage.app.core.designsystem.EditorialPageHeader(stringResource(R.string.vocabulary_book_title),
                { onAction(VocabularyBookAction.ReturnHomeRequested) }, backContentDescription = "返回首页", backTestTag = "vocabulary-book-back")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                VocabularySearchBar(state, onAction, Modifier.weight(1f), compact)
                TextButton({ onAction(VocabularyBookAction.AddRequested) }) { Text("添加词条") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val kinds = com.reallanguage.app.feature.knowledge.domain.VocabularyKind.entries
                (listOf(null) + kinds).forEach { kind ->
                    androidx.compose.material3.FilterChip(state.kind == kind,
                        { onAction(VocabularyBookAction.FilterChanged(kind)) },
                        { Text(kind?.let { if (it == kinds.first()) "单词" else "固定搭配" } ?: "全部") })
                }
            }
        }
    }
}

@Composable
private fun VocabularySearchBar(
    state: VocabularyBookUiState,
    onAction: (VocabularyBookAction) -> Unit,
    modifier: Modifier,
    compact: Boolean,
) {
    val actionWidth = if (compact) 58.dp else 64.dp
    val controlHeight = maxOf(38.dp, 32.dp * LocalDensity.current.fontScale)
    Row(
        modifier.height(controlHeight).testTag("vocabulary-search-bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.weight(1f).fillMaxHeight().testTag("vocabulary-search-input"),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                vocabularyPaperPainter(), null,
                Modifier.matchParentSize(),
                contentScale = ContentScale.FillBounds,
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Search, null, tint = RlColor.TextSecondary, modifier = Modifier.size(20.dp))
                BasicTextField(
                    value = state.query,
                    onValueChange = { onAction(VocabularyBookAction.QueryChanged(it)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = RlColor.Ink, fontSize = 14.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onAction(VocabularyBookAction.SearchRequested) }),
                    decorationBox = { inner ->
                        if (state.query.isEmpty()) Text(
                            stringResource(R.string.vocabulary_book_search_hint),
                            color = RlColor.TextSecondary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.testTag("vocabulary-search-hint"),
                        )
                        inner()
                    },
                )
            }
        }
        Box(
            Modifier.width(actionWidth).fillMaxHeight()
                .testTag("vocabulary-search-clear")
                .clickable(
                    enabled = state.query.isNotEmpty() || state.appliedQuery.isNotEmpty(),
                    onClick = { onAction(VocabularyBookAction.ClearSearchRequested) },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.vocabulary_book_search_clear),
                color = if (state.query.isNotEmpty() || state.appliedQuery.isNotEmpty())
                    RlColor.TextSecondary else RlColor.TextSecondary.copy(alpha = .38f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Box(
            Modifier.width(actionWidth).fillMaxHeight().clip(RoundedCornerShape(7.dp))
                .background(RlColor.Secondary)
                .clickable(
                    enabled = !state.loading && !state.loadingMore,
                    onClick = { onAction(VocabularyBookAction.SearchRequested) },
                )
                .testTag("vocabulary-search-submit"),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(R.drawable.rl_olive_torn_paper), null,
                Modifier.matchParentSize(),
                contentScale = ContentScale.FillBounds,
                alpha = .18f,
            )
            Text(
                stringResource(R.string.vocabulary_book_search_action),
                color = RlColor.OnSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.zIndex(1f),
            )
        }
    }
}

@Composable
private fun VocabularySenseList(
    state: VocabularyBookUiState,
    onAction: (VocabularyBookAction) -> Unit,
    onVisibleInitialChanged: (Char) -> Unit,
    modifier: Modifier = Modifier,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onOpenDetail: ((VocabularySenseRecord) -> Unit)?,
) {
    LaunchedEffect(listState, state.entries) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .mapNotNull { state.entries.getOrNull(it)?.englishForm?.firstOrNull()?.uppercaseChar() }
            .distinctUntilChanged().collect(onVisibleInitialChanged)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.testTag("vocabulary-sense-list"),
        contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(state.entries, key = { _, entry -> entry.englishForm.lowercase() }) { index, entry ->
            if (index == state.entries.lastIndex && state.hasMore && !state.loadingMore) {
                LaunchedEffect(state.entries.size, state.appliedQuery, state.selectedInitial) {
                    onAction(VocabularyBookAction.LoadMoreRequested)
                }
            }
            VocabularyEntryGroup(
                entry,
                state,
                onAction,
                longestHeadword = state.longestHeadword,
                showPaperclip = index % 3 == 2,
                onOpenDetail = onOpenDetail,
            )
        }
        if (state.loadingMore) item(key = "vocabulary-loading-more") { LoadingMoreRow() }
    }
}

@Composable
private fun VocabularyEntryGroup(
    entry: VocabularyEntry,
    state: VocabularyBookUiState,
    onAction: (VocabularyBookAction) -> Unit,
    longestHeadword: String,
    showPaperclip: Boolean = false,
    onOpenDetail: ((VocabularySenseRecord) -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val stacked = maxWidth < 520.dp || LocalDensity.current.fontScale > 1.35f
    val selected = state.expandedSense?.takeIf { record -> entry.senses.any { it.senseId == record.senseId } }
    val entryRequester = remember { BringIntoViewRequester() }
    var entrySize by remember(entry.englishForm) { mutableStateOf(IntSize.Zero) }
    val anchorHeight = with(LocalDensity.current) { 120.dp.toPx() }
    LaunchedEffect(selected?.senseId, entrySize.width) {
        if (selected != null && entrySize.width > 0) {
            // Reveal the selected word's identity first. A long detail expands below it
            // and is read with the outer list, rather than scrolling its word out of view.
            entryRequester.bringIntoView(Rect(0f, 0f, entrySize.width.toFloat(), anchorHeight.coerceAtMost(entrySize.height.toFloat())))
        }
    }
    Column(
        Modifier.bringIntoViewRequester(entryRequester).onSizeChanged { entrySize = it }
            .testTag("vocabulary-entry-${entry.englishForm.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (stacked) {
            // Large accessibility text gets the full width, not a shrunken font
            // or a mid-word break in the narrow left-hand column.
            VocabularyWordCell(entry, state.loading, onAction,
                Modifier.fillMaxWidth().height(IntrinsicSize.Min), longestHeadword, compactIdentity = true)
            VocabularyMeaningCell(entry, state, onAction,
                Modifier.fillMaxWidth().height(IntrinsicSize.Min), showPaperclip)
        } else Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 98.dp),
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            val wordWeight = headwordColumnWeight(longestHeadword.ifBlank { entry.englishForm })
            VocabularyWordCell(
                entry,
                state.loading,
                onAction,
                Modifier.weight(wordWeight).fillMaxHeight(),
                longestHeadword,
            )
            VocabularyMeaningCell(
                entry,
                state,
                onAction,
                Modifier.weight(2f - wordWeight).fillMaxHeight(),
                showPaperclip,
            )
        }
        selected?.let { InlineVocabularyDetail(it, state.loading, onAction, onOpenDetail) }
    }
    }
}

@Composable
private fun VocabularyWordCell(
    entry: VocabularyEntry,
    loading: Boolean,
    onAction: (VocabularyBookAction) -> Unit,
    modifier: Modifier,
    longestHeadword: String,
    compactIdentity: Boolean = false,
) {
    VocabularyCardPaper(modifier.testTag("vocabulary-word-${entry.englishForm.lowercase()}"), tape = true) {
      var cellWidthPx by remember(entry.englishForm, longestHeadword) { mutableIntStateOf(0) }
      val density = LocalDensity.current
      Box(Modifier.fillMaxSize().onSizeChanged { cellWidthPx = it.width }) {
        val pronunciation = entry.sharedPronunciationSense()
        val cellWidth = with(density) { cellWidthPx.toDp() }
        val availableHeadwordWidth = (cellWidth - 50.dp - if (pronunciation == null) 0.dp else 56.dp)
            .coerceAtLeast(48.dp)
        val headwordSize = fittedHeadwordSize(
            headword = entry.englishForm,
            poolReference = longestHeadword,
            availableWidth = availableHeadwordWidth,
            maximumSize = if (compactIdentity) 32.sp else 40.sp,
        )
        Column(Modifier.fillMaxSize().padding(horizontal = 25.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                entry.englishForm, color = RlColor.Ink,
                modifier = Modifier.weight(1f).testTag("vocabulary-word-label-${entry.englishForm.lowercase()}"),
                fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold,
                fontSize = headwordSize,
                lineHeight = (headwordSize.value * 1.08f).sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
                pronunciation?.let { sense ->
                    VocabularyPronunciationButton(sense, loading, onAction)
                }
            }
            entry.sharedPhonetic()?.let {
                Text(it, color = RlColor.Ink, fontSize = 15.sp, lineHeight = 20.sp,
                    modifier = Modifier.fillMaxWidth().testTag("vocabulary-phonetic-${entry.englishForm.lowercase()}"))
            }
            if (entry.senses.size <= 2 || compactIdentity) Image(vocabularyUnderlinePainter(), null,
                Modifier.width(86.dp).height(3.dp), contentScale = ContentScale.FillBounds)
            if (entry.senses.size > 2 && !compactIdentity) {
                // Decoration participates in measurement: a long headword or
                // phonetic can never run beneath an absolutely positioned footer.
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                    Image(vocabularyUnderlinePainter(), null, Modifier.width(86.dp).height(5.dp),
                        contentScale = ContentScale.FillBounds,
                        colorFilter = ColorFilter.tint(RlColor.NoteAccent))
                    Spacer(Modifier.weight(1f))

                }
            }
        }
      }
    }
}

internal fun headwordColumnWeight(poolReference: String): Float = when {
    poolReference.length >= 22 -> 1.16f
    poolReference.length >= 18 -> 1.08f
    poolReference.length >= 14 -> .94f
    poolReference.length >= 11 -> .86f
    else -> .76f
}

@Composable
private fun fittedHeadwordSize(
    headword: String,
    poolReference: String,
    availableWidth: Dp,
    maximumSize: TextUnit,
): TextUnit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val availableWidthPx = with(density) { availableWidth.toPx() }.coerceAtLeast(1f)
    val benchmark = listOf(poolReference.trim(), headword.trim()).filter(String::isNotEmpty)
    val family = EditorialFont.Serif
    return remember(benchmark, availableWidthPx, maximumSize, density.fontScale) {
        (maximumSize.value.toInt() downTo 12).firstOrNull { size ->
            benchmark.all { text ->
                measurer.measure(
                    text = text,
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = family,
                        fontWeight = FontWeight.Bold,
                        fontSize = size.sp,
                    ),
                    softWrap = false,
                    maxLines = 1,
                ).size.width <= availableWidthPx
            }
        }?.sp ?: 12.sp
    }
}

/** A vocabulary paper has no baked-in tape, spine or padding. All layers are
 * measured with their owner, so rows can grow without moving decoration into text. */
@Composable
private fun VocabularyCardPaper(
    modifier: Modifier,
    tape: Boolean = false,
    spine: Boolean = false,
    paperclip: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier) {
        Image(vocabularyCardPainter(), null,
            Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        if (spine) Box(Modifier.matchParentSize()) {
            Image(painterResource(R.drawable.rl_torn_blue), null,
                Modifier.width(10.dp).fillMaxHeight().padding(vertical = 5.dp),
                contentScale = ContentScale.Crop)
            Image(vocabularyBeigeTapePainter(), null,
                Modifier.align(Alignment.TopEnd).padding(end = 12.dp).offset(y = (-7).dp)
                    .width(56.dp).height(17.dp).graphicsLayer { rotationZ = 12f },
                contentScale = ContentScale.FillBounds)
        }
        if (tape) Image(vocabularyTapePainter(), null,
            Modifier.align(Alignment.TopEnd).padding(end = 26.dp).offset(y = (-6).dp)
                .width(72.dp).height(20.dp).graphicsLayer { rotationZ = 3f }, contentScale = ContentScale.FillBounds)
        content()
        if (paperclip) Image(painterResource(R.drawable.rl_home_scene_paperclip), null,
            Modifier.align(Alignment.TopEnd).padding(end = 4.dp).offset(y = (-4).dp)
                .width(12.dp).height(29.dp).graphicsLayer { rotationZ = 22f },
            contentScale = ContentScale.Fit)
    }
}

@Composable
private fun VocabularyMeaningCell(
    entry: VocabularyEntry,
    state: VocabularyBookUiState,
    onAction: (VocabularyBookAction) -> Unit,
    modifier: Modifier,
    showPaperclip: Boolean = false,
) {
    VocabularyCardPaper(modifier.testTag("vocabulary-meaning-${entry.englishForm.lowercase()}"),
        spine = true, paperclip = showPaperclip) {
      Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 18.dp, top = 10.dp, bottom = 12.dp),
          verticalArrangement = Arrangement.Center) {
        val sharedPhonetic = entry.sharedPhonetic()
        entry.senses.forEachIndexed { index, sense ->
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = vocabularySenseMinHeight)
                    .clickable { onAction(VocabularyBookAction.SenseSelected(sense.senseId)) }
                    .testTag("vocabulary-sense-${sense.senseId}"),
                contentAlignment = Alignment.Center,
            ) { Row(
                Modifier.fillMaxWidth().padding(horizontal = 0.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${index + 1}", color = RlColor.Primary, fontFamily = RlFont.Brand,
                    fontSize = 17.sp, modifier = Modifier.width(24.dp),
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        sense.partOfSpeech.takeIf(String::isNotBlank)?.let { PartOfSpeechChip(it, index) }
                        Text(
                            sense.meaningZh, color = RlColor.Ink, fontSize = 16.sp, lineHeight = 21.sp,
                            modifier = Modifier.weight(1f).testTag("vocabulary-meaning-text-${sense.senseId}"),
                        )
                    }
                    if (sharedPhonetic == null) Row(verticalAlignment = Alignment.CenterVertically) {
                        sense.phonetic?.takeIf(String::isNotBlank)?.let {
                            Text(it, color = RlColor.TextSecondary, fontSize = 12.sp,
                                modifier = Modifier.weight(1f))
                        }
                        if (entry.sharedPronunciationSense() == null && !sense.pronunciationText.isNullOrBlank()) {
                            VocabularyPronunciationButton(sense, state.loading, onAction,
                                Modifier.testTag("vocabulary-sense-pronunciation-${sense.senseId}"))
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                VocabularyStatusSeal(sense.status, sense.effectiveLearnedCount)
            } }
            if (index != entry.senses.lastIndex) HorizontalDivider(color = RlColor.Divider)
        }
      }
    }
}

@Composable
private fun VocabularyStatusSeal(status: KnowledgeStatus, count: Int) {
    val (icon, tint, container) = when (status) {
        KnowledgeStatus.NOT_STARTED -> Triple(Icons.Outlined.BookmarkBorder, Color(0xFF6C5746), Color(0xFFF2E9DD))
        KnowledgeStatus.LEARNING -> Triple(Icons.Outlined.DonutLarge, Color(0xFF2F72A8), Color(0xFFDCE9F4))
        KnowledgeStatus.TENTATIVE -> Triple(Icons.Outlined.StarOutline, RlColor.NoteAccent, RlColor.NoteContainer)
        KnowledgeStatus.MASTERED -> Triple(Icons.Outlined.DoneAll, RlColor.Secondary, RlColor.SecondaryContainer)
    }
    Box(
        modifier = Modifier.widthIn(min = 108.dp).heightIn(min = vocabularyStatusHeight)
            .testTag("vocabulary-status-${status.name.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        Image(vocabularyPaperPainter(), null, Modifier.matchParentSize(),
            contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.tint(container, BlendMode.Modulate))
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Surface(shape = CircleShape, color = Color.Transparent, border = BorderStroke(1.dp, tint)) {
                Icon(icon, null, tint = tint, modifier = Modifier.padding(3.dp).size(16.dp))
            }
            Text(status.display(count), color = tint, fontWeight = FontWeight.Medium, fontSize = 12.sp,
                lineHeight = 16.sp)
        }
    }
}

@Composable
private fun PartOfSpeechChip(label: String, index: Int) {
    val colors = listOf(RlColor.PrimaryContainerStrong, Color(0xFFDCE9E1), Color(0xFFF0DDAE), Color(0xFFF1C7B9))
    Surface(color = colors[index % colors.size], shape = RoundedCornerShape(5.dp)) {
        Text(
            label, Modifier.padding(horizontal = 9.dp, vertical = 3.dp), color = RlColor.Ink,
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 16.sp,
        )
    }
}

@Composable
private fun VocabularyPronunciationButton(
    sense: VocabularySenseRecord,
    loading: Boolean,
    onAction: (VocabularyBookAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = { onAction(VocabularyBookAction.SensePronunciationRequested(sense.senseId)) },
        enabled = !loading,
        modifier = modifier.size(48.dp).testTag("vocabulary-group-pronunciation-${sense.senseId}")
            .semantics { contentDescription = "播放 ${sense.englishForm} 的美式发音" },
    ) {
        Box(Modifier.size(34.dp).shadow(1.dp, CircleShape)
            .background(Color(0xFF2F72A8), CircleShape).border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.VolumeUp, null, tint = Color.White, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
private fun InlineVocabularyDetail(
    sense: VocabularySenseRecord,
    loading: Boolean,
    onAction: (VocabularyBookAction) -> Unit,
    onOpenDetail: ((VocabularySenseRecord) -> Unit)?,
) {
    VocabularyCardPaper(
        Modifier.fillMaxWidth().testTag("vocabulary-detail-sheet"),
    ) {
      Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)) {
        onOpenDetail?.let { open ->
            OutlinedButton({ open(sense) }, Modifier.align(Alignment.End).testTag("vocabulary-open-learning-detail"),
                border = BorderStroke(1.dp, RlColor.BorderStrong)) {
                Text("学习用法", color = RlColor.Ink, fontFamily = EditorialFont.Serif)
            }
        }
        VocabularySenseDetails(sense, loading, onAction)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton({ onAction(VocabularyBookAction.RemoveRequested(sense.senseId)) }) { Text("移出词汇本") }
            TextButton(
                { onAction(VocabularyBookAction.CollapseRequested) },
                Modifier.testTag("vocabulary-detail-collapse"),
            ) { Text(stringResource(R.string.vocabulary_detail_collapse)) }
        }
      }
    }
}

@Composable
private fun VocabularySenseDetails(
    sense: VocabularySenseRecord,
    loading: Boolean,
    onAction: (VocabularyBookAction) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("vocabulary-detail-content")) {
        val stacked = maxWidth < 650.dp || LocalDensity.current.fontScale > 1.35f
        val scene: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("代表场景", color = RlColor.TextSecondary, fontWeight = FontWeight.Bold)
                Image(painterResource(R.drawable.rl_vocabulary_cafe_scene), null,
                    Modifier.fillMaxWidth().height(88.dp), contentScale = ContentScale.Crop)
                Text(sense.representativeScene ?: "暂无场景记录", color = RlColor.Ink,
                    fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
        val examples: @Composable () -> Unit = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("重点例句", color = RlColor.TextSecondary, fontWeight = FontWeight.Bold)
            sense.examples.forEachIndexed { index, example ->
                Row(verticalAlignment = Alignment.Top) {
                    IconButton(
                        { onAction(VocabularyBookAction.ExamplePronunciationRequested(sense.senseId, index)) },
                        Modifier.size(40.dp).testTag("vocabulary-example-${sense.senseId}-$index"),
                        enabled = !loading && example.pronunciationText.isNotBlank(),
                    ) { Icon(Icons.Outlined.VolumeUp, null, tint = RlColor.NoteAccent, modifier = Modifier.size(18.dp)) }
                    Column(Modifier.weight(1f).padding(start = 6.dp)) {
                        Text(example.textEn, fontFamily = RlFont.Brand, fontSize = 15.sp, lineHeight = 21.sp)
                        Text(example.textZh, color = RlColor.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
                if (index != sense.examples.lastIndex) HorizontalDivider(color = RlColor.Divider)
            }
          }
        }
        val statistics: @Composable () -> Unit = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("学习统计", color = RlColor.TextSecondary, fontWeight = FontWeight.Bold)
            StatisticNote("重点句出现 ${sense.focusOccurrenceCount} 次", RlColor.ActionVividContainer, RlColor.ActionVivid)
            StatisticNote("非重点句出现 ${sense.contextOccurrenceCount} 次", RlColor.SecondaryContainer, RlColor.Secondary)
          }
        }
        if (stacked) Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            scene(); examples(); statistics()
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.weight(.75f)) { scene() }
            Box(Modifier.weight(1.35f)) { examples() }
            Box(Modifier.weight(.65f)) { statistics() }
        }
    }
}

@Composable
private fun StatisticNote(text: String, background: Color, foreground: Color) {
    Surface(color = background.copy(alpha = .35f), shape = RlShape.Small, border = BorderStroke(1.dp, foreground.copy(alpha = .65f))) {
        Text(text, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 15.dp), color = foreground,
            fontFamily = EditorialFont.Serif, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun VocabularyPlaybackMessage(state: VocabularyBookUiState, onAction: (VocabularyBookAction) -> Unit) {
    if (state.pronunciationBusy) Text(
        stringResource(R.string.vocabulary_playback_busy), color = RlColor.TextSecondary,
        modifier = Modifier.testTag("vocabulary-pronunciation-busy"),
    )
    if (state.pronunciationFailed) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.vocabulary_playback_failed), color = RlColor.Error,
            modifier = Modifier.testTag("vocabulary-pronunciation-failed"),
        )
        TextButton(
            { onAction(VocabularyBookAction.RetryPronunciationRequested) },
            Modifier.testTag("vocabulary-pronunciation-retry"),
        ) { Text(stringResource(R.string.vocabulary_playback_retry), color = RlColor.Primary) }
    }
}

@Composable
private fun LoadingRow() = Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    CircularProgressIndicator(Modifier.size(24.dp), color = RlColor.Primary, strokeWidth = 2.dp)
    Text(stringResource(R.string.vocabulary_book_loading), color = RlColor.TextSecondary)
}

@Composable
private fun LoadingMoreRow() = Row(
    Modifier.fillMaxWidth().padding(12.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
) {
    CircularProgressIndicator(Modifier.size(22.dp), color = RlColor.Primary, strokeWidth = 2.dp)
    Text(stringResource(R.string.vocabulary_book_loading_more), Modifier.padding(start = 8.dp), color = RlColor.TextSecondary)
}

@Composable
private fun LoadFailure(onAction: (VocabularyBookAction) -> Unit) = Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(stringResource(R.string.vocabulary_book_load_failed), color = RlColor.Error)
    RlPrimaryButton(stringResource(R.string.diary_retry), true, { onAction(VocabularyBookAction.RetryRequested) })
}

private fun VocabularyEntry.sharedPhonetic(): String? =
    senses.map { it.phonetic?.takeIf(String::isNotBlank) }.distinct().singleOrNull()

private fun VocabularyEntry.sharedPronunciationSense() = senses.firstOrNull()?.takeIf { first ->
    !first.pronunciationText.isNullOrBlank() &&
        senses.all { it.pronunciationText == first.pronunciationText && it.phonetic == first.phonetic }
}

private fun KnowledgeStatus.display(count: Int): String = when (this) {
    KnowledgeStatus.NOT_STARTED -> "待学习"
    KnowledgeStatus.LEARNING -> "学习中"
    KnowledgeStatus.TENTATIVE -> "待验证"
    KnowledgeStatus.MASTERED -> "已学会 $count 次"
}
