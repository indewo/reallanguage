package com.reallanguage.app.core.app

import com.reallanguage.app.core.designsystem.RlSheetDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.EditorialFont
import com.reallanguage.app.core.designsystem.RlColor
import com.reallanguage.app.feature.formation.domain.isPlausibleVocabularyDisplay
import com.reallanguage.app.feature.formation.domain.sourceWordTokens
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind

internal val TranslationSage = Color(0xFF596645)
internal val TranslationBlue = Color(0xFF405E75)
internal val TranslationRed = Color(0xFFAF5035)
internal val TranslationRule = Color(0xFFD8CCB9)
internal val TranslationCream = Color(0xFFFFFAF0)

@Composable
internal fun DeskAction(
    label: String, onClick: () -> Unit, enabled: Boolean = true,
    icon: ImageVector? = null, color: Color = RlColor.Ink, background: Color? = null,
    arrow: Boolean = false, outline: Boolean = false, compact: Boolean = false, modifier: Modifier = Modifier,
) {
    val text = if (enabled) color else RlColor.TextMuted
    val face = RoundedCornerShape(6.dp)
    Box(modifier.heightIn(min = 44.dp).clickable(enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Row(Modifier.then(when {
            outline -> Modifier.border(1.dp, Color(0xFFBCAA92), face)
            background != null -> Modifier.background(if (enabled) background else RlColor.DisabledContainer, face)
            else -> Modifier
        }).heightIn(min = if (compact) 34.dp else 39.dp)
            .padding(horizontal = if (background != null || outline) (if (compact) 11.dp else 19.dp) else 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(if (compact) 16.dp else 18.dp), tint = text)
            Text(label, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.SemiBold,
                color = text, fontSize = if (compact) 14.sp else 16.sp, maxLines = 1)
            if (arrow) Icon(Icons.Outlined.ChevronRight, null, Modifier.size(17.dp), tint = text)
        }
    }
}

@Composable
internal fun BookLinks(commands: TranslationCommands, compact: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 14.dp)) {
        listOf("词汇本" to Icons.AutoMirrored.Outlined.MenuBook, "句式本" to Icons.AutoMirrored.Outlined.LibraryBooks).forEachIndexed { i, (label, icon) ->
            if (i == 1) VerticalDivider(Modifier.height(17.dp), color = TranslationRule)
            Row(Modifier.heightIn(min = 44.dp).clickable(!commands.busy, role = Role.Button) { commands.openBook(i == 1) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, Modifier.size(18.dp), tint = if (i == 0) TranslationSage else TranslationBlue)
                Text(label, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.SemiBold, color = RlColor.Ink,
                    fontSize = if (compact) 14.sp else 16.sp)
            }
        }
    }
}

@Composable
internal fun SaveWordAction(commands: TranslationCommands, compact: Boolean) {
    if (commands.saved) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Check, "已加入词汇本", Modifier.size(17.dp), tint = TranslationSage)
            if (!compact) Text("已加入词汇本", color = TranslationSage, fontFamily = EditorialFont.Serif, fontSize = 14.sp)
            DeskAction("在词汇本查看", { commands.openBook(false) }, !commands.busy,
                color = TranslationSage, outline = true, compact = compact)
        }
    } else DeskAction("加入词汇本", commands.save, !commands.busy, Icons.AutoMirrored.Outlined.MenuBook,
        TranslationCream, TranslationRed, compact = compact)
}

@Composable
internal fun StartSentenceAction(commands: TranslationCommands, compact: Boolean) {
    Row(Modifier.heightIn(min = 40.dp).background(TranslationRed, RoundedCornerShape(6.dp))
        .clickable(!commands.busy, role = Role.Button, onClick = commands.study)
        .padding(horizontal = if (compact) 13.dp else 23.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("用这句开始学习", color = TranslationCream, fontFamily = EditorialFont.Serif,
            fontSize = if (compact) 14.sp else 16.sp, fontWeight = FontWeight.SemiBold)
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp), tint = TranslationCream)
    }
}

