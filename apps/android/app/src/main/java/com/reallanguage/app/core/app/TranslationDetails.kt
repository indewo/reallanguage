package com.reallanguage.app.core.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.reallanguage.app.R
import com.reallanguage.app.core.designsystem.*
import com.reallanguage.app.feature.knowledge.domain.VocabularyKind
import com.reallanguage.app.feature.learning.domain.normalizedEnglishTypography

/** Small permanent paper-margin marker only when the explanation exceeds its pane. */
@Composable
internal fun Modifier.scrollableExplanation(tint: Color = TranslationBlue): Modifier {
    val scroll = rememberScrollState()
    return drawWithContent {
        drawContent()
        val max = scroll.maxValue.toFloat()
        if (max > 0f && size.height > 0) {
            val height = size.height
            val thumb = (height * height / (height + max)).coerceIn(16.dp.toPx().coerceAtMost(height), height)
            val y = scroll.value / max * (height - thumb)
            val x = size.width - 1.5.dp.toPx()
            drawLine(tint.copy(alpha = .18f), Offset(x, 0f), Offset(x, height), 2.dp.toPx())
            drawLine(tint.copy(alpha = .68f), Offset(x, y), Offset(x, y + thumb), 2.5.dp.toPx(), StrokeCap.Round)
        }
    }.verticalScroll(scroll).padding(end = 6.dp)
}