@Composable
internal fun DeskTape(text: String, color: Color, onClick: (() -> Unit)? = null) {
    Box(Modifier.then(if (onClick != null) Modifier.heightIn(min = 42.dp).clickable(role = Role.Button, onClick = onClick)
        else Modifier), contentAlignment = Alignment.Center) {
        Box(contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.rl_practice_tape), null, Modifier.matchParentSize(),
                colorFilter = ColorFilter.tint(color, BlendMode.SrcIn), contentScale = ContentScale.FillBounds)
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(text, color = TranslationCream, fontFamily = EditorialFont.Serif,
                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp)
                if (onClick != null) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(17.dp), tint = TranslationCream)
                }
            }
        }
    }
}

@Composable
internal fun SayButton(text: String, commands: TranslationCommands, english: Boolean = true, onDark: Boolean = false) {
    val playing = text == commands.playing
    IconButton({ commands.speak(text, english) }, Modifier.size(40.dp), enabled = !commands.busy) {
        Icon(if (playing) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
            if (playing) "停止朗读" else "朗读", Modifier.size(19.dp), tint = if (onDark) TranslationCream else RlColor.Ink)
    }
}

@Composable
internal fun TappableEnglish(
    pair: TranslationPair, highlights: List<String>, commands: TranslationCommands,
    size: Int, line: Int, modifier: Modifier = Modifier,
) {
    val currentInspect by rememberUpdatedState(commands.inspect)
    val text = remember(pair, highlights) {
        buildAnnotatedString {
            append(pair.english)
            highlights.forEach { term ->
                pair.english.translationTermRange(term)?.let {
                    addStyle(SpanStyle(background = Color(0xFFEFDCAD)), it.first, it.last + 1)
                }
            }
            pair.english.translationWords().forEach { word ->
                addLink(LinkAnnotation.Clickable(tag = "term-" + word.range.first,
                    styles = TextLinkStyles(
                        style = SpanStyle(color = RlColor.Ink, textDecoration = TextDecoration.None),
                        pressedStyle = SpanStyle(color = TranslationSage, background = Color(0xFFEFDCAD)),
                    )) {
                    currentInspect(InsightRequest(pair, InsightKind.WORD, word.value))
                }, word.range.first, word.range.last + 1)
            }
        }
    }
    Text(text, modifier, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.SemiBold,
        color = RlColor.Ink, fontSize = size.sp, lineHeight = line.sp)
}

@Composable
private fun DirectionMenu(source: Boolean, english: Boolean, enabled: Boolean, swap: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        DeskTape(if (english) "英语" else "简体中文", if (source) TranslationSage else TranslationBlue,
            onClick = { if (enabled) open = true })
        DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }, containerColor = TranslationCream) {
            listOf("简体中文", "英语").forEachIndexed { i, name ->
                val selected = (i == 1) == english
                DropdownMenuItem(text = { Text(name, fontFamily = EditorialFont.Serif) }, onClick = {
                    open = false
                    if (!selected) swap()
                }, trailingIcon = { if (selected) Icon(Icons.Outlined.Check, null, tint = TranslationSage) })
            }
        }
    }
}

@Composable
private fun NotebookBinding(modifier: Modifier) {
    Canvas(modifier) {
        val x = size.width / 2
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, .43f to Color(0x18826545), .50f to Color(0x994A3320),
            .57f to Color(0x18826545), 1f to Color.Transparent))
        val width = 26.dp.toPx()
        repeat(4) {
            val y = size.height * (.28f + it * .18f)
            val start = Offset(x - width / 2, y)
            val end = Offset(x + width / 2, y)
            drawCircle(Color(0xFF9C8566), 3.5.dp.toPx(), start)
            drawCircle(Color(0xFF9C8566), 3.5.dp.toPx(), end)
            drawLine(Color(0xFF755638), start, end, 4.dp.toPx(), StrokeCap.Round)
            drawLine(Color(0xFFE7C58D), start.copy(y = y - .8.dp.toPx()), end.copy(y = y - .8.dp.toPx()),
                1.3.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun ColumnScope.TranslationNotebook(
    state: QuickTranslationState, commands: TranslationCommands, recording: Boolean, onPhoto: () -> Unit,
    onVoice: () -> Unit, translate: () -> Unit, onEdit: (String) -> Unit, onSwap: () -> Unit, onCopy: () -> Unit,
    onDefinition: (TranslationDefinition) -> Unit, keyboard: Boolean,
) {
    val result = state.result
    val pair = result?.pair
    val english = state.sourceEnglish
    val focus = remember { FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var editing by remember(result, english) { mutableStateOf(false) }
    var refocus by remember { mutableStateOf(false) }
    LaunchedEffect(refocus, keyboard) {
        if (refocus) { focus.requestFocus(); refocus = false }
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 3.dp)) {
        val compact = maxWidth < 700.dp || maxHeight < 215.dp
        val size = (maxWidth.value * .028f).toInt().coerceIn(17, 30)
        val line = (size * 1.52f).toInt()
        val edge = if (compact) 12.dp else maxWidth * .03f
        val inside = if (compact) 22.dp else maxWidth * .04f
        val flat = maxHeight < 145.dp
        val isEditable = !english || result == null || editing
        Box(Modifier.matchParentSize().shadow(5.dp, RoundedCornerShape(6.dp))
            .background(Color(0xFFC8B698), RoundedCornerShape(5.dp)))
        Row(Modifier.fillMaxSize().padding(horizontal = 2.dp)) {
            repeat(2) { index ->
                val source = index == 0
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Image(painterResource(R.drawable.rl_practice_paper), null,
                        Modifier.matchParentSize().graphicsLayer { scaleX = 1.035f; scaleY = 1.083f },
                        contentScale = ContentScale.FillBounds)
                    Column(Modifier.fillMaxSize().padding(
                        start = if (source) edge else inside, end = if (source) inside else edge,
                        top = if (compact) 0.dp else 6.dp, bottom = if (compact) 1.dp else 7.dp)) {
                        if (!flat) {
                            Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 42.dp else 48.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                DirectionMenu(source, if (source) english else !english, !commands.busy, onSwap)
                                Spacer(Modifier.weight(1f))
                                if (source && state.input.isNotEmpty()) {
                                    IconButton({ onEdit(""); refocus = true }, Modifier.size(40.dp), enabled = !commands.busy) {
                                        Icon(Icons.Outlined.Close, "清空原文", Modifier.size(19.dp))
                                    }
                                } else if (!source && pair != null) {
                                    SayButton(pair.text(!english), commands, !english)
                                    IconButton(onCopy, Modifier.size(40.dp), enabled = !commands.busy) {
                                        Icon(Icons.Outlined.ContentCopy, "复制译文", Modifier.size(18.dp))
                                    }
                                }
                            }
                            HorizontalDivider(color = TranslationRule.copy(alpha = .55f))
                        }
                        val body = Modifier.weight(1f).fillMaxWidth().drawBehind {
                            if (source || result != null) {
                                var y = line.sp.toPx() + 7.dp.toPx()
                                val bottom = this.size.height - if (source && state.input.isEmpty()) 44.dp.toPx() else 0f
                                while (y < bottom) {
                                    drawLine(TranslationRule.copy(alpha = .34f), Offset(0f, y), Offset(this.size.width, y))
                                    y += line.sp.toPx()
                                }
                            }
                        }
                        if (source && isEditable) {
                            Box(body.padding(top = 5.dp)) {
                                BasicTextField(state.input, onEdit,
                                    Modifier.fillMaxSize().focusRequester(focus).testTag("quick-translation-input"),
                                    enabled = !commands.busy,
                                    textStyle = TextStyle(color = RlColor.Ink, fontFamily = EditorialFont.Serif,
                                        fontSize = (size - 2).sp, lineHeight = line.sp),
                                    decorationBox = { inner ->
                                        if (state.input.isEmpty()) Text("输入或粘贴要翻译的内容",
                                            fontFamily = EditorialFont.Serif, color = RlColor.TextMuted,
                                            fontSize = (size - 4).coerceAtLeast(14).sp, lineHeight = line.sp)
                                        inner()
                                    })
                                if (state.input.isEmpty() && !flat) {
                                    Box(Modifier.align(Alignment.BottomStart)) {
                                        DeskAction("试一句", { onEdit(if (english) "Does Friday morning work for you?" else "周五上午你方便吗？") },
                                            !commands.busy, color = TranslationBlue, arrow = true, compact = compact)
                                    }
                                }
                            }
                        } else if (pair != null) {
                            key(result, source, english) {
                                Column(body.verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                                    if (source == english) TappableEnglish(pair, result.phrases.map { it.english }, commands, size, line,
                                        Modifier.testTag("translation-english"))
                                    else Text(pair.chinese, Modifier.testTag("translation-chinese"), fontFamily = EditorialFont.Serif,
                                        color = RlColor.Ink, fontSize = (size - 2).sp, lineHeight = line.sp)
                                    if (!source) ResultLinks(result, commands, compact, onDefinition)
                                }
                            }
                        } else Box(body, contentAlignment = Alignment.Center) {
                            Image(painterResource(R.drawable.rl_practice_book), null,
                                Modifier.fillMaxWidth(.56f).fillMaxHeight(.78f), contentScale = ContentScale.Fit)
                        }
                        if (source || result?.study != null && result.kind == null) {
                            HorizontalDivider(color = TranslationRule)
                            Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 44.dp else 49.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 16.dp)) {
                                if (source) {
                                    DeskAction("拍照", onPhoto, !commands.busy, Icons.Outlined.PhotoCamera, compact = compact)
                                    DeskAction(if (recording) "结束录音" else "语音", onVoice, recording || !commands.busy,
                                        if (recording) Icons.Outlined.StopCircle else Icons.Outlined.Mic,
                                        if (recording) TranslationRed else RlColor.Ink, compact = compact)
                                    Spacer(Modifier.weight(1f))
                                    if (!recording) {
                                        if (result != null) DeskAction(if (editing) "完成" else "编辑原文", {
                                            editing = !editing
                                            if (editing) refocus = true else focusManager.clearFocus()
                                        },
                                            !commands.busy, color = TranslationCream, background = TranslationSage, compact = compact)
                                        else DeskAction("翻译", translate, !commands.busy && state.input.isNotBlank(),
                                            color = TranslationCream, background = TranslationSage, compact = compact,
                                            modifier = Modifier.testTag("translation-submit"))
                                    }
                                } else if (pair != null) {
                                    Spacer(Modifier.weight(1f))
                                    DeskAction("语法讲解", { commands.inspect(InsightRequest(pair, InsightKind.GRAMMAR)) },
                                        !commands.busy, Icons.AutoMirrored.Outlined.MenuBook, TranslationBlue, arrow = true, compact = compact)
                                }
                            }
                        }
                    }
                }
            }
        }
        NotebookBinding(Modifier.align(Alignment.Center).width(31.dp).fillMaxHeight())
        if (!flat) IconButton(onSwap, Modifier.align(Alignment.TopCenter).padding(top = if (compact) 4.dp else 10.dp)
            .size(37.dp).shadow(3.dp, CircleShape).background(TranslationCream, CircleShape)
            .border(1.dp, TranslationRule, CircleShape), enabled = !commands.busy) {
            Icon(Icons.Outlined.SwapHoriz, "交换语言", Modifier.size(23.dp), tint = TranslationBlue)
        }
    }
    if (!keyboard) BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 700.dp
        Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 47.dp else 55.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BookLinks(commands, compact)
            Spacer(Modifier.weight(1f))
            if (result?.kind != null) SaveWordAction(commands, compact)
            else if (result?.study != null) StartSentenceAction(commands, compact)
        }
    }
}