@Composable
internal fun TranslationDetails(
    result: QuickTranslationResult,
    request: InsightRequest,
    detail: TranslationInsight,
    commands: TranslationCommands,
    onBack: () -> Unit,
) {
    val phrase = request.kind == InsightKind.FIXED_EXPRESSION
    val lexical = detail as? TranslationInsight.Lexical
    val grammar = detail as? TranslationInsight.Grammar
    var senses by remember { mutableStateOf(false) }
    val title = when (request.kind) {
        InsightKind.WORD -> "单词用法"
        InsightKind.FIXED_EXPRESSION -> "搭配用法"
        InsightKind.GRAMMAR -> "语法讲解"
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 690.dp || maxHeight < 400.dp
        val bookLinks = maxWidth >= 520.dp
        val bandHeight = (maxHeight * .19f).coerceIn(56.dp, 98.dp)
        Column(Modifier.fillMaxSize()) {
            EditorialPageHeader(title, onBack, Modifier.height(if (compact) 50.dp else 58.dp),
                trailing = if (bookLinks) ({ BookLinks(commands, compact) }) else null)
            TranslationBand(request.pair, compact, Modifier.fillMaxWidth().height(bandHeight)) { modifier, size, line ->
                val highlight = request.term ?: result.phrases.firstOrNull()?.english
                    ?: grammar?.parts?.firstOrNull { it.english.trim().contains(' ') }?.english
                TappableEnglish(request.pair, listOfNotNull(highlight),
                    commands, size, line, modifier)
            }
            Spacer(Modifier.height(if (compact) 6.dp else 11.dp))
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 24.dp)) {
                UsageSlip(detail, Modifier.weight(.4f).fillMaxHeight(), commands, compact)
                Box(Modifier.weight(.6f).fillMaxHeight()) {
                    if (grammar != null) GrammarExamples(grammar, commands, compact)
                    if (lexical != null) WordExamples(request.pair, lexical, commands, compact)
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 47.dp else 57.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (grammar != null) {
                    result.phrases.firstOrNull()?.let { example ->
                        DeskAction("搭配用法", { commands.inspect(result.pair.phraseRequest(example)) }, !commands.busy,
                            color = TranslationBlue, arrow = true, compact = compact)
                    }
                } else if (!phrase && lexical?.senses?.isNotEmpty() == true) {
                    DeskAction("其他义项", { senses = true }, !commands.busy, color = TranslationBlue, arrow = true, compact = compact)
                } else if (result.study != null && result.kind == null) {
                    DeskAction("语法讲解", { commands.inspect(InsightRequest(result.pair, InsightKind.GRAMMAR)) },
                        !commands.busy, color = TranslationBlue, arrow = true, compact = compact)
                }
                Spacer(Modifier.weight(1f))
                if (lexical != null) SaveWordAction(commands, compact)
                else if (result.study != null) StartSentenceAction(commands, compact)
            }
        }
    }
    if (senses && lexical != null) Dialog(onDismissRequest = { senses = false }) {
        Surface(color = TranslationCream, shape = RoundedCornerShape(9.dp)) {
            Column(Modifier.widthIn(max = 495.dp).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(lexical.term.english + " · 其他义项", Modifier.weight(1f), fontFamily = EditorialFont.Serif,
                        fontSize = 18.sp, color = RlColor.Ink, fontWeight = FontWeight.Bold)
                    IconButton({ senses = false }) { Icon(Icons.Outlined.Close, "关闭") }
                }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    lexical.senses.forEach {
                        HorizontalDivider(color = TranslationRule)
                        SpokenExample(it, commands, compact = false)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TranslationBand(
    pair: TranslationPair, compact: Boolean, modifier: Modifier,
    chineseModifier: Modifier = Modifier,
    english: @Composable (Modifier, Int, Int) -> Unit,
) {
    Box(modifier) {
        Image(painterResource(R.drawable.rl_practice_paper), null,
            Modifier.matchParentSize().graphicsLayer { scaleX = 1.035f; scaleY = 1.05f }, contentScale = ContentScale.FillBounds)
        Canvas(Modifier.matchParentSize()) {
            repeat(4) { drawCircle(Color(0xFFC9B99C), 2.7.dp.toPx(), Offset(11.dp.toPx(), size.height * (.16f + it * .22f))) }
            drawLine(TranslationRule, Offset(size.width * .57f, size.height * .25f),
                Offset(size.width * .57f, size.height * .75f), 1.dp.toPx())
        }
        Row(Modifier.fillMaxSize().padding(vertical = 6.dp).scrollableExplanation(),
            verticalAlignment = Alignment.CenterVertically) {
            english(Modifier.weight(.57f).padding(start = if (compact) 24.dp else 35.dp, end = 15.dp),
                if (compact) 17 else 21, if (compact) 23 else 30)
            Text(pair.chinese, chineseModifier.weight(.43f).padding(horizontal = 15.dp),
                fontFamily = EditorialFont.Serif, color = RlColor.Ink,
                fontSize = if (compact) 14.sp else 17.sp, lineHeight = if (compact) 19.sp else 24.sp)
        }
    }
}

@Composable
private fun UsageSlip(
    detail: TranslationInsight, modifier: Modifier, commands: TranslationCommands, compact: Boolean,
) {
    val phrase = detail is TranslationInsight.Lexical && detail.kind == VocabularyKind.FIXED_EXPRESSION
    val base = if (phrase) TranslationSage else TranslationBlue
    Box(modifier) {
        Image(painterResource(R.drawable.rl_practice_paper), null, Modifier.matchParentSize()
            .graphicsLayer { scaleX = 1.035f; scaleY = 1.08f },
            contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.tint(base, BlendMode.Modulate))
        Column(Modifier.fillMaxSize().padding(horizontal = if (compact) 13.dp else 20.dp, vertical = if (compact) 8.dp else 13.dp)
            .scrollableExplanation(TranslationCream), verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 7.dp)) {
            val heading = when (detail) {
                is TranslationInsight.Grammar -> detail.title
                is TranslationInsight.Lexical -> listOfNotNull(if (phrase) "固定搭配" else "本句词义",
                    detail.partOfSpeech?.takeIf { compact }).joinToString(" · ")
            }
            Text(heading, Modifier.padding(end = 28.dp), color = Color(0xFFEFE3C9),
                fontFamily = EditorialFont.Serif, fontSize = if (compact) 13.sp else 15.sp, lineHeight = if (compact) 17.sp else 20.sp)
            if (detail is TranslationInsight.Lexical) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(detail.term.english, Modifier.weight(1f, false), color = TranslationCream,
                        fontSize = if (compact) 21.sp else 27.sp, lineHeight = if (compact) 26.sp else 34.sp,
                        fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold)
                    SayButton(detail.term.english, commands, onDark = true)
                    detail.phonetic?.takeIf { compact && it.length <= 16 && detail.term.english.length <= 10 }?.let {
                        Text(it, color = TranslationCream, fontSize = 13.sp, lineHeight = 16.sp)
                    }
                }
                detail.phonetic?.takeUnless { compact && it.length <= 16 && detail.term.english.length <= 10 }
                    ?.let { Text(it, color = TranslationCream, fontSize = 14.sp, lineHeight = 17.sp) }
                HorizontalDivider(color = TranslationCream.copy(alpha = .4f))
                Text(listOfNotNull(detail.term.chinese, detail.partOfSpeech?.takeUnless { compact }).joinToString("   "),
                    fontFamily = EditorialFont.Serif, fontWeight = FontWeight.Bold,
                    color = TranslationCream, fontSize = if (compact) 15.sp else 18.sp, lineHeight = if (compact) 20.sp else 24.sp)
                Text(detail.usage, fontFamily = EditorialFont.Serif, color = TranslationCream,
                    fontSize = if (compact) 13.sp else 15.sp, lineHeight = if (compact) 19.sp else 22.sp)
            } else if (detail is TranslationInsight.Grammar) {
                val formula = detail.pattern.replace(Regex("""\[[^\]]{1,12}]""")) {
                    it.value.toList().joinToString("\u2060")
                }
                val pattern = buildAnnotatedString {
                    append(formula)
                    Regex("""[\u4e00-\u9fff]+|\[[^\]]+]""").findAll(formula).forEach {
                        addStyle(SpanStyle(color = Color(0xFFEDC16F)), it.range.first, it.range.last + 1)
                    }
                }
                Text(pattern, color = TranslationCream, fontWeight = FontWeight.Bold, fontFamily = EditorialFont.Serif,
                    fontSize = if (compact) 20.sp else 25.sp, lineHeight = if (compact) 27.sp else 34.sp)
                HorizontalDivider(color = TranslationCream.copy(alpha = .4f))
                Text(detail.usage, color = TranslationCream, fontFamily = EditorialFont.Serif,
                    fontSize = if (compact) 14.sp else 16.sp, lineHeight = if (compact) 20.sp else 24.sp)
            }
        }
        Icon(Icons.Outlined.AttachFile, null, Modifier.align(Alignment.TopEnd).padding(end = 7.dp)
            .rotate(24f).size(if (compact) 28.dp else 38.dp), tint = Color(0xFFC08A4F))
    }
}