@Composable
private fun ResultLinks(result: QuickTranslationResult, commands: TranslationCommands, compact: Boolean,
    onDefinition: (TranslationDefinition) -> Unit) {
    val pair = result.pair
    if (result.kind != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DeskAction("查看用法", { commands.inspect(InsightRequest(pair, InsightKind.valueOf(result.kind.name), pair.english)) },
                !commands.busy, color = TranslationBlue, arrow = true, compact = compact)
            if (result.definitions.size > 1) {
                var open by remember { mutableStateOf(false) }
                Box {
                    DeskAction("其他义项", { open = true }, !commands.busy, color = TranslationSage,
                        arrow = true, compact = compact)
                    DropdownMenu(open, { open = false }, Modifier.widthIn(max = 330.dp), containerColor = TranslationCream) {
                        result.definitions.forEach { definition ->
                            DropdownMenuItem(
                                text = { Text(definition.partOfSpeech + "  " + definition.chinese, fontFamily = EditorialFont.Serif) },
                                trailingIcon = {
                                    if (definition.chinese == pair.chinese) Icon(Icons.Outlined.Check, null, tint = TranslationSage)
                                },
                                onClick = { open = false; onDefinition(definition) },
                            )
                        }
                    }
                }
            }
        }
        return
    }
    result.phrases.forEach { phrase ->
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).testTag("translation-phrase")
            .clickable(!commands.busy) { commands.inspect(pair.phraseRequest(phrase)) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(phrase.english, Modifier.weight(1f, false), color = TranslationSage, fontFamily = EditorialFont.Serif,
                fontWeight = FontWeight.Bold, fontSize = if (compact) 14.sp else 16.sp)
            VerticalDivider(Modifier.height(13.dp), color = TranslationRule)
            Text(phrase.chinese, Modifier.widthIn(max = if (compact) 94.dp else 135.dp), color = TranslationSage,
                fontFamily = EditorialFont.Serif, fontSize = if (compact) 13.sp else 14.sp)
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = TranslationSage)
        }
    }
    if (result.phrases.isEmpty() && pair.english.isPlausibleVocabularyDisplay() &&
        pair.english.lastOrNull()?.isLetter() == true && sourceWordTokens.findAll(pair.english).count() >= 2) {
        DeskAction("搭配用法", { commands.inspect(pair.phraseRequest(pair)) }, !commands.busy,
            color = TranslationBlue, arrow = true, compact = compact)
    }
}

@Composable
internal fun TranslationConfirmation(
    voice: Boolean, text: String, onChange: (String) -> Unit, onClose: () -> Unit,
    onRetry: () -> Unit, onConfirm: () -> Unit,
) {
    RlSheetDialog(onDismissRequest = onClose, maxWidth = 450.dp) {
        Surface(color = TranslationCream, shape = RoundedCornerShape(9.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // The focused field can scroll above the keyboard without moving the actions.
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (voice) "确认语音转写" else "确认图片文字", Modifier.weight(1f),
                            fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = RlColor.Ink)
                        IconButton(onClose, Modifier.size(34.dp)) { Icon(Icons.Outlined.Close, "关闭") }
                    }
                    if (voice) Canvas(Modifier.width(188.dp).height(41.dp).align(Alignment.CenterHorizontally)) {
                        val bars = listOf(2,5,3,7,8,6,3,5,2,8,11,6,4,5,8,9,6,4,2,7,5,3,5,2,7,11,6,4,3,4,6,4,2)
                        bars.forEachIndexed { i, bar ->
                            val x = size.width * i / bars.size
                            val h = size.height * bar / 22
                            drawLine(TranslationSage, Offset(x, center.y - h), Offset(x, center.y + h), 2.dp.toPx(), StrokeCap.Round)
                        }
                    }
                    OutlinedTextField(value = text, onValueChange = onChange,
                        modifier = Modifier.fillMaxWidth().testTag("translation-confirm-text"),
                        minLines = 2, maxLines = 4, isError = text.length > TranslationLimit,
                        textStyle = TextStyle(fontFamily = EditorialFont.Serif, fontSize = 16.sp, color = RlColor.Ink))
                    if (text.length > TranslationLimit) Text("请缩短到 $TranslationLimit 字以内", color = RlColor.Error)
                }
                FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DeskAction(if (voice) "重新录音" else "重新拍照", onRetry, outline = true)
                    DeskAction("确认并翻译", onConfirm, text.isNotBlank() && text.length <= TranslationLimit,
                        color = TranslationCream, background = TranslationRed)
                }
            }
        }
    }
}