@Composable
private fun WordExamples(
    pair: TranslationPair, detail: TranslationInsight.Lexical, commands: TranslationCommands, compact: Boolean,
) {
    var expanded by remember(detail) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().scrollableExplanation()) {
        if (detail.collocations.isNotEmpty()) {
            val word = detail.kind == VocabularyKind.WORD
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DeskTape(if (word) "常用搭配" else "换个说法", TranslationSage)
                Spacer(Modifier.weight(1f))
                if (detail.collocations.size > 1) {
                    Row(Modifier.heightIn(min = 35.dp).clickable(role = Role.Button) { expanded = !expanded },
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(if (expanded) "收起" else "全部 " + detail.collocations.size + " 条",
                            color = TranslationBlue, fontFamily = EditorialFont.Serif, fontSize = 13.sp)
                        Icon(if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                            null, Modifier.size(16.dp), tint = TranslationBlue)
                    }
                }
            }
            detail.collocations.take(if (expanded) detail.collocations.size else 1).forEach { collocation ->
                Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 31.dp else 40.dp)
                    .clickable(!commands.busy && word, role = Role.Button) {
                        commands.inspect(pair.phraseRequest(collocation))
                    }.padding(bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(collocation.english, Modifier.weight(1f, false), fontFamily = EditorialFont.Serif,
                        color = if (word) TranslationSage else RlColor.Ink, fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 16.sp else 18.sp)
                    if (word) Icon(Icons.Outlined.ChevronRight, null, Modifier.size(19.dp), tint = TranslationSage)
                    Spacer(Modifier.width(14.dp))
                    Text(collocation.chinese, Modifier.weight(1f), fontFamily = EditorialFont.Serif,
                        color = RlColor.TextSecondary, fontSize = if (compact) 14.sp else 16.sp)
                }
            }
            HorizontalDivider(color = TranslationRule)
        }
        DeskTape("例句", TranslationBlue)
        SpokenExample(detail.example, commands, compact)
    }
}

@Composable
private fun SpokenExample(item: TranslationPair, commands: TranslationCommands, compact: Boolean) {
    val english = item.english.normalizedEnglishTypography()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(english, Modifier.weight(1f), fontFamily = EditorialFont.Serif, color = RlColor.Ink,
            fontWeight = FontWeight.Medium, fontSize = if (compact) 16.sp else 18.sp, lineHeight = 23.sp)
        SayButton(english, commands)
    }
    Text(item.chinese, Modifier.padding(bottom = if (compact) 4.dp else 9.dp), fontFamily = EditorialFont.Serif,
        color = RlColor.TextSecondary, fontSize = if (compact) 14.sp else 15.sp, lineHeight = if (compact) 18.sp else 22.sp)
}

@Composable
private fun GrammarExamples(grammar: TranslationInsight.Grammar, commands: TranslationCommands, compact: Boolean) {
    val tabs = listOf("句子拆解" to grammar.parts, "换个说法" to grammar.variations, "怎么回答" to grammar.replies)
        .filter { it.second.isNotEmpty() }
    var index by remember(grammar) { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 11.dp else 20.dp)) {
            tabs.forEachIndexed { i, (name, _) ->
                val active = i == index
                Column(Modifier.heightIn(min = 40.dp).semantics { selected = active }
                    .clickable(role = Role.Tab) { index = i }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(name, fontFamily = EditorialFont.Serif, fontWeight = FontWeight.SemiBold,
                        color = if (active) TranslationRed else RlColor.TextSecondary, fontSize = if (compact) 14.sp else 16.sp)
                    if (active) Image(editorialUnderlinePainter(), null, Modifier.width(60.dp).height(4.dp),
                        contentScale = ContentScale.FillBounds)
                }
            }
        }
        key(index) { Column(Modifier.fillMaxWidth().scrollableExplanation()) {
            tabs[index].second.forEach { item ->
                HorizontalDivider(color = TranslationRule)
                if (index == 0) {
                    Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 39.dp else 49.dp).padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                        Text(item.english, Modifier.weight(.36f), color = TranslationBlue, fontFamily = EditorialFont.Serif,
                            fontWeight = FontWeight.Bold, fontSize = if (compact) 15.sp else 17.sp)
                        Text(item.chinese, Modifier.weight(.64f), color = RlColor.TextSecondary, fontFamily = EditorialFont.Serif,
                            fontSize = if (compact) 14.sp else 15.sp)
                    }
                } else SpokenExample(item, commands, compact)
            }
        } }
    }
}
